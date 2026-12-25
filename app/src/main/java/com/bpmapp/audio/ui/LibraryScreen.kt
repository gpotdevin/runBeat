package com.bpmapp.audio.ui

import android.Manifest
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bpmapp.audio.R
import com.bpmapp.audio.audio.CadenceMatcher
import com.bpmapp.audio.ui.components.TrackCard
import com.bpmapp.audio.data.Playlist
import com.bpmapp.audio.data.Track
import com.bpmapp.audio.data.TrackSource
import com.bpmapp.audio.ui.theme.AppSpacing
import com.bpmapp.audio.ui.theme.BpmAppTheme
import com.bpmapp.audio.ui.theme.TouchTargets
import com.bpmapp.audio.ui.theme.bpmColor
import com.bpmapp.audio.ui.theme.speedFactorColor
import com.bpmapp.audio.ui.theme.touchTarget
import com.bpmapp.audio.util.PermissionUtils
import com.bpmapp.audio.util.WriteAccess
import com.bpmapp.audio.viewmodel.LibraryViewModel
import com.bpmapp.audio.viewmodel.LibraryViewModel.BrowseDimension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DecimalFormat

/**
 * Library Screen for managing the music library
 * Displays tracks with their BPM information
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalComposeUiApi::class
)
@Composable
fun LibraryScreen(
    onTrackSelected: (Track) -> Unit,
    onBack: () -> Unit,
    onPlayAllTracks: (List<Track>) -> Unit = {},
    onPlayTrack: (Track) -> Unit = {},
    onAddToUpcoming: (Track) -> Unit = {},
    onAddToUpcomingBatch: (List<Track>) -> Unit = {},
    targetCadence: Int = 172,
    libraryViewModel: LibraryViewModel? = null
) {
    // Use the provided (Activity-scoped) ViewModel so library filters persist across
    // navigation. Fall back to a destination-scoped instance when none is supplied.
    val viewModel = libraryViewModel ?: hiltViewModel()
    val cadenceMatcher = remember { CadenceMatcher() }
    
    // Tab state
    val tabTitles = listOf(stringResource(R.string.library_tab_all), stringResource(R.string.library_tab_playlists), stringResource(R.string.library_tab_favorites))
    val selectedTabIndex by viewModel.selectedTabIndex.collectAsState()
    
    val isLoading by viewModel.isLoading.collectAsState(false)
    val importCount by viewModel.importCount.collectAsState(0)
    val errorMessage by viewModel.errorMessage.collectAsState(null)
    val isAnalyzingLibrary by viewModel.isAnalyzingLibrary.collectAsState(false)
    val analysisProgress by viewModel.analysisProgress.collectAsState(0 to 0)
    val analysisResults by viewModel.analysisResults.collectAsState(0)
    val isResolvingBpm by viewModel.isResolvingBpm.collectAsState(false)
    val bpmResolutionProgress by viewModel.bpmResolutionProgress.collectAsState(0 to 0)
    val snackbarHostState = remember { SnackbarHostState() }
    
    // Search and filter state from ViewModel
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedArtists by viewModel.selectedArtists.collectAsState()
    val selectedAlbums by viewModel.selectedAlbums.collectAsState()
    val selectedGenres by viewModel.selectedGenres.collectAsState()
    val artistOptions by viewModel.artistOptions.collectAsState(emptyList())
    val albumOptions by viewModel.albumOptions.collectAsState(emptyList())
    val genreOptions by viewModel.genreOptions.collectAsState(emptyList())
    val pathOptions by viewModel.pathOptions.collectAsState(listOf(emptyList()))
    val browseDimension by viewModel.browseDimension.collectAsState()
    val selectedPathLevels by viewModel.selectedPathLevels.collectAsState()
    val filteredBaseTracks by viewModel.filteredTracks.collectAsState(emptyList())
    val favoriteTracks by viewModel.favoriteTracks.collectAsState(emptyList())
    val hasScannedLibrary by viewModel.hasScannedLibrary.collectAsState()
    val scanOfferDismissed by viewModel.scanOfferDismissed.collectAsState()
    val playlists by viewModel.playlists.collectAsState(emptyList())
    val playlistTrackMap by viewModel.playlistTrackMap.collectAsState(emptyMap())
    
    // Focus and keyboard controllers for dismissing the search field
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    
    // Filter state (persisted in the Activity-scoped ViewModel)
    val showOnlyKnownBpm by viewModel.showOnlyKnownBpm.collectAsState()
    val filterBySpeedFactor by viewModel.filterBySpeedFactor.collectAsState()
    val filterByWideSpeedFactor by viewModel.filterByWideSpeedFactor.collectAsState()
    val filterExcludeNotForRunning by viewModel.filterExcludeNotForRunning.collectAsState()
    val filterFavoritesOnly by viewModel.filterFavoritesOnly.collectAsState()

    // Sort state - default to BPM sort (persisted in the Activity-scoped ViewModel)
    val sortByBpm by viewModel.sortByBpm.collectAsState()
    val sortByAlbum by viewModel.sortByAlbum.collectAsState()
    val sortByArtist by viewModel.sortByArtist.collectAsState()
    val sortDescending by viewModel.sortDescending.collectAsState()
    
    // Multi-select state
    var selectedTrackIds by rememberSaveable { mutableStateOf(setOf<String>()) }
    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    
    // Dialog state
    var showClearDialog by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showSyncMetadataDialog by remember { mutableStateOf(false) }
    var showMetadataSaveConfirmDialog by remember { mutableStateOf(false) }
    var showScanLibraryOfferDialog by remember { mutableStateOf(false) }
    var selectedTrackForMetadata by remember { mutableStateOf<Track?>(null) }
    var showEditBpmDialog by remember { mutableStateOf(false) }
    var editBpmInput by remember { mutableStateOf("") }
    
    // Playlist dialog state
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var playlistNameInput by remember { mutableStateOf("") }
    var playlistBeingRenamed by remember { mutableStateOf<Playlist?>(null) }
    var playlistBeingDeleted by remember { mutableStateOf<Playlist?>(null) }
    var playlistPendingExport by remember { mutableStateOf<Playlist?>(null) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var targetTrackIds by remember { mutableStateOf<List<String>>(emptyList()) }
    
    // Check if we need to show scan library dialog on first launch
    LaunchedEffect(Unit) {
        if (filteredBaseTracks.isEmpty() && !hasScannedLibrary && !scanOfferDismissed) {
            showScanLibraryOfferDialog = true
        }
    }
    
    // Permission state. Re-checked on every ON_RESUME so the screen refreshes
    // after the runtime dialog or a return from the system settings page.
    val context = LocalContext.current
    val requiredPermission = PermissionUtils.requiredReadMediaAudioPermission()
    var hasPermission by remember {
        mutableStateOf(PermissionUtils.hasReadMediaAudioPermission(context))
    }
    // Set when a denial proves the system dialog will no longer be shown
    var permissionPermanentlyDenied by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = PermissionUtils.hasReadMediaAudioPermission(context)
                if (hasPermission) permissionPermanentlyDenied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    
    // Metadata editing state
    // Pending BPM-to-file action to run once file write access is granted
    var pendingFileWriteAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    
    // Launcher for the system dialog granting write access to specific files (Android 11+)
    val writeAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            // Persist the write grants so tag writing keeps working after
            // process death / reboot (MediaStore write request, Android 11+)
            PermissionUtils.takePersistableWriteGrants(context, result.data)
            pendingFileWriteAction?.invoke()
        }
        pendingFileWriteAction = null
    }

    // Launcher for the legacy storage permission (Android 10 and below)
    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingFileWriteAction?.invoke()
        }
        pendingFileWriteAction = null
    }

    // SAF launcher for exporting a playlist to an M3U file. The suggested
    // filename is set from the pending playlist when launching.
    val scope = rememberCoroutineScope()
    val m3uExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri: Uri? ->
        val playlist = playlistPendingExport
        playlistPendingExport = null
        if (uri != null && playlist != null) {
            scope.launch {
                val result = viewModel.exportPlaylistToM3u(playlist.id, uri)
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (result.isSuccess) R.string.playlist_export_success
                        else R.string.playlist_export_failed
                    )
                )
            }
        }
    }
    
    /**
     * Act on the result of a write-access check: run the pending action,
     * launch the system grant dialog, or report the denial.
     */
    fun proceedWithFileWrite(access: com.bpmapp.audio.util.WriteAccess) {
        when (access) {
            com.bpmapp.audio.util.WriteAccess.Granted -> {
                pendingFileWriteAction?.invoke()
                pendingFileWriteAction = null
            }
            is com.bpmapp.audio.util.WriteAccess.WriteRequest -> writeAccessLauncher.launch(
                androidx.activity.result.IntentSenderRequest.Builder(access.intentSender).build()
            )
            com.bpmapp.audio.util.WriteAccess.LegacyPermissionNeeded -> legacyWritePermissionLauncher.launch(
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            com.bpmapp.audio.util.WriteAccess.Denied -> {
                pendingFileWriteAction = null
                viewModel.setError(context.getString(R.string.error_write_access_denied))
            }
        }
    }
    val isMetadataEditingAvailable = remember { 
        viewModel.isMetadataEditingAvailable()
    }
    val isSavingMetadata by viewModel.isSavingMetadata.collectAsState(false)
    val metadataSaveProgress by viewModel.metadataSaveProgress.collectAsState(0 to 0)
    val metadataSaveResults by viewModel.metadataSaveResults.collectAsState(0)
    val metadataError by viewModel.metadataError.collectAsState(null)
    
    // Permission request launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            viewModel.scanSystemLibrary()
        } else {
            // A denial without rationale means the system will no longer
            // show the dialog: route the user to the app settings instead
            val activity = context as? android.app.Activity
            if (activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, requiredPermission)
            ) {
                permissionPermanentlyDenied = true
            }
            viewModel.setError(context.getString(R.string.error_permission_denied_scan))
        }
    }
    
    // Check if any filter is active
    val hasActiveFilter = remember(
        showOnlyKnownBpm, filterBySpeedFactor, filterByWideSpeedFactor,
        filterExcludeNotForRunning, filterFavoritesOnly, searchQuery,
        selectedArtists, selectedAlbums, selectedGenres,
        selectedPathLevels
    ) {
        showOnlyKnownBpm || filterBySpeedFactor || filterByWideSpeedFactor ||
            filterExcludeNotForRunning || filterFavoritesOnly ||
            searchQuery.isNotBlank() ||
            selectedArtists.isNotEmpty() || selectedAlbums.isNotEmpty() || selectedGenres.isNotEmpty() ||
            selectedPathLevels.any { it.isNotEmpty() }
    }

    // Filtered and sorted tracks. Search, BPM-known and speed-factor filtering
    // now live in the ViewModel so the dimension chip options reflect those
    // filters too; the screen only applies sorting here.
    val filteredTracks = remember(filteredBaseTracks, sortByBpm, sortByAlbum, sortByArtist, sortDescending) {
        filteredBaseTracks
            .sortedWith(
                when {
                    sortByBpm -> {
                        if (sortDescending) {
                            compareByDescending<Track> { if (it.bpm != null && it.bpm > 0) it.bpm else Float.NEGATIVE_INFINITY }
                                .thenBy { it.fileName.lowercase() }
                        } else {
                            compareBy<Track> { if (it.bpm != null && it.bpm > 0) it.bpm else Float.POSITIVE_INFINITY }
                                .thenBy { it.fileName.lowercase() }
                        }
                    }
                    sortByAlbum -> {
                        if (sortDescending) {
                            compareByDescending<Track> { it.metadataAlbum?.lowercase() ?: it.fileName.lowercase() }
                                .thenBy { it.fileName.lowercase() }
                        } else {
                            compareBy<Track> { it.metadataAlbum?.lowercase() ?: it.fileName.lowercase() }
                                .thenBy { it.fileName.lowercase() }
                        }
                    }
                    sortByArtist -> {
                        if (sortDescending) {
                            compareByDescending<Track> { it.metadataArtist?.lowercase() ?: it.fileName.lowercase() }
                                .thenBy { it.metadataAlbum?.lowercase() ?: it.fileName.lowercase() }
                                .thenBy { it.metadataTrackNumber?.substringBefore("/")?.toIntOrNull() ?: Int.MAX_VALUE }
                                .thenBy { it.metadataTitle?.lowercase() ?: it.fileName.lowercase() }
                        } else {
                            compareBy<Track>(
                                { it.metadataArtist?.lowercase() ?: it.fileName.lowercase() },
                                { it.metadataAlbum?.lowercase() ?: it.fileName.lowercase() },
                                { it.metadataTrackNumber?.substringBefore("/")?.toIntOrNull() ?: Int.MAX_VALUE },
                                { it.metadataTitle?.lowercase() ?: it.fileName.lowercase() }
                            )
                        }
                    }
                    else -> {
                        hierarchicalTrackOrder()
                    }
                }
            )
    }

    // Preserve selection when filters change - remove tracks not in filtered list
    LaunchedEffect(filteredTracks) {
        selectedTrackIds = selectedTrackIds.filter { trackId ->
            filteredTracks.any { it.id == trackId }
        }.toSet()
        // Exit multi-select mode if no tracks are selected
        if (selectedTrackIds.isEmpty()) {
            multiSelectMode = false
        }
    }
    
    // Show success message when import completes
    if (importCount > 0) {
        LaunchedEffect(importCount) {
            viewModel.clearImportCount()
        }
    }
    
    // Overflow menu state
    var showOverflowMenu by remember { mutableStateOf(false) }
    
    // Search state - show the field when a query is active so it stays visible
    var showSearchField by remember { mutableStateOf(searchQuery.isNotBlank()) }
    
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    if (showSearchField) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xxs)
                        ) {
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { viewModel.onSearchQueryChange(it) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                }),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                stringResource(R.string.library_search_tracks),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }
                    } else {
                        Text(
                            "Library",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(AppSpacing.xxl)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.library_close),
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    // Search icon
                    IconButton(
                        onClick = {
                            showSearchField = !showSearchField
                            if (!showSearchField && searchQuery.isNotBlank()) {
                                viewModel.clearSearch()
                            }
                        },
                        modifier = Modifier.size(AppSpacing.xxl)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.library_search_content_desc),
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    
                    // Overflow menu
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.size(AppSpacing.xxl)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.library_menu),
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            modifier = Modifier.widthIn(min = 200.dp, max = 280.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_menu_scan), style = MaterialTheme.typography.bodyMedium) },
                                onClick = { 
                                    if (hasPermission) {
                                        viewModel.scanSystemLibrary()
                                    } else {
                                        showPermissionDialog = true
                                    }
                                    showOverflowMenu = false
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.library_menu_scan),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }
                            )
                            
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_menu_analyze), style = MaterialTheme.typography.bodyMedium) },
                                onClick = { 
                                    if (!isAnalyzingLibrary) {
                                        viewModel.analyzeLibraryBpm()
                                    }
                                    showOverflowMenu = false
                                },
                                enabled = !isAnalyzingLibrary,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Timer,
                                        contentDescription = stringResource(R.string.library_menu_analyze),
                                        modifier = Modifier.size(18.dp),
                                        tint = if (isAnalyzingLibrary) {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        }
                                    )
                                }
                            )
                            
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_menu_clear), style = MaterialTheme.typography.bodyMedium) },
                                onClick = { 
                                    showClearDialog = true
                                    showOverflowMenu = false
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.library_menu_clear),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            )
                            
                            // Sync Metadata (if available)
                            if (isMetadataEditingAvailable) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.library_menu_sync), style = MaterialTheme.typography.bodyMedium) },
                                    onClick = { 
                                        showSyncMetadataDialog = true
                                        showOverflowMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Sync,
                                            contentDescription = stringResource(R.string.library_menu_sync),
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                )
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        },
        snackbarHost = { 
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(AppSpacing.sm)
            )
        }
    ) { paddingValues ->
        val lazyListState = rememberLazyListState()
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues)
                .imePadding()
                .pointerInput(Unit) {
                    detectTapGestures {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                }
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                 // TabRow for All, Playlists, Favorites
                 TabRow(
                    selectedTabIndex = selectedTabIndex,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { viewModel.setSelectedTabIndex(index) },
                            text = { Text(title, style = MaterialTheme.typography.bodyMedium) }
                        )
                    }
                }
                
                // Filter Chips (All tab only - BPM Known / Speed filters)
                if (selectedTabIndex == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasActiveFilter) {
                            TextButton(
                                onClick = { viewModel.clearAllFilters() },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.library_clear_filters),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                        }
                        FilterChip(
                            label = stringResource(R.string.library_filter_bpm_known),
                            selected = showOnlyKnownBpm,
                            onSelected = { viewModel.setShowOnlyKnownBpm(it) },
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        FilterChip(
                            label = stringResource(R.string.library_filter_speed),
                            selected = filterBySpeedFactor,
                            onSelected = { viewModel.setFilterBySpeedFactor(it) },
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        FilterChip(
                            label = stringResource(R.string.library_filter_speed_wide),
                            selected = filterByWideSpeedFactor,
                            onSelected = { viewModel.setFilterByWideSpeedFactor(it) },
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        FilterChip(
                            label = stringResource(R.string.library_filter_not_for_running),
                            selected = filterExcludeNotForRunning,
                            onSelected = { viewModel.setFilterExcludeNotForRunning(it) },
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        FilterChip(
                            label = stringResource(R.string.library_filter_favorites),
                            selected = filterFavoritesOnly,
                            onSelected = { viewModel.setFilterFavoritesOnly(it) },
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                
                // Browse-by dimension selector + chips (All tab only). One
                // dimension is visible at a time; switching dimension does not
                // clear selections made in other dimensions.
                if (selectedTabIndex == 0) {
                    val dimensionOptions = listOf(
                        BrowseDimension.GENRE to stringResource(R.string.library_browse_genre),
                        BrowseDimension.ARTIST to stringResource(R.string.library_browse_artist),
                        BrowseDimension.ALBUM to stringResource(R.string.library_browse_album),
                        BrowseDimension.PATH to stringResource(R.string.library_browse_path)
                    )
                    val activeOptions: List<String> = when (browseDimension) {
                        BrowseDimension.ARTIST -> artistOptions
                        BrowseDimension.ALBUM -> albumOptions
                        BrowseDimension.GENRE -> genreOptions
                        BrowseDimension.PATH -> pathOptions.getOrElse(0) { emptyList() }
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
                    ) {
                        // Segmented "Browse by" selector
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxxs),
                            contentPadding = PaddingValues(horizontal = AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                Text(
                                    stringResource(R.string.library_browse_by),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = AppSpacing.xxs)
                                )
                            }
                            items(dimensionOptions.size) { index ->
                                val (dimension, label) = dimensionOptions[index]
                                FilterChip(
                                    label = label,
                                    selected = browseDimension == dimension,
                                    onSelected = { viewModel.setBrowseDimension(dimension) },
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        // Chips for the active dimension
                        if (activeOptions.isNotEmpty()) {
                            // Breadcrumb prefix for Path dimension: shows the
                            // current drill-down path as a read-only label
                            // inside the same scrollable row as the level-0
                            // chips so the user can scroll to see the full path.
                            val pathBreadcrumb = if (browseDimension == BrowseDimension.PATH) {
                                selectedPathLevels
                                    .mapIndexedNotNull { _, selection ->
                                        if (selection.isEmpty()) null
                                        else selection.joinToString(", ") { it.substringAfterLast('/') }
                                    }
                                    .joinToString(" → ")
                            } else null

                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxxs),
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (pathBreadcrumb != null && pathBreadcrumb.isNotBlank()) {
                                    item {
                                        Text(
                                            stringResource(R.string.library_path_breadcrumb, pathBreadcrumb),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(end = AppSpacing.xxs),
                                            maxLines = 1
                                        )
                                    }
                                }
                                items(activeOptions, key = { it }) { option ->
                                    when (browseDimension) {
                                        BrowseDimension.ARTIST -> FilterChip(
                                            label = option,
                                            selected = selectedArtists.contains(option),
                                            onSelected = { viewModel.toggleArtist(option) },
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                        BrowseDimension.ALBUM -> FilterChip(
                                            label = option,
                                            selected = selectedAlbums.contains(option),
                                            onSelected = { viewModel.toggleAlbum(option) },
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        BrowseDimension.GENRE -> FilterChip(
                                            label = option,
                                            selected = selectedGenres.contains(option),
                                            onSelected = { viewModel.toggleGenre(option) },
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        BrowseDimension.PATH -> {
                                            val level0 = selectedPathLevels.getOrElse(0) { emptySet() }
                                            FilterChip(
                                                label = option,
                                                selected = level0.contains(option),
                                                onSelected = {
                                                    viewModel.setPathLevel0(
                                                        if (level0.contains(option)) null else option
                                                    )
                                                },
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Path drill-down: deeper folder levels, rendered as a
                        // stack of chip rows (one per depth). Each row appears
                        // only when the parent level has a selection.
                        if (browseDimension == BrowseDimension.PATH && pathOptions.size > 1) {
                            // One chip row per drill-down level (depth 1+).
                            for (depth in 1 until pathOptions.size) {
                                val levelOptions = pathOptions[depth]
                                if (levelOptions.isEmpty()) break
                                val parentLabel = selectedPathLevels
                                    .getOrElse(depth - 1) { emptySet() }
                                    .joinToString(", ") { it.substringAfterLast('/') }
                                val levelSelection = selectedPathLevels.getOrElse(depth) { emptySet() }
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxxs),
                                    contentPadding = PaddingValues(horizontal = AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    item {
                                        Text(
                                            stringResource(R.string.library_in_folder, parentLabel),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(end = AppSpacing.xxs),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                    items(levelOptions, key = { "$depth-$it" }) { pathPrefix ->
                                        FilterChip(
                                            label = pathPrefix.substringAfterLast('/'),
                                            selected = levelSelection.contains(pathPrefix),
                                            onSelected = { viewModel.togglePathAtDepth(depth, pathPrefix) },
                                            color = if (depth % 2 == 1)
                                                MaterialTheme.colorScheme.secondary
                                            else
                                                MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                
                // Main content area
                Box(modifier = Modifier.weight(1f)) {
                    // Progress overlay for library BPM analysis
                    if (selectedTabIndex == 0 && isAnalyzingLibrary) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                                .clickable(enabled = false) {},
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    stringResource(R.string.library_analyzing),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                analysisProgress.let { (completed, total) ->
                                    Text(
                                        stringResource(R.string.library_processing_tracks, completed, total),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                    
                    // Slim progress banner while resolving BPM for tracks
                    // being added to the upcoming playlist
                    if (selectedTabIndex == 0 && isResolvingBpm) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
                        ) {
                            bpmResolutionProgress.let { (completed, total) ->
                                if (total > 0) {
                                    LinearProgressIndicator(
                                        progress = completed.toFloat() / total,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.library_analyzing_bpm),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Multi-select menu overlay (appears on top of the list when in multi-select mode)
                    if (selectedTabIndex == 0 && multiSelectMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.xs, start = AppSpacing.xs, end = AppSpacing.xs)
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(vertical = AppSpacing.xxs)
                                .horizontalScroll(rememberScrollState())
                                .zIndex(1f),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxxs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { 
                                    multiSelectMode = false
                                    selectedTrackIds = setOf()
                                },
                                modifier = Modifier.height(AppSpacing.xxl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Text(stringResource(R.string.library_cancel))
                            }
                            Button(
                                onClick = {
                                    selectedTrackIds = filteredTracks.map { it.id }.toSet()
                                },
                                enabled = filteredTracks.isNotEmpty(),
                                modifier = Modifier.height(AppSpacing.xxl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Text(stringResource(R.string.library_select_all))
                            }
                            Button(
                                onClick = { 
                                    val selectedTracks = filteredTracks.filter { selectedTrackIds.contains(it.id) }
                                    onPlayAllTracks(selectedTracks)
                                    selectedTrackIds = setOf()
                                    multiSelectMode = false
                                },
                                enabled = selectedTrackIds.isNotEmpty(),
                                modifier = Modifier.height(AppSpacing.xxl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.tertiary,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                Text(stringResource(R.string.library_play_count, selectedTrackIds.size))
                            }
                            Button(
                                onClick = {
                                    targetTrackIds = selectedTrackIds.toList()
                                    showAddToPlaylistDialog = true
                                },
                                enabled = selectedTrackIds.isNotEmpty(),
                                modifier = Modifier.height(AppSpacing.xxl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlaylistAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                Text(stringResource(R.string.library_playlist))
                            }
                            Button(
                                onClick = {
                                    val selectedTracks = filteredTracks.filter { it.id in selectedTrackIds }
                                    onAddToUpcomingBatch(selectedTracks)
                                    multiSelectMode = false
                                    selectedTrackIds = emptySet()
                                },
                                enabled = selectedTrackIds.isNotEmpty(),
                                modifier = Modifier.height(AppSpacing.xxl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                Text(stringResource(R.string.library_upcoming))
                            }
                            Button(
                                onClick = {
                                    viewModel.addTracksToFavorites(selectedTrackIds.toList())
                                    selectedTrackIds = setOf()
                                    multiSelectMode = false
                                },
                                enabled = selectedTrackIds.isNotEmpty(),
                                modifier = Modifier.height(AppSpacing.xxl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.secondary,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                Text(stringResource(R.string.library_favorites))
                            }
                        }
                    }
                    
                    // All tab: track list
                    if (selectedTabIndex == 0) {
                     LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
                     ) {
                         // Play all filtered tracks button as sticky header
                         if (filteredTracks.isNotEmpty()) {
                             stickyHeader {
                                 Row(
                                     modifier = Modifier.fillMaxWidth(),
                                     verticalAlignment = Alignment.CenterVertically
                                 ) {
                                     if (selectedTrackIds.isNotEmpty()) {
                                         IconButton(
                                             onClick = { 
                                                 selectedTrackIds = setOf()
                                                 multiSelectMode = false
                                             },
                                             modifier = Modifier.height(AppSpacing.lg)
                                         ) {
                                             Icon(
                                                 imageVector = Icons.Filled.Close,
                                                 contentDescription = stringResource(R.string.library_reset_selection),
                                                 modifier = Modifier.size(18.dp)
                                             )
                                         }
                                     }
                                     Button(
                                         onClick = { onPlayAllTracks(filteredTracks) },
                                         modifier = Modifier
                                             .weight(1f)
                                             .height(TouchTargets.standard),
                                         colors = ButtonDefaults.buttonColors(
                                             containerColor = MaterialTheme.colorScheme.primaryContainer,
                                             contentColor = MaterialTheme.colorScheme.primary
                                         )
                                     ) {
                                         Icon(
                                             imageVector = Icons.Filled.PlayArrow,
                                             contentDescription = stringResource(R.string.library_play_all),
                                             modifier = Modifier.size(18.dp)
                                         )
                                         Spacer(modifier = Modifier.width(AppSpacing.xxs))
                                         Text(stringResource(R.string.library_play_all_count, filteredTracks.size), style = MaterialTheme.typography.bodyMedium)
                                     }
                                 }
                             }
                         }
                
                // Track list. Media permission missing: tracks can neither be
                // scanned nor played, so show a clear denied state instead
                if (!hasPermission) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppSpacing.xxxl),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.library_permission_denied),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = {
                                        if (permissionPermanentlyDenied) {
                                            (context as? android.app.Activity)
                                                ?.let { PermissionUtils.openAppSettings(it) }
                                        } else {
                                            permissionLauncher.launch(requiredPermission)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (permissionPermanentlyDenied) R.string.library_permission_open_settings
                                            else R.string.dialog_grant_permission
                                        )
                                    )
                                }
                            }
                        }
                    }
                } else if (isLoading) {
                    // Loading - show progress indicator
                    item {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp
                            )
                        }
                    }
                } else if (!hasActiveFilter) {
                    // No filter active - show message to use filters or scan library
                    item {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                            ) {
                                if (!hasScannedLibrary) {
                                    Icon(
                                        imageVector = Icons.Filled.MusicNote,
                                        contentDescription = stringResource(R.string.library_no_tracks_desc),
                                        modifier = Modifier.size(AppSpacing.xxxl),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.library_no_tracks),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.library_no_tracks_unscanned),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.FilterList,
                                        contentDescription = stringResource(R.string.library_no_filters_desc),
                                        modifier = Modifier.size(AppSpacing.xxxl),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.library_use_filters),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                     Text(
                                         text = stringResource(R.string.library_use_filter_chips),
                                         style = MaterialTheme.typography.bodyMedium,
                                         color = MaterialTheme.colorScheme.onSurfaceVariant,
                                         textAlign = TextAlign.Center
                                     )
                                }
                                // Scan shortcut only shown when library was
                                // never scanned; re-scan stays in the overflow menu.
                                if (!hasScannedLibrary) {
                                    Button(
                                        onClick = {
                                            if (hasPermission) {
                                                viewModel.scanSystemLibrary()
                                            } else {
                                                showPermissionDialog = true
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Text(stringResource(R.string.library_scan_now))
                                    }
                                }
                            }
                        }
                    }
                } else if (filteredTracks.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = stringResource(R.string.library_no_tracks_desc),
                                    modifier = Modifier.size(AppSpacing.xxxl),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.library_no_tracks),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!hasScannedLibrary) {
                                    Text(
                                        text = stringResource(R.string.library_no_tracks_unscanned),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.library_try_adjusting),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                // Scan shortcut only shown when library was
                                // never scanned; re-scan stays in the overflow menu.
                                if (!hasScannedLibrary) {
                                    Button(
                                        onClick = {
                                            if (hasPermission) {
                                                viewModel.scanSystemLibrary()
                                            } else {
                                                showPermissionDialog = true
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Text(stringResource(R.string.library_scan_now))
                                    }
                                }
                            }
                        }
                    }
                 } else {
                     // Track list with new TrackCard component
                     items(filteredTracks.size) { index ->
                         val track = filteredTracks[index]
                         val speedFactor = track.bpm?.let { bpm ->
                             // Skip if BPM is 0 or negative (shouldn't happen with fix in TrackRepository, but be defensive)
                             if (bpm <= 0) {
                                 null
                             } else {
                                 val matchResult = cadenceMatcher.findOptimalMatch(
                                     detectedBpm = bpm.toFloat(),
                                     targetCadence = targetCadence.toFloat()
                                 )
                                 if (matchResult.rhythmPattern.factor > 0) {
                                     targetCadence.toFloat() / (bpm * matchResult.rhythmPattern.factor)
                                 } else {
                                     null
                                 }
                             }
                         }

                         // Use the new TrackCard component
                         TrackCard(
                             track = track,
                             onClick = { 
                                 if (multiSelectMode) {
                                     selectedTrackIds = if (selectedTrackIds.contains(track.id)) {
                                         selectedTrackIds - track.id
                                     } else {
                                         selectedTrackIds + track.id
                                     }
                                 } else {
                                     onTrackSelected(track)
                                 }
                             },
                             onPlay = { onPlayTrack(track) },
                             onEditBpm = {
                                 selectedTrackForMetadata = track
                                 editBpmInput = track.bpm?.toString() ?: ""
                                 showEditBpmDialog = true
                             },
                             onDelete = { 
                                 viewModel.deleteTrack(track.id)
                             },
onAddToPlaylist = {
                                 targetTrackIds = listOf(track.id)
                                 showAddToPlaylistDialog = true
                             },
                             onAddToUpcoming = { onAddToUpcoming(track) },
                             onToggleFavorite = { viewModel.toggleFavorite(track.id) },
                             isFavorite = track.isFavorite,
                             onToggleNotForRunning = { viewModel.toggleNotForRunning(track.id) },
                             speedFactor = speedFactor,
                            isSelected = selectedTrackIds.contains(track.id),
                            onLongClick = {
                                multiSelectMode = true
                                selectedTrackIds = selectedTrackIds + track.id
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xxxs)
                        )
                     }
                 }
            }
            }

            // Playlists tab
            if (selectedTabIndex == 1) {
                PlaylistsContent(
                    playlists = playlists,
                    playlistTracks = playlistTrackMap,
                    onPlayPlaylist = { tracks -> onPlayAllTracks(tracks) },
                    onTrackSelected = onTrackSelected,
                    onToggleFavorite = { track -> viewModel.toggleFavorite(track.id) },
                    onRemoveTrack = { playlist, track ->
                        viewModel.removeTrackFromPlaylist(playlist.id, track.id)
                    },
                    onCreatePlaylist = { showCreatePlaylistDialog = true },
                    onRenamePlaylist = { playlist -> playlistBeingRenamed = playlist },
                    onDeletePlaylist = { playlist -> playlistBeingDeleted = playlist },
                    onExportPlaylist = { playlist ->
                        playlistPendingExport = playlist
                        m3uExportLauncher.launch("${playlist.name}.m3u")
                    }
                )
            }

            // Favorites tab
            if (selectedTabIndex == 2) {
                FavoritesContent(
                    tracks = favoriteTracks,
                    onTrackSelected = onTrackSelected,
                    onPlayTrack = onPlayTrack,
                    onPlayAll = { tracks -> onPlayAllTracks(tracks) },
                    onToggleFavorite = { track -> viewModel.toggleFavorite(track.id) },
                    onToggleNotForRunning = { track -> viewModel.toggleNotForRunning(track.id) },
                    onAddToPlaylist = { track ->
                        targetTrackIds = listOf(track.id)
                        showAddToPlaylistDialog = true
                    },
                    onAddToUpcoming = onAddToUpcoming
                )
            }
        }
    }
    
    // Show results snackbar when library analysis completes
    LaunchedEffect(analysisResults) {
        val results = analysisResults
        if (results > 0) {
            snackbarHostState.showSnackbar(
                context.getString(R.string.library_bpm_analysis_complete, results)
            )
            viewModel.clearAnalysisResults()
        }
    }
    
    // Clear library confirmation dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.dialog_clear_library_title), style = MaterialTheme.typography.titleLarge) },
            text = { 
                Text(
                    stringResource(R.string.dialog_clear_library_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = { 
                        viewModel.deleteAllTracks()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.dialog_delete_all))
                }
            },
            dismissButton = {
                Button(
                    onClick = { showClearDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Scan library offer dialog (first launch)
    if (showScanLibraryOfferDialog) {
        AlertDialog(
            onDismissRequest = { showScanLibraryOfferDialog = false },
            title = { Text(stringResource(R.string.library_scan_offer_title), style = MaterialTheme.typography.titleLarge) },
            text = { 
                Text(
                    stringResource(R.string.library_scan_offer_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = { 
                        if (hasPermission) {
                            viewModel.scanSystemLibrary()
                        } else {
                            showPermissionDialog = true
                        }
                        showScanLibraryOfferDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(stringResource(R.string.library_scan_offer_button))
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        // "Not Now": dismiss permanently so the offer does not
                        // reappear on the next visit to this screen.
                        viewModel.dismissScanOffer()
                        showScanLibraryOfferDialog = false
                    }
                ) {
                    Text(stringResource(R.string.library_scan_offer_cancel))
                }
            }
        )
    }
    
    // Permission dialog
    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text(stringResource(R.string.dialog_permission_title), style = MaterialTheme.typography.titleLarge) },
            text = { 
                Text(
                    stringResource(R.string.dialog_permission_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = { 
                        showPermissionDialog = false
                        permissionLauncher.launch(requiredPermission)
                    }
                ) {
                    Text(stringResource(R.string.dialog_grant_permission))
                }
            },
            dismissButton = {
                Button(
                    onClick = { showPermissionDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Error message
    errorMessage?.let { error ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text(stringResource(R.string.dialog_error_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(error, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(
                    onClick = { viewModel.clearError() }
                ) {
                    Text(stringResource(R.string.dialog_ok))
                }
            }
        )
    }
    
    // Sync metadata confirmation dialog
    if (showSyncMetadataDialog) {
        AlertDialog(
            onDismissRequest = { showSyncMetadataDialog = false },
            title = { Text(stringResource(R.string.dialog_sync_bpm_title), style = MaterialTheme.typography.titleLarge) },
            text = { 
                Column {
                    Text(
                        stringResource(R.string.dialog_sync_bpm_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Text(
                        stringResource(R.string.dialog_sync_bpm_body2),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { 
                        showSyncMetadataDialog = false
                        pendingFileWriteAction = { viewModel.syncAllBpmToFileMetadata() }
                        viewModel.prepareSyncAllWriteAccess { access ->
                            proceedWithFileWrite(access)
                        }
                    }
                ) {
                    Text(stringResource(R.string.dialog_sync_all))
                }
            },
            dismissButton = {
                Button(
                    onClick = { showSyncMetadataDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Metadata save progress dialog
    if (isSavingMetadata) {
        AlertDialog(
            onDismissRequest = { 
                // Don't allow dismiss during sync
            },
            title = { Text(stringResource(R.string.dialog_syncing_bpm_title), style = MaterialTheme.typography.titleLarge) },
            text = { 
                Column {
                    if (metadataSaveProgress.second > 0) {
                        val progress = metadataSaveProgress.first.toFloat() / metadataSaveProgress.second.toFloat()
                        Text(
                            stringResource(R.string.dialog_syncing_progress, metadataSaveProgress.first, metadataSaveProgress.second),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        LinearProgressIndicator(
                            progress = progress,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.clearMetadataSaveState() },
                    enabled = !isSavingMetadata
                ) {
                    Text(stringResource(R.string.dialog_close))
                }
            }
        )
    }
    
    // Metadata save results
    if (metadataSaveResults > 0 && !isSavingMetadata) {
        LaunchedEffect(metadataSaveResults) {
            // Show a snackbar with the results
            snackbarHostState.showSnackbar(
                context.getString(R.string.library_sync_complete, metadataSaveResults)
            )
            viewModel.clearMetadataSaveState()
        }
    }
    
    // Metadata error
    metadataError?.let { error ->
        LaunchedEffect(error) {
            snackbarHostState.showSnackbar(error)
            viewModel.clearMetadataSaveState()
        }
    }
    
    // Metadata save confirmation dialog
    if (showMetadataSaveConfirmDialog && selectedTrackForMetadata != null) {
        AlertDialog(
            onDismissRequest = { showMetadataSaveConfirmDialog = false },
            title = { 
                Text(
                    stringResource(R.string.dialog_save_bpm_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = { 
                Column {
                    Text(
                        stringResource(R.string.dialog_save_bpm_body, selectedTrackForMetadata?.bpm?.toString() ?: ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Text(
                        selectedTrackForMetadata?.metadataTitle ?: selectedTrackForMetadata?.fileName ?: stringResource(R.string.trackcard_unknown),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                    selectedTrackForMetadata?.metadataArtist?.let { artist ->
                        Spacer(modifier = Modifier.height(AppSpacing.xxs))
                        Text(
                            artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { 
                        showMetadataSaveConfirmDialog = false
                        selectedTrackForMetadata?.let { track ->
                            track.bpm?.let { bpm ->
                                pendingFileWriteAction = { viewModel.saveBpmToFileMetadata(track.id, bpm) }
                                viewModel.prepareFileWriteAccess(listOf(track.id)) { access ->
                                    proceedWithFileWrite(access)
                                }
                            }
                        }
                        selectedTrackForMetadata = null
                    },
                    enabled = selectedTrackForMetadata?.bpm != null
                ) {
                    Text(stringResource(R.string.dialog_save))
                }
            },
            dismissButton = {
                Button(
                    onClick = { 
                        showMetadataSaveConfirmDialog = false
                        selectedTrackForMetadata = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Edit BPM dialog
    if (showEditBpmDialog && selectedTrackForMetadata != null) {
        AlertDialog(
            onDismissRequest = {
                showEditBpmDialog = false
                selectedTrackForMetadata = null
                editBpmInput = ""
            },
            title = {
                Text(
                    stringResource(R.string.dialog_edit_bpm_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    Text(
                        selectedTrackForMetadata?.metadataTitle
                            ?: selectedTrackForMetadata?.fileName
                            ?: stringResource(R.string.trackcard_unknown),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                    selectedTrackForMetadata?.metadataArtist?.let { artist ->
                        Text(
                            artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    OutlinedTextField(
                        value = editBpmInput,
                        onValueChange = { editBpmInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.dialog_bpm_label)) },
                        placeholder = { Text(stringResource(R.string.dialog_bpm_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bpm = editBpmInput.trim().toFloatOrNull()
                        selectedTrackForMetadata?.let { track ->
                            viewModel.updateTrackBpm(track.id, bpm)
                        }
                        showEditBpmDialog = false
                        selectedTrackForMetadata = null
                        editBpmInput = ""
                    },
                    enabled = editBpmInput.trim().toFloatOrNull() != null || editBpmInput.isBlank()
                ) {
                    Text(stringResource(R.string.dialog_save))
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        showEditBpmDialog = false
                        selectedTrackForMetadata = null
                        editBpmInput = ""
                    }
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }

    // Create / Rename playlist dialog
    if (showCreatePlaylistDialog || playlistBeingRenamed != null) {
        val isRenaming = playlistBeingRenamed != null
        AlertDialog(
            onDismissRequest = {
                showCreatePlaylistDialog = false
                playlistBeingRenamed = null
                playlistNameInput = ""
            },
            title = {
                Text(
                    if (isRenaming) stringResource(R.string.dialog_rename_playlist) else stringResource(R.string.dialog_new_playlist),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                OutlinedTextField(
                    value = playlistNameInput,
                    onValueChange = { playlistNameInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(playlistBeingRenamed?.name ?: stringResource(R.string.dialog_playlist_name_hint), style = MaterialTheme.typography.bodyMedium)
                    },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = playlistNameInput.trim()
                        if (name.isNotEmpty()) {
                            if (isRenaming) {
                                viewModel.renamePlaylist(playlistBeingRenamed!!.id, name)
                            } else {
                                viewModel.createPlaylist(name)
                            }
                        }
                        showCreatePlaylistDialog = false
                        playlistBeingRenamed = null
                        playlistNameInput = ""
                    },
                    enabled = playlistNameInput.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        showCreatePlaylistDialog = false
                        playlistBeingRenamed = null
                        playlistNameInput = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Delete playlist confirmation dialog
    if (playlistBeingDeleted != null) {
        AlertDialog(
            onDismissRequest = { playlistBeingDeleted = null },
            title = { Text(stringResource(R.string.dialog_delete_playlist_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    stringResource(R.string.dialog_delete_playlist_body, playlistBeingDeleted?.name ?: ""),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlaylist(playlistBeingDeleted!!.id)
                        playlistBeingDeleted = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.dialog_delete))
                }
            },
            dismissButton = {
                Button(onClick = { playlistBeingDeleted = null }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Add to playlist dialog (supports a single track or a batch of selected tracks)
    if (showAddToPlaylistDialog) {
        var newPlaylistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showAddToPlaylistDialog = false
                targetTrackIds = emptyList()
            },
            title = {
                Text(
                    stringResource(R.string.dialog_add_to_playlist_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(stringResource(R.string.dialog_add_to_playlist_name_hint), style = MaterialTheme.typography.bodyMedium)
                        },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            val name = newPlaylistName.trim()
                            if (name.isNotEmpty()) {
                                viewModel.createPlaylistWithTracks(name, targetTrackIds)
                            }
                            selectedTrackIds = setOf()
                            multiSelectMode = false
                            showAddToPlaylistDialog = false
                            targetTrackIds = emptyList()
                        },
                        enabled = newPlaylistName.isNotBlank() && targetTrackIds.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xxs))
                        Text(stringResource(R.string.dialog_create_and_add))
                    }
                    if (playlists.isEmpty()) {
                        Text(
                            stringResource(R.string.dialog_no_playlists),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = AppSpacing.xs)
                        )
                    } else {
                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        Text(
                            stringResource(R.string.dialog_add_to_existing),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xxs))
                        playlists.forEach { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable {
                                        viewModel.addSelectedTracksToPlaylist(playlist.id, targetTrackIds)
                                        selectedTrackIds = setOf()
                                        multiSelectMode = false
                                        showAddToPlaylistDialog = false
                                        targetTrackIds = emptyList()
                                    }
                                    .padding(AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlaylistAdd,
                                    contentDescription = stringResource(R.string.dialog_add_to_playlist_item_desc, playlist.name),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(
                                    playlist.name,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddToPlaylistDialog = false
                        targetTrackIds = emptyList()
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }
}
}
}

@Composable
fun PlaylistsContent(
    playlists: List<Playlist>,
    playlistTracks: Map<String, List<Track>>,
    onPlayPlaylist: (List<Track>) -> Unit,
    onTrackSelected: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onRemoveTrack: (Playlist, Track) -> Unit,
    onCreatePlaylist: () -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onExportPlaylist: (Playlist) -> Unit
) {
    var expandedPlaylistId by remember { mutableStateOf<String?>(null) }
    
    if (playlists.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = stringResource(R.string.playlists_no_playlists_desc),
                modifier = Modifier.size(AppSpacing.xxxl),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.playlists_empty),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.playlists_create_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Button(
                onClick = onCreatePlaylist,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                    .height(AppSpacing.lg),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.playlists_create_desc),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                Text(stringResource(R.string.playlists_create_button), style = MaterialTheme.typography.bodyMedium)
            }
            
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistItem(
                        playlist = playlist,
                        tracks = playlistTracks[playlist.id].orEmpty(),
                        expanded = expandedPlaylistId == playlist.id,
                        onToggleExpanded = {
                            expandedPlaylistId = if (expandedPlaylistId == playlist.id) null else playlist.id
                        },
                        onPlay = { onPlayPlaylist(playlistTracks[playlist.id].orEmpty()) },
                        onRename = { onRenamePlaylist(playlist) },
                        onDelete = { onDeletePlaylist(playlist) },
                        onExport = { onExportPlaylist(playlist) },
                        onRemoveTrack = { track -> onRemoveTrack(playlist, track) },
                        onTrackSelected = onTrackSelected,
                        onToggleFavorite = onToggleFavorite
                    )
                }
            }
        }
    }
}

@Composable
fun PlaylistItem(
    playlist: Playlist,
    tracks: List<Track>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    onRemoveTrack: (Track) -> Unit,
    onTrackSelected: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xxxs),
        shape = MaterialTheme.shapes.small,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() }
                    .padding(AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.PlaylistAdd,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.playlists_track_count, tracks.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onPlay, modifier = Modifier.touchTarget()) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.playlists_play_desc),
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onExport, modifier = Modifier.touchTarget()) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = stringResource(R.string.playlist_export_m3u),
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onRename, modifier = Modifier.touchTarget()) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.playlists_rename_desc),
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.touchTarget()) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.playlists_delete_desc),
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            
            AnimatedVisibility(visible = expanded) {
                if (tracks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlists_no_tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(AppSpacing.sm)
                    )
                } else {
                    Column {
                        tracks.forEach { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTrackSelected(track) }
                                .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xxs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (track.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = stringResource(R.string.playlists_toggle_favorite),
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onToggleFavorite(track) },
                                tint = if (track.isFavorite) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                }
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.metadataTitle ?: track.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                track.metadataArtist?.let { artist ->
                                    Text(
                                        text = artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { onRemoveTrack(track) }, modifier = Modifier.touchTarget()) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.playlists_remove_from),
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FavoritesContent(
    tracks: List<Track>,
    onTrackSelected: (Track) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onToggleNotForRunning: (Track) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit,
    onAddToUpcoming: (Track) -> Unit = {}
) {
    if (tracks.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.StarBorder,
                contentDescription = stringResource(R.string.favorites_empty_desc),
                modifier = Modifier.size(AppSpacing.xxxl),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.favorites_empty),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.favorites_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Button(
                onClick = { onPlayAll(tracks) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                    .height(TouchTargets.standard),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.favorites_play_all_desc),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xxs))
                Text(stringResource(R.string.favorites_play_all_count, tracks.size), style = MaterialTheme.typography.bodyMedium)
            }
            
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
            ) {
                items(tracks.size) { index ->
                    val track = tracks[index]
                    TrackCard(
                        track = track,
                        onClick = { onTrackSelected(track) },
                        onPlay = { onPlayTrack(track) },
                        onEditBpm = {},
                        onDelete = {},
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onAddToUpcoming = { onAddToUpcoming(track) },
                        isFavorite = true,
                        onToggleFavorite = { onToggleFavorite(track) },
                        onToggleNotForRunning = { onToggleNotForRunning(track) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xxxs)
                    )
                }
            }
        }
    }
}

@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onSelected: (Boolean) -> Unit,
    color: Color,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (selected) {
        color.copy(alpha = 0.2f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    }
    
    val contentColor = if (selected) {
        color
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    }
    
    val interactionSource = remember { MutableInteractionSource() }

    val selectedStateText = stringResource(if (selected) R.string.filter_chip_selected else R.string.filter_chip_not_selected)
    val chipContentDesc = stringResource(R.string.filter_chip_desc, label, selectedStateText)
    
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(),
                onClick = { onSelected(!selected) }
            )
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xxs)
            .heightIn(min = AppSpacing.xxs)
            .semantics {
                contentDescription = chipContentDesc
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = contentColor
        )
    }
}

@Preview(showBackground = true)
@Composable
fun LibraryScreenPreview() {
    BpmAppTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Text(stringResource(R.string.library_preview_error))
        }
    }
}
