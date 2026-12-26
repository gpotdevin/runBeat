// SPDX-License-Identifier: GPL-3.0-or-later

package com.bpmapp.audio.audio

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests cadence-based BPM correction and the speed correction that follows it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerRepositoryCadenceCorrectionTest {

    private lateinit var tempoStretcher: TempoStretcher
    private lateinit var repository: PlayerRepository

    @Before
    fun setUp() {
        val context = mock<Context>()
        val prefs = mock<SharedPreferences>()
        whenever(prefs.getStringSet(any(), any())).thenReturn(null)
        whenever(prefs.getBoolean(any(), any())).thenReturn(true)
        whenever(context.getSharedPreferences(any(), any())).thenReturn(prefs)
        tempoStretcher = mock()
        repository = PlayerRepository(context, mock(), tempoStretcher, mock())
    }

    private fun track(): MediaItem {
        val extras = Bundle().apply {
            putString("trackId", "track-1")
            putString("bpm", "86")
        }
        return MediaItem.Builder()
            .setMediaId("track-1")
            .setMediaMetadata(MediaMetadata.Builder().setExtras(extras).build())
            .build()
    }

    @Test
    fun correctBpmFromCadence_updatesBpmAndRestoresTargetCadenceSpeed() {
        repository.loadMediaItem(track())
        repository.setPlaybackSpeed(1.0f)

        // At 86 BPM and target 172, the selected rhythm factor is 2. Thus
        // 160 / (2 * 1.0) = 80 BPM. The new 80 BPM track needs 1.075x
        // with the same factor: 80 * 2 * 1.075 = 172 spm.
        val corrected = repository.correctBpmFromCadence(160f)

        assertEquals(80f, corrected!!, 0.001f)
        assertEquals(80f, repository.currentTrackBpm()!!, 0.001f)
        assertEquals(1.075f, repository.playbackSpeed.value, 0.001f)
        verify(tempoStretcher).setTempoFactor(1.075f)
    }

    @Test
    fun correctBpmFromCadence_ignoresInvalidCadence() {
        repository.loadMediaItem(track())
        repository.setPlaybackSpeed(1.0f)

        assertNull(repository.correctBpmFromCadence(Float.NaN))
        assertNull(repository.correctBpmFromCadence(0f))

        assertEquals(86f, repository.currentTrackBpm()!!, 0.001f)
        assertEquals(1.0f, repository.playbackSpeed.value, 0.001f)
    }
}
