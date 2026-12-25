package com.bpmapp.audio.audio

import android.content.Context
import android.net.Uri
import android.util.Log
import com.bpmapp.audio.data.Track
import com.bpmapp.audio.data.TrackDao
import com.bpmapp.audio.data.TrackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for managing the music library
 * Handles track storage, BPM data, CSV import, and system library integration
 */
@Singleton
class TrackRepository @Inject constructor(
    private val trackDao: TrackDao,
    @ApplicationContext private val context: Context
) {
    
    private val metadataEditor: MetadataEditor by lazy {
        MetadataEditor(context)
    }
    
    companion object {
        private const val TAG = "TrackRepository"
    }
    
    // All tracks in the library
    val allTracks: Flow<List<Track>> = trackDao.getAllTracks()
    
    /**
     * Get a specific track by its ID
     */
    fun getTrackById(trackId: String): Flow<Track?> {
        return trackDao.getTrackById(trackId)
    }
    
    /**
     * Add or update a track in the library
     */
    suspend fun addOrUpdateTrack(track: Track): Long {
        return withContext(Dispatchers.IO) {
            trackDao.insertOrReplace(track.withNormalizedBpm())
        }
    }
    
    /**
     * Update BPM for a specific track
     */
    suspend fun updateBpm(trackId: String, bpm: Float?): Int {
        return withContext(Dispatchers.IO) {
            val normalizedBpm = bpm?.let { BpmNormalizer.normalize(it) }
            if (bpm != null && normalizedBpm == null) return@withContext 0
            trackDao.updateBpm(trackId, normalizedBpm)
        }
    }
    
    /**
     * Mark a track as "not for running" (it does not feel right to run on)
     */
    suspend fun markTrackNotForRunning(trackId: String): Int =
        trackDao.updateNotForRunning(trackId, true)

    /**
     * Remove the "not for running" mark from a track
     */
    suspend fun unmarkTrackNotForRunning(trackId: String): Int =
        trackDao.updateNotForRunning(trackId, false)

    /**
     * Set the favorite flag for a track
     */
    suspend fun updateFavorite(trackId: String, isFavorite: Boolean): Int =
        trackDao.updateFavorite(trackId, isFavorite)

    /**
     * Delete a track from the library
     */
    suspend fun deleteTrack(trackId: String): Int {
        return withContext(Dispatchers.IO) {
            trackDao.delete(trackId)
        }
    }
    
    /**
     * Delete all tracks from the library
     */
    suspend fun deleteAllTracks(): Int {
        return withContext(Dispatchers.IO) {
            trackDao.deleteAll()
        }
    }
    
    /**
     * Import tracks from a CSV file
     * Expected format (matches CsvExporter):
     *   relativePath,fileName,title,artist,album,genre,bpm,notForRunning,isFavorite,filePath,durationMs
     * Example:
     *   Music/Pink Floyd/1969 - More,01 - Cirrus Minor.mp3,Cirrus Minor,Pink Floyd,More,Rock,,0,0,content://media/external/audio/media/1000057268,318222
     *
     * The filePath field (index 9) contains the playable URI (content:// or file://).
     * It is used directly as the track ID so imported tracks remain playable.
     *
     * Duplicate detection: Match by track URI first, then filename. Existing
     * metadata is merged with CSV data using MetadataMerger. Audio files are
     * not opened for ID3 metadata during CSV import.
     *
     * @param uri The URI of the CSV file
     * @param baseDirectory Optional base directory to prepend to relative paths (legacy fallback)
     * @return Number of tracks successfully imported
     */
    suspend fun importFromCsv(uri: Uri, baseDirectory: String? = null): Int = withContext(Dispatchers.IO) {
        var count = 0
        var lineNumber = 0

        Log.i(TAG, "Starting CSV import from: $uri")

        try {
            val inputStream = context.contentResolver.openInputStream(uri)
            if (inputStream == null) {
                Log.e(TAG, "Failed to open input stream for CSV: $uri")
                return@withContext 0
            }

            val reader = BufferedReader(InputStreamReader(inputStream))
            var line: String?
            var isHeader = true

            while (reader.readLine().also { line = it } != null) {
                lineNumber++

                if (isHeader) {
                    isHeader = false
                    continue
                }

                val nonNullLine = line!!
                val trimmedLine = nonNullLine.trim()
                if (trimmedLine.isEmpty()) continue

                val track = parseCsvLineSimple(trimmedLine, baseDirectory)
                if (track != null) {
                    try {
                        Log.d(TAG, "Processing CSV line $lineNumber: ${track.fileName}")

                        // Match by URI first, then filename for CSV exports whose
                        // MediaStore IDs differ between devices.
                        val existingTrack = trackDao.getTrackById(track.id).firstOrNull()
                            ?: trackDao.findTrackByFilenameOnce(track.fileName)

                        if (existingTrack == null && !isTrackFileAccessible(track)) {
                            Log.w(TAG, "Skipping CSV track because file is not accessible: ${track.fileName}")
                            continue
                        }

                        // CSV import is a separate ingestion path: reconcile only
                        // CSV data with the existing database, without reading file tags.
                        val csvData = createCsvDataMap(track)

                        val finalTrack = MetadataMerger.mergeIntoTrack(
                            existing = existingTrack,
                            id3Data = emptyMap(),
                            systemData = emptyMap(), // No system data for CSV import
                            csvData = csvData,
                            newId = track.id,
                            relativePath = track.relativePath,
                            fileName = track.fileName,
                            bpmFallback = track.bpm,
                            fileSizeBytes = existingTrack?.fileSizeBytes,
                            durationMs = track.durationMs,
                            source = TrackSource.APP
                        ).withNormalizedBpm()

                        if (existingTrack != null) {
                            Log.d(TAG, "Found existing track for ${track.fileName}, merging metadata")
                        } else {
                            Log.d(TAG, "Creating new track for ${track.fileName}")
                        }

                        // Save the final track
                        if (existingTrack != null) {
                            trackDao.update(finalTrack)
                        } else {
                            trackDao.insertOrReplace(finalTrack)
                        }

                        Log.d(TAG, "Successfully imported/updated track: ${finalTrack.fileName} with BPM: ${finalTrack.bpm}")
                        count++
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to insert/update track from line $lineNumber: ${track.fileName}", e)
                    }
                } else {
                    Log.w(TAG, "Failed to parse CSV line $lineNumber: $trimmedLine")
                }
            }

            reader.close()
            inputStream.close()

            Log.i(TAG, "Successfully imported $count tracks from CSV")
            count

        } catch (e: Exception) {
            Log.e(TAG, "Error importing CSV at line $lineNumber", e)
            count
        }
    }

    /**
     * Parse a CSV line in the CsvExporter format:
     *   relativePath,fileName,title,artist,album,genre,bpm,notForRunning,isFavorite,filePath,durationMs
     *
     * Field indices:
     *   0: relativePath, 1: fileName, 2: title, 3: artist, 4: album, 5: genre,
     *   6: bpm, 7: notForRunning, 8: isFavorite, 9: filePath, 10: durationMs
     *
     * The filePath field (index 9) is used as the track ID because it contains the
     * playable content:// or file:// URI. If it is empty, a file:// URI is
     * constructed from relativePath + fileName as a fallback.
     */
    private fun parseCsvLineSimple(line: String, baseDirectory: String? = null): Track? {
        val fields = parseCsvFields(line)

        if (fields.size < 2) {
            Log.w(TAG, "CSV line has insufficient fields (${fields.size}): $line")
            return null
        }

        val relativePath = fields[0].ifEmpty { "." }
        val fileName = fields[1]

        // Metadata fields (indices 2-5), empty when not present
        val metadataTitle = fields.getOrElse(2) { "" }.ifEmpty {
            fileName.substringBeforeLast(".").ifEmpty { fileName }
        }
        val metadataArtist = fields.getOrElse(3) { "" }.ifEmpty { null }
        val metadataAlbum = fields.getOrElse(4) { "" }.ifEmpty { null }
        val metadataGenre = fields.getOrElse(5) { "" }.ifEmpty { null }

        // BPM at index 6; empty, 0, or negative means unknown
        val bpm: Float? = fields.getOrElse(6) { "" }.toFloatOrNull()
            ?.takeIf { it > 0 }

        // notForRunning (7) and isFavorite (8) are exported but not restored on
        // CSV import; existing database values are preserved during metadata merging.

        // filePath at index 9 is the playable URI; use it as the track ID.
        // Fall back to constructing a file:// URI from relativePath + fileName.
        val filePathField = fields.getOrElse(9) { "" }
        val id = if (filePathField.isNotBlank()) {
            filePathField
        } else {
            val normalizedRelativePath = relativePath.trimEnd('/')
            val filePath = when {
                normalizedRelativePath.startsWith("/") -> "$normalizedRelativePath/$fileName"
                normalizedRelativePath == "." || normalizedRelativePath.isEmpty() ->
                    baseDirectory?.let { "$it/$fileName" } ?: fileName
                else -> baseDirectory?.let { "$it/$normalizedRelativePath/$fileName" }
                    ?: "$normalizedRelativePath/$fileName"
            }
            "file://$filePath"
        }

        // durationMs at index 10
        val durationMs = fields.getOrElse(10) { "" }.toLongOrNull()

        return Track(
            id = id,
            relativePath = relativePath.trimEnd('/'),
            fileName = fileName,
            bpm = bpm,
            fileSizeBytes = null, // not exported; filled from existing track or system scan
            durationMs = durationMs,
            source = TrackSource.APP,
            metadataTitle = metadataTitle,
            metadataArtist = metadataArtist,
            metadataAlbum = metadataAlbum,
            metadataGenre = metadataGenre,
            lastUpdated = System.currentTimeMillis()
        )
    }
    
    /**
     * Parse CSV fields handling quoted values
     * Example: a,b,"c,d",e -> [a, b, c,d, e]
     */
    private fun parseCsvFields(line: String): List<String> {
        val fields = mutableListOf<String>()
        var current = StringBuilder()
        var inQuotes = false
        var i = 0
        
        while (i < line.length) {
            when (val c = line[i]) {
                '"' -> {
                    inQuotes = !inQuotes
                    i++
                }
                ',' -> {
                    if (inQuotes) {
                        current.append(c)
                        i++
                    } else {
                        fields.add(current.toString().trim())
                        current = StringBuilder()
                        i++
                    }
                }
                else -> {
                    current.append(c)
                    i++
                }
            }
        }
        fields.add(current.toString().trim())
        return fields
    }
    
    /**
     * Check whether a CSV track can be resolved to an existing audio file.
     * Existing database tracks are merged without this check; it is only used
     * to avoid inserting new rows for missing files.
     */
    internal fun isTrackFileAccessible(track: Track): Boolean {
        val uri = Uri.parse(track.id)
        return when (uri.scheme) {
            "content" -> UriUtils.existsInMediaStore(context, uri) ||
                UriUtils.getFilePath(context, uri)?.let { File(it).exists() } == true
            "file" -> uri.path?.let { File(it).exists() } == true
            else -> File(track.id).exists()
        }
    }

    /**
     * Read ID3 metadata tags from the actual audio file for a track
     * 
     * @param track The track to read ID3 tags for
     * @return Map with keys "title", "artist", "album", "genre", "bpm",
     *         plus "runbeatFlags" (e.g. "NFR=1;FAV=1") when the file carries RunBeat flags
     */
    private suspend fun readId3TagsForTrack(track: Track): Map<String, String?> {
        return try {
            val uri = Uri.parse(track.id)
            val metadata = metadataEditor.readCompleteMetadata(uri)
            val flags = metadataEditor.readFlagsFromFile(uri)
            if (flags != null) {
                metadata + ("runbeatFlags" to MetadataEditor.formatFlags(flags.first, flags.second))
            } else {
                metadata
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read ID3 tags for ${track.fileName}: ${e.message}")
            emptyMap()
        }
    }
    
    /**
     * Convert a parsed CSV track into a metadata map for merging
     * Only includes explicitly provided fields (skips null metadata values)
     *
     * @param track The track parsed from CSV
     * @return Map with keys "title", "artist", "album", "genre", "bpm"
     */
    private fun createCsvDataMap(track: Track): Map<String, String?> {
        return mapOf(
            "title" to track.metadataTitle,
            "artist" to track.metadataArtist,
            "album" to track.metadataAlbum,
            "genre" to track.metadataGenre,
            "bpm" to track.bpm?.toString()
        )
    }
    
    /**
     * Create a track from basic file information
     * Used for manually adding tracks or from system library
     */
    fun createTrack(
        filePath: String,
        fileName: String,
        relativePath: String = ".",
        bpm: Float? = null,
        fileSizeBytes: Long? = null,
        durationMs: Long? = null,
        source: TrackSource = TrackSource.APP,
        metadataTitle: String? = null,
        metadataArtist: String? = null,
        metadataAlbum: String? = null,
        metadataGenre: String? = null,
        metadataTrackNumber: String? = null
    ): Track {
        return Track(
            id = filePath,
            relativePath = relativePath,
            fileName = fileName,
            bpm = bpm?.let { BpmNormalizer.normalize(it) },
            fileSizeBytes = fileSizeBytes,
            durationMs = durationMs,
            source = source,
            metadataTitle = metadataTitle,
            metadataArtist = metadataArtist,
            metadataAlbum = metadataAlbum,
            metadataGenre = metadataGenre,
            metadataTrackNumber = metadataTrackNumber,
            lastUpdated = System.currentTimeMillis()
        )
    }
    
    /**
     * Add a track from the system library, merging metadata from all sources.
     * 
     * Existing tracks are matched by URI first, then by filename and file size,
     * with a filename fallback for CSV imports whose MediaStore IDs differ.
     * Their metadata is merged with ID3 tags and system library data, preserving
     * BPM and favorites while filling in genre/artist/album when needed.
     * 
     * @param track The system library track to add
     * @return true if the track was added or updated successfully
     */
    suspend fun addOrMergeSystemTrack(track: Track): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val id3Data = readId3TagsForTrack(track)
                Log.d(TAG, "ID3 data for system track ${track.fileName}: $id3Data")
                
                val systemData = mapOf(
                    "title" to track.metadataTitle,
                    "artist" to track.metadataArtist,
                    "album" to track.metadataAlbum,
                    "genre" to track.metadataGenre,
                    "trackNumber" to track.metadataTrackNumber
                )
                
                val existingTrack = trackDao.getTrackById(track.id).firstOrNull()
                    ?: track.fileSizeBytes?.let { fileSize ->
                        trackDao.findTrackByFilenameAndSize(track.fileName, fileSize)
                    }
                    ?: trackDao.findTrackByFilenameOnce(track.fileName)
                
                val finalTrack = MetadataMerger.mergeIntoTrack(
                    existing = existingTrack,
                    id3Data = id3Data,
                    systemData = systemData,
                    csvData = emptyMap(),
                    newId = track.id,
                    relativePath = track.relativePath,
                    fileName = track.fileName,
                    bpmFallback = track.bpm,
                    fileSizeBytes = track.fileSizeBytes,
                    durationMs = track.durationMs,
                    source = track.source
                ).withNormalizedBpm()
                
                if (existingTrack != null) {
                    trackDao.update(finalTrack)
                } else {
                    trackDao.insertOrReplace(finalTrack)
                }
                
                // Persist RunBeat flags read from the file's tags (notForRunning/isFavorite)
                MetadataEditor.parseFlags(id3Data["runbeatFlags"])?.let { flags ->
                    trackDao.updateNotForRunning(finalTrack.id, flags.first)
                    trackDao.updateFavorite(finalTrack.id, flags.second)
                }
                
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to add/update system track: ${track.fileName}", e)
                false
            }
        }
    }
    
    /**
     * Check if a track exists by filename and file size (for duplicate detection)
     * and return the full existing track for merging
     */
    suspend fun findTrackByFilenameAndSizeOnce(fileName: String, fileSizeBytes: Long): Track? {
        return withContext(Dispatchers.IO) {
            trackDao.findTrackByFilenameAndSize(fileName, fileSizeBytes)
        }
    }
    
    // ==================== Metadata Editing Methods ====================

    private val metadataWorker: MetadataWorker by lazy {
        MetadataWorker(context, metadataEditor)
    }

    /**
     * Save BPM value to the audio file's metadata
     *
     * @param trackId The ID of the track
     * @param bpm The BPM value to save
     * @return the detailed [TagWriteResult] describing success or the failure reason
     */
    suspend fun saveBpmToFileMetadata(trackId: String, bpm: Float): TagWriteResult {
        return withContext(Dispatchers.IO) {
            val track = trackDao.getTrackById(trackId).firstOrNull() ?: run {
                Log.e(TAG, "Track not found: $trackId")
                return@withContext TagWriteResult.Other("Track not found: $trackId")
            }

            val uri = Uri.parse(track.id)
            metadataEditor.saveBpmToFile(uri, bpm)
        }
    }

    /**
     * Read BPM value from the audio file's metadata (ID3 tag)
     * 
     * @param trackId The ID of the track
     * @return The BPM value if found, null otherwise
     */
    suspend fun readBpmFromFileMetadata(trackId: String): Float? {
        return withContext(Dispatchers.IO) {
            val track = trackDao.getTrackById(trackId).firstOrNull() ?: run {
                Log.e(TAG, "Track not found: $trackId")
                return@withContext null
            }

            val uri = Uri.parse(track.id)
            metadataEditor.readBpmFromFile(uri)
        }
    }

    /**
     * Sync BPM from database to file metadata for a specific track
     * 
     * @param trackId The ID of the track
     * @return true if successful, false otherwise
     */
    suspend fun syncBpmToFileMetadata(trackId: String): Boolean {
        return withContext(Dispatchers.IO) {
            val track = trackDao.getTrackById(trackId).firstOrNull() ?: run {
                Log.e(TAG, "Track not found: $trackId")
                return@withContext false
            }

            val bpm = track.bpm ?: run {
                Log.w(TAG, "Track has no BPM set: $trackId")
                return@withContext false
            }

            saveBpmToFileMetadata(trackId, bpm).isSuccess
        }
    }

    /**
     * Sync BPM from database to file metadata for all tracks
     * Uses parallel processing for better performance
     * 
     * @param concurrency Number of concurrent operations (default: 4)
     * @param onProgress Optional progress callback
     * @return Number of tracks successfully synced
     */
    suspend fun syncAllBpmToFileMetadata(
        concurrency: Int = MetadataWorker.DEFAULT_CONCURRENCY,
        onProgress: (MetadataWorker.MetadataProgress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        val tracks = trackDao.getTracksWithKnownBpm().firstOrNull() ?: return@withContext 0
        
        var finalSuccessCount = 0
        
        metadataWorker.processTracksInParallel(
            tracks = tracks,
            concurrency = concurrency,
            onProgress = onProgress,
            onComplete = { result ->
                finalSuccessCount = result.successCount
                Log.i(TAG, "Synced BPM to file metadata for ${result.successCount} tracks, ${result.failedCount} failed")
            }
        )
        
        finalSuccessCount
    }
    
    /**
     * Check if a track's file can be modified for metadata editing
     * 
     * @param trackId The ID of the track
     * @return true if the file can be modified, false otherwise
     */
    suspend fun canModifyTrackFileMetadata(trackId: String): Boolean {
        return try {
            val track = trackDao.getTrackById(trackId).firstOrNull() ?: return false
            val uri = Uri.parse(track.id)
            metadataEditor.isFileWritable(uri) && metadataEditor.canHandleFile(uri)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if metadata editing is available on this device
     */
    fun isMetadataEditingAvailable(): Boolean {
        return metadataEditor.isTagEditingAvailable()
    }
    
    /**
     * Get the URIs of the given tracks that are not writable right now
     * (neither via a URI grant nor via a resolved writable file path).
     * Used to decide whether a MediaStore write request is needed before
     * saving BPM tags to files.
     */
    suspend fun getUrisNeedingWriteAccess(trackIds: List<String>): List<Uri> = withContext(Dispatchers.IO) {
        trackIds.mapNotNull { trackId ->
            trackDao.getTrackById(trackId).firstOrNull()?.let { track ->
                // MediaStore.createWriteRequest only accepts content:// URIs;
                // CSV-imported tracks carry file:// URIs, so map them first.
                UriUtils.toMediaStoreAudioUri(context, Uri.parse(track.id))
            }
        }.filter { UriUtils.existsInMediaStore(context, it) }
            .filter { !metadataEditor.isFileWritable(it) }
    }

    /**
     * Get the content URI of a track, or null when the track is unknown.
     */
    suspend fun getTrackUri(trackId: String): Uri? = withContext(Dispatchers.IO) {
        trackDao.getTrackById(trackId).firstOrNull()?.let { Uri.parse(it.id) }
    }

    /**
     * Check whether the track's file can be written right now (URI grant or
     * writable resolved file path), without attempting any write.
     */
    suspend fun canWriteTrackFileNow(trackId: String): Boolean = withContext(Dispatchers.IO) {
        val track = trackDao.getTrackById(trackId).firstOrNull() ?: return@withContext false
        metadataEditor.isFileWritable(Uri.parse(track.id))
    }
    
    /**
     * Get the IDs of all tracks that have a BPM value
     */
    suspend fun getTracksWithKnownBpmIds(): List<String> = withContext(Dispatchers.IO) {
        (trackDao.getTracksWithKnownBpm().firstOrNull() ?: emptyList()).map { it.id }
    }
    
    /**
     * Create an IntentSender for a MediaStore write request covering the
     * given URIs (Android 11+), or null when not applicable
     */
    fun createWriteRequestIntentSender(uris: List<Uri>): android.content.IntentSender? {
        // Stale URIs (file gone from MediaStore) make the provider reject the
        // whole request with "Invalid Uri"; drop them first.
        val valid = uris.filter { UriUtils.existsInMediaStore(context, it) }
        if (valid.isEmpty()) return null
        return com.bpmapp.audio.util.PermissionUtils.createWriteRequestIntentSender(context, valid)
    }
    
    /**
     * Check whether the legacy storage permission (Android 10 and below) is granted
     */
    fun hasLegacyStoragePermission(): Boolean {
        return com.bpmapp.audio.util.PermissionUtils.hasLegacyStoragePermission(context)
    }

    private fun Track.withNormalizedBpm(): Track =
        copy(bpm = bpm?.let { BpmNormalizer.normalize(it) })
}
