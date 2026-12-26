package com.bpmapp.audio.audio

import com.bpmapp.audio.R
import com.bpmapp.audio.util.PermissionUtils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt
import kotlin.random.Random
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository class that manages audio playback state and provides a clean API
 * for the UI to interact with the player
 */
@Singleton
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exoPlayer: ExoPlayer,
    private val tempoStretcher: TempoStretcher,
    private val modeBeepPlayer: ModeBeepPlayer
) {

    companion object {
        // Rhythm patterns selectable in the UI (matches CadenceMatcher's list)
        private val DEFAULT_RHYTHM_PATTERNS = listOf(1.0f, 1.5f, 2.0f, 3.0f)
        private const val PREFS_NAME = "AppSettings"
        private const val KEY_SELECTED_RHYTHM_PATTERNS = "selected_rhythm_patterns"

        // Rhythm-mode beep signal at track start (2 = binary, 3 = ternary).
        private const val KEY_MODE_BEEP_SIGNAL = "mode_beep_signal"
        private const val DEFAULT_MODE_BEEP_SIGNAL = true

        // Interval of the playback-position poll (only while playing).
        private const val POSITION_UPDATE_INTERVAL_MS = 100L
    }
    
    // State management
    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()
    
    private val _currentTrack = MutableStateFlow<MediaItem?>(null)
    val currentTrack: StateFlow<MediaItem?> = _currentTrack.asStateFlow()
    
    private val _playlist = MutableStateFlow<List<MediaItem>>(emptyList())
    val playlist: StateFlow<List<MediaItem>> = _playlist.asStateFlow()
    
    // In-session BPM values keyed by track id. Kept separate from MediaItem extras
    // because MediaMetadata.equals() ignores extras, which would make StateFlow
    // suppress emissions when only the BPM changes (see updateBpmForTrack).
    private val _trackBpms = MutableStateFlow<Map<String, Float>>(emptyMap())
    val trackBpms: StateFlow<Map<String, Float>> = _trackBpms.asStateFlow()
    
    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()
    
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    
    // Target cadence for speed correction (150-195 BPM range)
    private val _targetCadence = MutableStateFlow(CadenceMatcher.DEFAULT_CADENCE)
    val targetCadence: StateFlow<Float> = _targetCadence.asStateFlow()
    
    // Speed correction enabled/disabled state.
    // Defaults to on to match the in-app cadence matching toggle.
    private val _speedCorrectionEnabled = MutableStateFlow(true)
    val speedCorrectionEnabled: StateFlow<Boolean> = _speedCorrectionEnabled.asStateFlow()

    // Current playback speed factor (1.0 = normal). Single source of truth for the
    // actual tempo; updated whenever setPlaybackSpeed is called.
    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()
    
    // Rhythm patterns (factors) the user selected for cadence matching.
    // Single source of truth shared by the in-app player and the notification
    // speed-correction path. Persisted to SharedPreferences.
    private val _selectedRhythmPatterns =
        MutableStateFlow(loadSelectedRhythmPatterns())
    val selectedRhythmPatterns: StateFlow<Set<Float>> = _selectedRhythmPatterns.asStateFlow()

    // Shuffle playback state
    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    // Shuffled order of playlist indices used when shuffle is enabled
    private val _shuffleOrder = MutableStateFlow<List<Int>>(emptyList())
    val shuffleOrder: StateFlow<List<Int>> = _shuffleOrder.asStateFlow()

    // Whether to play a binary/ternary beep signal when a track starts.
    // Persisted to SharedPreferences. Default: on.
    private val _modeBeepSignal = MutableStateFlow(loadModeBeepSignal())
    val modeBeepSignal: StateFlow<Boolean> = _modeBeepSignal.asStateFlow()

    // Track id for which a mode beep was already emitted, so the signal only
    // fires once per track start (not on every play/resume).
    private var lastBeepedTrackId: String? = null

    // Player volume before the current mode-beep ducking (null = not ducked).
    // Captured only once per ducking sequence so a superseding beep signal
    // cannot mistake an already-ducked volume for the original one.
    private var volumeBeforeDuck: Float? = null

    // Volume actually applied by the current mode-beep ducking (null = not
    // ducked). The restore only fires while the player still holds this
    // value, so a volume change made during the beeps is left untouched.
    private var duckedVolumeApplied: Float? = null

    // Throttle for the periodic playback-state diagnostic log in the position
    // poller (at most one log every 5 seconds).
    private var lastPlaybackStateLogMs = 0L

    // Periodic position updates run ONLY while actually playing: a 100 ms
    // poll reposted forever meant 10 Handler wakeups/s for the whole process
    // lifetime, even with no playback and no watch connected. The poll stops
    // itself when playback pauses/stops and restarts from the player
    // listener (see ensurePositionPollRunning).
    private val positionHandler = Handler(Looper.getMainLooper())
    private var positionPollRunning = false
    private val positionUpdateRunnable = object : Runnable {
        override fun run() {
            if (!exoPlayer.isPlaying) {
                // Paused or stopped: stop the poll until playback resumes.
                positionPollRunning = false
                return
            }
            _playerState.update { currentState ->
                currentState.copy(
                    isPlaying = exoPlayer.isPlaying,
                    currentPosition = exoPlayer.currentPosition
                )
            }
            _currentPosition.value = exoPlayer.currentPosition
            val now = SystemClock.elapsedRealtime()
            if (now - lastPlaybackStateLogMs >= 5000L) {
                lastPlaybackStateLogMs = now
                Log.d(
                    "PlayerRepository",
                    "Playback state: isPlaying=${exoPlayer.isPlaying}, playbackState=${exoPlayer.playbackState}, " +
                        "position=${exoPlayer.currentPosition}, duration=${exoPlayer.duration}, " +
                        "speed=${exoPlayer.playbackParameters.speed}, volume=${exoPlayer.volume}"
                )
            }
            positionHandler.postDelayed(this, POSITION_UPDATE_INTERVAL_MS)
        }
    }

    /** Starts the 100 ms position poll if it is not already running. */
    private fun ensurePositionPollRunning() {
        if (positionPollRunning) return
        positionPollRunning = true
        positionHandler.post(positionUpdateRunnable)
    }

    init {
        updatePlayerState()
        
         // Set up player listener for state changes and periodic position updates
        exoPlayer.addListener(object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val causeChain = buildString {
                    var cause = error.cause
                    var depth = 1
                    while (cause != null && depth <= 20) {
                        append("\n  cause[$depth]: ${cause.javaClass.name}: ${cause.message}")
                        cause = cause.cause
                        depth++
                    }
                }
                val failedTrack = _currentTrack.value
                Log.e(
                    "PlayerRepository",
                    "Player error code=${error.errorCodeName} (${error.errorCode}): ${error.message}, " +
                        "mediaId=${failedTrack?.mediaId}, uri=${failedTrack?.localConfiguration?.uri}$causeChain",
                    error
                )
                _error.value =
                    if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_NO_PERMISSION) {
                        context.getString(R.string.error_player_permission)
                    } else {
                        context.getString(R.string.error_player_error, error.message ?: "")
                    }
                _playerState.update { it.copy(error = error.message) }
            }
            
            override fun onPlaybackStateChanged(state: Int) {
                updatePlayerState()
                // The position poll only runs during active playback.
                ensurePositionPollRunning()
                // Auto-advance to next track when current track ends
                if (state == androidx.media3.common.Player.STATE_ENDED) {
                    playNext()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Pausing keeps playbackState == STATE_READY, so
                // onPlaybackStateChanged does NOT fire on pause (including
                // pauses not initiated here, e.g. audio-focus loss handled
                // by the media session). Without this, playerState.isPlaying
                // could stay stale true and the watch router would believe
                // RunBeat is still the active player.
                updatePlayerState()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                updatePlayerState()
                // Pausing/resuming while STATE_READY does not change playbackState,
                // so onPlaybackStateChanged never fires for it. The poll runnable
                // stops itself once isPlaying is false; restart it here when
                // playback is resumed so the progress bar keeps updating.
                if (playWhenReady) {
                    ensurePositionPollRunning()
                }
            }
            
            @androidx.media3.common.util.UnstableApi
            @Deprecated("Use onPositionDiscontinuity with PositionInfo instead", ReplaceWith("onPositionDiscontinuity(oldPosition, newPosition, reason)"))
            override fun onPositionDiscontinuity(reason: Int) {
                updatePlayerState()
            }
        })
        
        // The position poll is started by the player listener when playback
        // actually begins (see ensurePositionPollRunning); it is not started
        // here so an idle app does not wake the main looper 10x/s.
    }
    
    private fun updatePlayerState() {
        _playerState.update { currentState ->
            currentState.copy(
                isPlaying = exoPlayer.isPlaying,
                playbackState = exoPlayer.playbackState,
                currentPosition = exoPlayer.currentPosition,
                duration = if (exoPlayer.duration > 0) exoPlayer.duration else 0,
                error = _error.value
            )
        }
        
        _currentPosition.value = exoPlayer.currentPosition
    }
    
    /**
     * Load a specific media item without starting playback
     */
    fun loadMediaItem(mediaItem: MediaItem) {
        _error.value = null
        _playlist.value = listOf(mediaItem)
        _currentTrack.value = mediaItem
        lastBeepedTrackId = null
        Log.d("PlayerRepository", "Loading media item: ${mediaItem.mediaMetadata.title}, URI: ${mediaItem.localConfiguration?.uri}")
        try {
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = false // Don't auto-play
            updatePlayerState()
        } catch (e: Exception) {
            Log.e("PlayerRepository", "Error preparing media item: ${mediaItem.mediaId}", e)
            _error.value = context.getString(R.string.error_could_not_prepare_media)
            _playerState.update { it.copy(error = e.message) }
        }
    }

    /**
     * True when the item points at a MediaStore URI the app has no read
     * permission for. Fast-fails playback with a friendly error instead
     * of an ExoPlayer "Source error" after a SecurityException.
     */
    private fun isMediaReadBlocked(mediaItem: MediaItem?): Boolean {
        val uri = mediaItem?.localConfiguration?.uri ?: return false
        return uri.scheme == "content" && !PermissionUtils.hasReadMediaAudioPermission(context)
    }

    /**
     * Play a specific media item
     */
    fun playMediaItem(mediaItem: MediaItem) {
        if (isMediaReadBlocked(mediaItem)) {
            _error.value = context.getString(R.string.error_player_permission)
            updatePlayerState()
            return
        }
        ensurePlaybackService()
        _error.value = null
        _currentTrack.value = mediaItem
        try {
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            Log.d("PlayerRepository", "Playing media item: ${mediaItem.mediaMetadata.title}, URI: ${mediaItem.localConfiguration?.uri}")
            exoPlayer.playWhenReady = true
            updatePlayerState()
            maybePlayModeBeep()
        } catch (e: Exception) {
            Log.e("PlayerRepository", "Error preparing media item: ${mediaItem.mediaId}", e)
            _error.value = "Error: Could not prepare media for playback"
            _playerState.update { it.copy(error = e.message) }
        }
    }
    
    /**
     * Toggle play/pause
     */
    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            ensurePlaybackService()
            exoPlayer.play()
            maybePlayModeBeep()
        }
        updatePlayerState()
    }

    /**
     * Play the current track
     */
    fun play() {
        if (isMediaReadBlocked(_currentTrack.value)) {
            _error.value = context.getString(R.string.error_player_permission)
            updatePlayerState()
            return
        }
        ensurePlaybackService()
        exoPlayer.play()
        updatePlayerState()
        maybePlayModeBeep()
    }

    /**
     * Pause the current track
     */
    fun pause() {
        exoPlayer.pause()
        updatePlayerState()
    }

    /**
     * Stop playback but keep the current track loaded
     */
    fun stop() {
        exoPlayer.stop()
        exoPlayer.playWhenReady = false
        // Don't clear media items or current track - keep it loaded
        updatePlayerState()
    }

    /**
     * Seek to a specific position
     */
    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        updatePlayerState()
    }

    /**
     * Seek forward by a specified amount
     */
    fun seekForward(ms: Long) {
        val newPosition = exoPlayer.currentPosition + ms
        exoPlayer.seekTo(Math.min(newPosition, exoPlayer.duration))
        updatePlayerState()
    }

    /**
     * Seek backward by a specified amount
     */
    fun seekBackward(ms: Long) {
        val newPosition = exoPlayer.currentPosition - ms
        exoPlayer.seekTo(Math.max(newPosition, 0L))
        updatePlayerState()
    }

    /**
     * Set playback speed (for tempo adjustment)
     * Uses TempoStretcher for pitch-preserving time-stretching when available,
     * falls back to ExoPlayer's built-in speed adjustment
     */
    fun setPlaybackSpeed(speed: Float) {
        // Clamp to the cadence matcher's valid speed window. Using the runner
        // tempo range here (0.8..1.25) silently raised tracks that need 0.75x,
        // desynchronizing the cadence by up to 6.7%.
        val clampedSpeed = speed.coerceIn(
            CadenceMatcher.MIN_SPEED_FACTOR,
            CadenceMatcher.MAX_SPEED_FACTOR
        )
        _playbackSpeed.value = clampedSpeed
        tempoStretcher.setTempoFactor(clampedSpeed)
        updatePlayerState()
    }

    /**
     * Set target cadence for speed correction
     */
    fun setTargetCadence(cadence: Float) {
        if (!cadence.isFinite()) return
        _targetCadence.value = cadence.coerceIn(150f, 195f)
        reapplySpeedCorrection()
    }
    
    /**
     * Increment target cadence by 1
     */
    fun incrementTargetCadence() {
        _targetCadence.value = (_targetCadence.value + 1).coerceAtMost(195f)
        reapplySpeedCorrection()
    }
    
    /**
     * Decrement target cadence by 1
     */
    fun decrementTargetCadence() {
        _targetCadence.value = (_targetCadence.value - 1).coerceAtLeast(150f)
        reapplySpeedCorrection()
    }
    
    /**
     * Update the selected rhythm patterns. Persisted across sessions and
     * re-applied to playback immediately when speed correction is enabled.
     */
    fun setSelectedRhythmPatterns(patterns: Set<Float>) {
        _selectedRhythmPatterns.value = patterns
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SELECTED_RHYTHM_PATTERNS, patterns.map { it.toString() }.toSet())
            .apply()
        reapplySpeedCorrection()
    }
    
    private fun loadSelectedRhythmPatterns(): Set<Float> {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_SELECTED_RHYTHM_PATTERNS, null)
        val parsed = stored?.mapNotNull { it.toFloatOrNull() }?.toSet().orEmpty()
        return parsed.ifEmpty { DEFAULT_RHYTHM_PATTERNS.toSet() }
    }

    /**
     * Toggle the rhythm-mode beep signal at track start. Persisted across sessions.
     */
    fun setModeBeepSignal(enabled: Boolean) {
        _modeBeepSignal.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MODE_BEEP_SIGNAL, enabled)
            .apply()
    }

    private fun loadModeBeepSignal(): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MODE_BEEP_SIGNAL, DEFAULT_MODE_BEEP_SIGNAL)
    
    /**
     * Best cadence match for the given BPM and target cadence, restricted to the
     * currently selected rhythm patterns. Falls back to the overall optimum when
     * no patterns are selected.
     */
    fun bestCadenceMatch(
        detectedBpm: Float,
        targetCadence: Float
    ): CadenceMatcher.CadenceMatchResult {
        return CadenceMatcher().findBestMatch(
            detectedBpm,
            targetCadence,
            _selectedRhythmPatterns.value
        )
    }

    /**
     * Back-calculate the original track BPM from the watch's 20 s mean cadence:
     * correctedBpm = cadenceAvg / (rhythmFactor x playbackSpeed).
     * Updates the current track's in-session BPM and reapplies speed correction so
     * the measured cadence returns to the target cadence.
     */
    fun correctBpmFromCadence(cadenceAvg: Float): Float? {
        if (!cadenceAvg.isFinite() || cadenceAvg <= 0f) return null
        val track = _currentTrack.value ?: return null
        val trackId = track.mediaMetadata.extras?.getString("trackId") ?: return null
        val bpm = currentTrackBpm()
        if (bpm == null || bpm <= 0f) return null
        val match = bestCadenceMatch(bpm, _targetCadence.value)
        val rhythmFactor = match.rhythmPattern.factor
        val speed = _playbackSpeed.value
        val divisor = rhythmFactor * speed
        if (divisor <= 0f) return null
        val corrected = BpmNormalizer.normalize(cadenceAvg / divisor) ?: return null
        updateBpmForTrack(trackId, corrected)
        reapplySpeedCorrection()
        return corrected
    }
    
    /**
     * Toggle speed correction on/off.
     * Enabling matches the current track BPM to the target cadence and applies the
     * resulting speed factor; disabling restores normal (1.0x) playback speed.
     */
    fun toggleSpeedCorrection() {
        if (_speedCorrectionEnabled.value) {
            disableSpeedCorrection()
        } else {
            enableSpeedCorrection()
        }
    }
    
    /**
     * Enable speed correction
     */
    fun enableSpeedCorrection() {
        _speedCorrectionEnabled.value = true
        applySpeedCorrection()
    }
    
    /**
     * Disable speed correction
     */
    fun disableSpeedCorrection() {
        _speedCorrectionEnabled.value = false
        setPlaybackSpeed(1.0f)
    }
    
    /**
     * Apply the cadence-matched speed factor for the current track.
     * No-op when the current track BPM is unknown.
     */
    private fun applySpeedCorrection() {
        val bpm = currentTrackBpm()
        if (bpm == null || bpm <= 0) return
        val matchResult = bestCadenceMatch(bpm, _targetCadence.value)
        if (matchResult.rhythmPattern.factor > 0 && matchResult.isAdjustable) {
            setPlaybackSpeed(matchResult.speedFactor)
        } else {
            // No rhythm match keeps the speed within the valid window: play at
            // normal speed rather than clamping an out-of-range factor, which
            // would both sound worse and still fail to match the cadence.
            setPlaybackSpeed(1.0f)
        }
    }

    /**
     * Play a binary (2 beeps) or ternary (3 beeps) signal for the current track.
     *
     * Conditions: the signal setting is on, speed correction is enabled, and the
     * track BPM is known. Fires at most once per track via [lastBeepedTrackId].
     */
    private fun maybePlayModeBeep() {
        if (!_modeBeepSignal.value) return
        if (!_speedCorrectionEnabled.value) return

        val item = _currentTrack.value ?: return
        // Dedup key: prefer the persisted track id, fall back to the media id so
        // items without extras still only signal once per track start.
        val dedupKey = item.mediaMetadata.extras?.getString("trackId") ?: item.mediaId
        if (dedupKey == lastBeepedTrackId) return

        val bpm = currentTrackBpm()
        if (bpm == null || bpm <= 0) return

        val factor = bestCadenceMatch(bpm, _targetCadence.value).rhythmPattern.factor
        val count = modeBeepPlayer.beepCountForFactor(factor)
        if (count > 0) {
            lastBeepedTrackId = dedupKey
            // Duck the music to 30% of its pre-signal volume while the beeps play,
            // then restore the original volume once they finish. ModeBeepPlayer
            // cancels the callbacks of a superseded signal, so capture the
            // original volume only on the first duck of a sequence: otherwise a
            // second signal (e.g. skipping track mid-beeps) would duck from the
            // already-ducked level and restore that as the new original forever.
            modeBeepPlayer.beep(
                count,
                onStart = {
                    if (volumeBeforeDuck == null) volumeBeforeDuck = exoPlayer.volume
                    val duckedVolume = (volumeBeforeDuck!! * 0.3f).coerceIn(0f, 1f)
                    Log.d("PlayerRepository", "Mode beep duck: before=${volumeBeforeDuck}, ducked=$duckedVolume")
                    duckedVolumeApplied = duckedVolume
                    exoPlayer.volume = duckedVolume
                },
                onFinish = {
                    val before = volumeBeforeDuck
                    val ducked = duckedVolumeApplied
                    // Restore only while the player still holds the ducked
                    // volume; if the volume changed during the beeps, that
                    // change wins and is left untouched.
                    if (before != null && ducked != null && exoPlayer.volume == ducked) {
                        exoPlayer.volume = before
                        Log.d("PlayerRepository", "Mode beep restore: volume=$before")
                    }
                    volumeBeforeDuck = null
                    duckedVolumeApplied = null
                }
            )
        }
    }

    /**
     * Re-evaluate and apply cadence matching for the current track using the
     * currently selected rhythm patterns. No-op when speed correction is
     * disabled or the current track BPM is unknown.
     */
    fun reapplySpeedCorrection() {
        if (!_speedCorrectionEnabled.value) return
        applySpeedCorrection()
    }
    
    /**
     * Check if speed correction is enabled
     */
    fun isSpeedCorrectionEnabled(): Boolean {
        return _speedCorrectionEnabled.value
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Start the foreground playback service so playback continues in the
     * background with notification and Bluetooth controls. Called lazily
     * when playback actually begins, never when the app merely opens.
     */
    private fun ensurePlaybackService() {
        try {
            context.startForegroundService(Intent(context, AudioService::class.java))
        } catch (e: Exception) {
            Log.e("PlayerRepository", "Failed to start AudioService", e)
        }
    }

    /**
     * Called when background analysis resolves the BPM of a track. When that
     * track is the one currently playing, play the rhythm-mode beep signal
     * (if the option is enabled) and then adapt the playback speed, mirroring
     * what happens when a track with a known BPM starts playing.
     */
    fun onTrackBpmResolved(trackId: String) {
        mainHandler.post {
            val currentId = _currentTrack.value?.mediaMetadata?.extras?.getString("trackId")
            if (currentId != trackId || !exoPlayer.isPlaying) return@post
            maybePlayModeBeep()
            reapplySpeedCorrection()
        }
    }

    /**
     * Remove a track from the upcoming playlist and the player queue, e.g.
     * when analysis reveals that its speed factor falls outside the
     * acceptable window. The currently playing track is never removed.
     */
    fun removeTrackFromUpcoming(trackId: String) {
        mainHandler.post {
            if (_currentTrack.value?.mediaMetadata?.extras?.getString("trackId") == trackId) return@post
            _playlist.value = _playlist.value.filter {
                it.mediaMetadata.extras?.getString("trackId") != trackId
            }
            // Mirror the removal in the player queue so the track is not auto-played
            val indices = (0 until exoPlayer.mediaItemCount).filter { i ->
                i != exoPlayer.currentMediaItemIndex &&
                    exoPlayer.getMediaItemAt(i).mediaMetadata.extras?.getString("trackId") == trackId
            }
            for (index in indices.asReversed()) {
                exoPlayer.removeMediaItems(index, index + 1)
            }
            if (_shuffleEnabled.value) rebuildShuffleOrder()
        }
    }

    /**
     * Rebuild any playlist/current media items whose extras "trackId" matches the given
     * track id, writing the new BPM into the extras "bpm" string field, and re-emits
     * the playlist and currentTrack StateFlows.
     *
     * Note: MediaMetadata.equals() ignores extras, so the rebuilt MediaItems compare
     * equal to the old ones and the playlist/currentTrack StateFlows suppress the
     * emission. The in-session BPM is therefore also published via [trackBpms], which
     * the UI uses to refresh playlist tiles reactively.
     */
    fun updateBpmForTrack(trackId: String, bpm: Float) {
        val normalizedBpm = BpmNormalizer.normalize(bpm) ?: return
        val bpmString = normalizedBpm.roundToInt().toString()
        val updateItem: (MediaItem) -> MediaItem = { item ->
            val extraTrackId = item.mediaMetadata.extras?.getString("trackId")
            if (extraTrackId != trackId) {
                item
            } else {
                val extras = item.mediaMetadata.extras?.let { Bundle(it) } ?: Bundle()
                extras.putString("bpm", bpmString)
                item.buildUpon()
                    .setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build())
                    .build()
            }
        }
        _currentTrack.value?.let { current ->
            _currentTrack.value = updateItem(current)
        }
        _playlist.value = _playlist.value.map(updateItem)
        _trackBpms.value = _trackBpms.value + (trackId to normalizedBpm)
    }

    /**
     * Best-known BPM for the currently loaded track (in-session map first, extras fallback).
     */
    fun currentTrackBpm(): Float? {
        val item = _currentTrack.value ?: return null
        val trackId = item.mediaMetadata.extras?.getString("trackId")
        trackId?.let { id ->
            _trackBpms.value[id]?.let { return it }
        }
        return item.mediaMetadata.extras?.getString("bpm")?.toFloatOrNull()
            ?.let { BpmNormalizer.normalize(it) }
    }

    /**
     * Play next track in playlist.
     * When shuffle is enabled, navigation follows the randomized shuffle order.
     */
    fun playNext() {
        val items = _playlist.value
        if (items.isEmpty()) return

        if (_shuffleEnabled.value) {
            val shuffledIndex = nextShuffledIndex()
            if (shuffledIndex != null) {
                playMediaItem(items[shuffledIndex])
                return
            }
        }

        // Sequential fallback (also used when shuffle order is empty or stale)
        val currentIndex = items.indexOfFirst { it == _currentTrack.value }
        val nextIndex = if (currentIndex >= 0 && currentIndex < items.size - 1) {
            currentIndex + 1
        } else {
            0
        }
        playMediaItem(items[nextIndex])
    }

    /**
     * Play previous track in playlist.
     * When shuffle is enabled, navigation follows the randomized shuffle order.
     */
    fun playPrevious() {
        val items = _playlist.value
        if (items.isEmpty()) return

        if (_shuffleEnabled.value) {
            val shuffledIndex = previousShuffledIndex()
            if (shuffledIndex != null) {
                playMediaItem(items[shuffledIndex])
                return
            }
        }

        // Sequential fallback (also used when shuffle order is empty or stale)
        val currentIndex = items.indexOfFirst { it == _currentTrack.value }
        val previousIndex = if (currentIndex > 0) {
            currentIndex - 1
        } else {
            items.size - 1
        }
        playMediaItem(items[previousIndex])
    }

    /**
     * Index of the next track in the shuffle order, wrapping around to the start.
     * Returns null if the order is empty or no longer valid for the current playlist.
     */
    private fun nextShuffledIndex(): Int? {
        val order = _shuffleOrder.value
        if (order.isEmpty()) return null
        val currentIndex = _playlist.value.indexOfFirst { it == _currentTrack.value }
        val positionInOrder = order.indexOf(currentIndex)
        if (positionInOrder < 0) return null
        val nextPosition = (positionInOrder + 1) % order.size
        val target = order[nextPosition]
        return if (target in _playlist.value.indices) target else null
    }

    /**
     * Index of the previous track in the shuffle order, wrapping around to the end.
     * Returns null if the order is empty or no longer valid for the current playlist.
     */
    private fun previousShuffledIndex(): Int? {
        val order = _shuffleOrder.value
        if (order.isEmpty()) return null
        val currentIndex = _playlist.value.indexOfFirst { it == _currentTrack.value }
        val positionInOrder = order.indexOf(currentIndex)
        if (positionInOrder < 0) return null
        val previousPosition = (positionInOrder - 1 + order.size) % order.size
        val target = order[previousPosition]
        return if (target in _playlist.value.indices) target else null
    }

    /**
     * Rebuild the shuffle order with the current track first and the rest randomized.
     */
    private fun rebuildShuffleOrder() {
        val items = _playlist.value
        if (items.isEmpty()) {
            _shuffleOrder.value = emptyList()
            return
        }
        val currentIndex = items.indexOfFirst { it == _currentTrack.value }
        val startIndex = if (currentIndex >= 0) currentIndex else 0
        val remaining = items.indices.filter { it != startIndex }
        _shuffleOrder.value = listOf(startIndex) + remaining.shuffled(Random.Default)
    }

    /**
     * Load a playlist
     */
    fun loadPlaylist(items: List<MediaItem>) {
        _playlist.value = items
        _currentTrack.value = items.firstOrNull()
        if (_shuffleEnabled.value) {
            rebuildShuffleOrder()
        }
        exoPlayer.setMediaItems(items)
        exoPlayer.prepare()
    }

    /**
     * Enable or disable shuffle playback
     */
    fun setShuffleEnabled(enabled: Boolean) {
        if (_shuffleEnabled.value != enabled) {
            _shuffleEnabled.value = enabled
            if (enabled) {
                rebuildShuffleOrder()
            }
        }
    }

    /**
     * Toggle shuffle playback on/off
     */
    fun toggleShuffle() {
        setShuffleEnabled(!_shuffleEnabled.value)
    }

    /**
     * Add a track to the playlist
     */
    fun addToPlaylist(mediaItem: MediaItem) {
        _playlist.update { currentPlaylist ->
            currentPlaylist + mediaItem
        }
    }

    /**
     * Add multiple tracks to the playlist (batch append)
     */
    fun addAllToPlaylist(items: List<MediaItem>) {
        _playlist.update { currentPlaylist ->
            currentPlaylist + items
        }
    }

    /**
     * Move a track in the playlist from one position to another
     */
    fun movePlaylistItem(from: Int, to: Int) {
        _playlist.update { items ->
            if (from !in items.indices || to !in items.indices || from == to) return@update items
            items.toMutableList().apply { add(to, removeAt(from)) }
        }
        if (_shuffleEnabled.value) rebuildShuffleOrder()
    }

    /**
     * Remove a track from the playlist
     */
    fun removePlaylistItem(index: Int) {
        _playlist.update { items ->
            if (index !in items.indices) return@update items
            items.toMutableList().apply { removeAt(index) }
        }
        if (_shuffleEnabled.value) rebuildShuffleOrder()
    }

    /**
     * Clear the playlist
     */
    fun clearPlaylist() {
        _playlist.value = emptyList()
        exoPlayer.clearMediaItems()
    }

    data class PlayerState(
        val isPlaying: Boolean = false,
        val playbackState: Int = 0,
        val currentPosition: Long = 0L,
        val duration: Long = 0L,
        val error: String? = null
    )
}
