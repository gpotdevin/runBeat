package com.bpmapp.audio.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.bpmapp.audio.audio.MediaItemFactory
import com.bpmapp.audio.audio.PlayerRepository
import com.bpmapp.audio.audio.TrackRepository
import com.bpmapp.audio.data.AppDatabase
import com.bpmapp.audio.data.PlaylistDao
import com.bpmapp.audio.data.TrackDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LibraryViewModelCsvImportTest {

    private lateinit var context: Context
    private lateinit var trackRepository: TrackRepository
    private lateinit var viewModel: LibraryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        shadowOf(context as Application).grantPermissions(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
        context.getSharedPreferences("runbeat", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("AppSettings", Context.MODE_PRIVATE).edit().clear().commit()

        val trackDao: TrackDao = mock {
            on { getAllTracks() } doReturn flowOf(emptyList())
            on { getFavoriteTracks() } doReturn flowOf(emptyList())
        }
        val playlistDao: PlaylistDao = mock {
            on { getAllPlaylists() } doReturn flowOf(emptyList())
            on { getAllPlaylistTracks() } doReturn flowOf(emptyList())
        }
        val appDatabase: AppDatabase = mock {
            on { trackDao() } doReturn trackDao
            on { playlistDao() } doReturn playlistDao
        }
        trackRepository = mock {
            on { allTracks } doReturn flowOf(emptyList())
        }
        val playerRepository: PlayerRepository = mock {
            on { targetCadence } doReturn MutableStateFlow(172f)
        }
        viewModel = LibraryViewModel(
            trackRepository,
            mock(),
            playerRepository,
            MediaItemFactory(),
            appDatabase,
            context
        )
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("runbeat", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("AppSettings", Context.MODE_PRIVATE).edit().clear().commit()
        Dispatchers.resetMain()
    }

    @Test
    fun importFromCsv_marksLibraryInitializedAndSuppressesAutomaticScan() = runBlocking {
        whenever(trackRepository.importFromCsv(any(), any())).thenReturn(1)

        viewModel.importFromCsv(Uri.parse("file:///tmp/library.csv"))

        withTimeout(2000) {
            while (!viewModel.hasScannedLibrary.value || !viewModel.scanOfferDismissed.value) {
                delay(10)
            }
        }
        assertTrue(viewModel.hasScannedLibrary.value)
        assertTrue(viewModel.scanOfferDismissed.value)
        val prefs = context.getSharedPreferences("runbeat", Context.MODE_PRIVATE)
        assertTrue(prefs.getBoolean("has_scanned_library", false))
        assertTrue(prefs.getBoolean("scan_offer_dismissed", false))
    }

    @Test
    fun importFromCsv_zeroRowsStillSuppressesAutomaticScan() = runBlocking {
        whenever(trackRepository.importFromCsv(any(), any())).thenReturn(0)

        viewModel.importFromCsv(Uri.parse("file:///tmp/empty-library.csv"))

        assertTrue(viewModel.scanOfferDismissed.value)
        val prefs = context.getSharedPreferences("runbeat", Context.MODE_PRIVATE)
        assertTrue(prefs.getBoolean("scan_offer_dismissed", false))
    }

    @Test
    fun deleteAllTracks_suppressesAutomaticScan() = runBlocking {
        whenever(trackRepository.deleteAllTracks()).thenReturn(1)

        viewModel.deleteAllTracks()

        withTimeout(2000) {
            while (!viewModel.scanOfferDismissed.value) {
                delay(10)
            }
        }
        assertTrue(viewModel.scanOfferDismissed.value)
        val prefs = context.getSharedPreferences("runbeat", Context.MODE_PRIVATE)
        assertTrue(prefs.getBoolean("scan_offer_dismissed", false))
    }

    @Test
    fun importFromCsv_withoutPermissionDoesNotImport() = runBlocking {
        shadowOf(context as Application).denyPermissions(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_EXTERNAL_STORAGE
        )

        viewModel.importFromCsv(Uri.parse("file:///tmp/library.csv"))

        verify(trackRepository, never()).importFromCsv(any(), any())
        assertFalse(viewModel.scanOfferDismissed.value)
    }
}
