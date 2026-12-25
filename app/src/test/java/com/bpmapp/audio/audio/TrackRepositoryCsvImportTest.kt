package com.bpmapp.audio.audio

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.bpmapp.audio.data.Track
import com.bpmapp.audio.data.TrackDao
import com.bpmapp.audio.data.TrackSource
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TrackRepositoryCsvImportTest {

    private lateinit var trackDao: TrackDao
    private lateinit var repository: TrackRepository

    @Before
    fun setUp() {
        trackDao = mock {
            on { getAllTracks() } doReturn flowOf(emptyList())
        }
        repository = TrackRepository(trackDao, mock<Context>())
    }

    private fun track(
        id: String,
        source: TrackSource = TrackSource.APP,
        bpm: Float? = null,
        size: Long? = null,
        title: String? = null
    ) = Track(
        id = id,
        relativePath = ".",
        fileName = "song.mp3",
        bpm = bpm,
        fileSizeBytes = size,
        durationMs = 180000L,
        source = source,
        metadataTitle = title
    )

    @Test
    fun fileAccessibility_checksLocalFileExistence() {
        val file = File.createTempFile("csv-track", ".mp3")
        try {
            assertTrue(repository.isTrackFileAccessible(track(file.absolutePath)))
            assertFalse(repository.isTrackFileAccessible(track(file.absolutePath + ".missing")))
        } finally {
            file.delete()
        }
    }

    @Test
    fun systemScan_matchesExistingTrackByUriAndPreservesCsvState() = runBlocking<Unit> {
        val existing = track(
            id = "file:///music/song.mp3",
            source = TrackSource.APP,
            bpm = 178.0f,
            title = "CSV title"
        )
        val scanned = track(
            id = existing.id,
            source = TrackSource.SYSTEM,
            size = 1000L,
            title = "System title"
        )
        whenever(trackDao.getTrackById(scanned.id)).thenReturn(flowOf(existing))
        whenever(trackDao.update(any())).thenReturn(1)

        assertTrue(repository.addOrMergeSystemTrack(scanned))

        val captor = argumentCaptor<Track>()
        verify(trackDao).update(captor.capture())
        assertEquals(existing.id, captor.firstValue.id)
        assertEquals(TrackSource.APP, captor.firstValue.source)
        assertEquals(178.0f, captor.firstValue.bpm!!, 0.01f)
        assertEquals("System title", captor.firstValue.metadataTitle)
        assertEquals(1000L, captor.firstValue.fileSizeBytes!!)
        verify(trackDao, never()).insertOrReplace(any())
    }

    @Test
    fun systemScan_matchesCsvTrackByFilenameWhenUriAndSizeDiffer() = runBlocking<Unit> {
        val existing = track(
            id = "file:///music/song.mp3",
            source = TrackSource.APP,
            bpm = 178.0f,
            title = "CSV title"
        )
        val scanned = track(
            id = "file:///other/song.mp3",
            source = TrackSource.SYSTEM,
            size = 1000L,
            title = "System title"
        )
        whenever(trackDao.getTrackById(scanned.id)).thenReturn(flowOf(null))
        whenever(trackDao.findTrackByFilenameAndSize("song.mp3", 1000L)).thenReturn(null)
        whenever(trackDao.findTrackByFilenameOnce("song.mp3")).thenReturn(existing)
        whenever(trackDao.update(any())).thenReturn(1)

        assertTrue(repository.addOrMergeSystemTrack(scanned))

        val captor = argumentCaptor<Track>()
        verify(trackDao).update(captor.capture())
        assertEquals(existing.id, captor.firstValue.id)
        assertEquals(TrackSource.APP, captor.firstValue.source)
        assertEquals(178.0f, captor.firstValue.bpm!!, 0.01f)
        verify(trackDao, never()).insertOrReplace(any())
    }

    @Test
    fun importFromCsv_skipsMissingFileAndUpdatesExistingTrack() = runBlocking<Unit> {
        val audioFile = File.createTempFile("existing-song", ".mp3")
        val csvFile = File.createTempFile("library", ".csv")
        val missingFile = File(csvFile.parentFile, "missing-${System.nanoTime()}.mp3")
        try {
            val audioUri = Uri.fromFile(audioFile).toString()
            val existing = track(
                id = audioUri,
                source = TrackSource.APP,
                bpm = 120.0f,
                title = "Old title"
            ).copy(fileName = audioFile.name)
            csvFile.writeText(
                "relativePath,fileName,title,artist,album,genre,bpm,notForRunning,isFavorite,filePath,durationMs\n" +
                    ".,${missingFile.name},Missing,Artist,Album,Genre,120,0,0,${Uri.fromFile(missingFile)},1000\n" +
                    ".,${audioFile.name},CSV title,CSV artist,CSV album,CSV genre,178,0,0,$audioUri,1000\n"
            )
            whenever(trackDao.getTrackById(any())).thenReturn(flowOf(null))
            whenever(trackDao.getTrackById(audioUri)).thenReturn(flowOf(existing))
            whenever(trackDao.findTrackByFilenameOnce(any())).thenReturn(null)
            whenever(trackDao.update(any())).thenReturn(1)
            whenever(trackDao.insertOrReplace(any())).thenReturn(1L)
            val repository = TrackRepository(
                trackDao,
                ApplicationProvider.getApplicationContext<Context>()
            )

            val count = repository.importFromCsv(Uri.fromFile(csvFile))

            assertEquals(1, count)
            val captor = argumentCaptor<Track>()
            verify(trackDao).update(captor.capture())
            assertEquals(audioUri, captor.firstValue.id)
            assertEquals("CSV title", captor.firstValue.metadataTitle)
            assertEquals(178.0f, captor.firstValue.bpm!!, 0.01f)
            verify(trackDao, never()).insertOrReplace(any())
        } finally {
            audioFile.delete()
            csvFile.delete()
        }
    }

    @Test
    fun importFromCsv_doesNotOpenAudioFileForId3() = runBlocking<Unit> {
        val csvFile = File.createTempFile("library", ".csv")
        val csvUri = Uri.fromFile(csvFile)
        val audioUri = "content://media/external/audio/media/42"
        val existing = track(
            id = audioUri,
            source = TrackSource.APP,
            bpm = 120.0f,
            title = "Old title"
        )
        val context = mock<Context>()
        val resolver = mock<ContentResolver>()
        try {
            csvFile.writeText(
                "relativePath,fileName,title,artist,album,genre,bpm,notForRunning,isFavorite,filePath,durationMs\n" +
                    ".,song.mp3,CSV title,CSV artist,CSV album,CSV genre,178,0,0,$audioUri,1000\n"
            )
            whenever(context.contentResolver).thenReturn(resolver)
            whenever(resolver.openInputStream(csvUri)).thenReturn(csvFile.inputStream())
            whenever(trackDao.getTrackById(audioUri)).thenReturn(flowOf(existing))
            whenever(trackDao.update(any())).thenReturn(1)
            val repository = TrackRepository(trackDao, context)

            val count = repository.importFromCsv(csvUri)

            assertEquals(1, count)
            val captor = argumentCaptor<Track>()
            verify(trackDao).update(captor.capture())
            assertEquals("CSV title", captor.firstValue.metadataTitle)
            assertEquals(178.0f, captor.firstValue.bpm!!, 0.01f)
            verify(resolver).openInputStream(csvUri)
            verifyNoMoreInteractions(resolver)
        } finally {
            csvFile.delete()
        }
    }
}
