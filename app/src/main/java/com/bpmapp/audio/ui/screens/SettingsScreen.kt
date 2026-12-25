package com.bpmapp.audio.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import com.bpmapp.audio.BuildConfig
import com.bpmapp.audio.R
import com.bpmapp.audio.audio.garmin.GarminConnectionState
import com.bpmapp.audio.ui.theme.AppSpacing
import com.bpmapp.audio.util.PermissionUtils
import com.bpmapp.audio.viewmodel.LibraryViewModel
import com.bpmapp.audio.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

/**
 * Settings Screen
 * Application settings and preferences
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit = {},
    libraryViewModel: LibraryViewModel? = null
) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val libVm = libraryViewModel ?: hiltViewModel<LibraryViewModel>()
    val context = LocalContext.current
    
    // Collect all settings from ViewModel
    val autoApplyCadenceMatch by viewModel.autoApplyCadenceMatch.collectAsState()
    val modeBeepSignal by viewModel.modeBeepSignal.collectAsState()
    val autoScanOnStartup by viewModel.autoScanOnStartup.collectAsState()
    val excludeNotForRunningTracks by viewModel.excludeNotForRunningTracks.collectAsState()
    val dynamicColors by viewModel.dynamicColors.collectAsState()
    val garminConnectionState by viewModel.garminConnectionState.collectAsState()
    val simulatorAdbMode by viewModel.simulatorAdbMode.collectAsState()
    val garminStatusText = when (garminConnectionState) {
        GarminConnectionState.CONNECTED -> stringResource(R.string.settings_garmin_watch_connected)
        GarminConnectionState.CONNECTING -> stringResource(R.string.settings_garmin_watch_connecting)
        GarminConnectionState.DISCONNECTED -> stringResource(R.string.settings_garmin_watch_disconnected)
    }
    
    val uriHandler = LocalUriHandler.current
    val versionInfo = remember { viewModel.getVersionInfo(context) }
    val appLicense = remember { viewModel.getAppLicense() }
    val libraries = remember { viewModel.getLibraries() }
    val repoUrl = stringResource(R.string.about_repo_url)
    
    // Help / intro and privacy dialog state
    var showIntroDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    
    val snackbarHostState = remember { SnackbarHostState() }
    val importCount by libVm.importCount.collectAsState(0)
    val csvImportError by libVm.errorMessage.collectAsState(null)

    LaunchedEffect(importCount) {
        if (importCount > 0) {
            snackbarHostState.showSnackbar(context.getString(R.string.settings_imported_tracks, importCount))
            libVm.clearImportCount()
        }
    }
    LaunchedEffect(csvImportError) {
        csvImportError?.let { snackbarHostState.showSnackbar(it) }
    }
    
    var csvImportPendingPermission by remember { mutableStateOf(false) }
    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            if (PermissionUtils.hasReadMediaAudioPermission(context)) {
                // Take persistable permission so the URI remains readable.
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                libVm.importFromCsv(it)
            } else {
                libVm.setError(context.getString(R.string.error_permission_denied_csv_import))
            }
        }
    }
    val csvImportPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldOpenPicker = csvImportPendingPermission
        csvImportPendingPermission = false
        if (shouldOpenPicker) {
            if (granted && PermissionUtils.hasReadMediaAudioPermission(context)) {
                csvImportLauncher.launch(arrayOf("*/*"))
            } else {
                libVm.setError(context.getString(R.string.error_permission_denied_csv_import))
            }
        }
    }

    fun requestCsvImport() {
        if (PermissionUtils.hasReadMediaAudioPermission(context)) {
            csvImportLauncher.launch(arrayOf("*/*"))
        } else {
            csvImportPendingPermission = true
            csvImportPermissionLauncher.launch(PermissionUtils.requiredReadMediaAudioPermission())
        }
    }
    
    val scope = rememberCoroutineScope()
    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = libVm.exportLibraryToCsv(uri)
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (result.isSuccess) R.string.settings_exported_tracks else R.string.settings_export_failed,
                        result.getOrNull() ?: 0
                    )
                )
            }
        }
    }
    
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
        // Top App Bar
        TopAppBar(
            title = { 
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            modifier = Modifier.fillMaxWidth()
        )
        
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
        ) {
            // PLAYBACK Section
            SettingsSection(title = "🎵 ${stringResource(R.string.settings_section_playback)}") {
                // Auto-Apply Cadence Match
                SettingItem(
                    title = stringResource(R.string.settings_auto_apply_title),
                    description = stringResource(R.string.settings_auto_apply_desc)
                ) {
                    Switch(
                        checked = autoApplyCadenceMatch,
                        onCheckedChange = { viewModel.setAutoApplyCadenceMatch(it) },
                        modifier = Modifier.padding(end = AppSpacing.sm)
                    )
                }
                // Rhythm mode beep signal
                SettingItem(
                    title = stringResource(R.string.setting_mode_beep_title),
                    description = stringResource(R.string.setting_mode_beep_description)
                ) {
                    Switch(
                        checked = modeBeepSignal,
                        onCheckedChange = { viewModel.setModeBeepSignal(it) },
                        modifier = Modifier.padding(end = AppSpacing.sm)
                    )
                }
            }
            
            
            
            // LIBRARY Section
            SettingsSection(title = "📚 ${stringResource(R.string.settings_section_library)}") {
                // Auto-Scan on Startup
                SettingItem(
                    title = stringResource(R.string.settings_auto_scan_title),
                    description = stringResource(R.string.settings_auto_scan_desc)
                ) {
                    Switch(
                        checked = autoScanOnStartup,
                        onCheckedChange = { viewModel.setAutoScanOnStartup(it) },
                        modifier = Modifier.padding(end = AppSpacing.sm)
                    )
                }
                // Exclude tracks marked "not for running" from playback
                SettingItem(
                    title = stringResource(R.string.settings_exclude_not_for_running_title),
                    description = stringResource(R.string.settings_exclude_not_for_running_desc)
                ) {
                    Switch(
                        checked = excludeNotForRunningTracks,
                        onCheckedChange = { viewModel.setExcludeNotForRunningTracks(it) },
                        modifier = Modifier.padding(end = AppSpacing.sm)
                    )
                }
            }
            
            
            
            // GARMIN Section (garmin flavor only — the fdroid flavor has no companion SDK)
            if (viewModel.isGarminFlavor) {
                SettingsSection(title = "⌚ ${stringResource(R.string.settings_section_garmin)}") {
                    SettingItem(
                        title = stringResource(R.string.settings_garmin_watch_title),
                        description = garminStatusText
                    ) {
                        // Display only - no interactive element
                    }
                    // Developer toggle (debug builds only): Connect IQ simulator over ADB.
                    if (BuildConfig.DEBUG) {
                        SettingItem(
                            title = stringResource(R.string.settings_garmin_simulator_adb_title),
                            description = stringResource(R.string.settings_garmin_simulator_adb_desc)
                        ) {
                            Switch(
                                checked = simulatorAdbMode,
                                onCheckedChange = { viewModel.setSimulatorAdbMode(it) },
                                modifier = Modifier.padding(end = AppSpacing.sm)
                            )
                        }
                    }
                }
            }



            // APPEARANCE Section
            SettingsSection(title = "🎨 ${stringResource(R.string.settings_section_appearance)}") {
                // Dynamic Colors
                SettingItem(
                    title = stringResource(R.string.settings_dynamic_colors_title),
                    description = stringResource(R.string.settings_dynamic_colors_desc)
                ) {
                    Switch(
                        checked = dynamicColors,
                        onCheckedChange = { viewModel.setDynamicColors(it) },
                        modifier = Modifier.padding(end = AppSpacing.sm)
                    )
                }
            }
            
            
            
            // ADVANCED Section
            SettingsSection(title = "⚙️ ${stringResource(R.string.settings_section_advanced)}") {
                SettingItem(
                    title = stringResource(R.string.settings_import_csv_title),
                    description = stringResource(R.string.settings_import_csv_desc)
                ) {
                    TextButton(onClick = { requestCsvImport() }) {
                        Text(
                            text = stringResource(R.string.settings_import_button),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.xxs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
                ) {
                    Text(
                        text = stringResource(R.string.settings_csv_format_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.settings_csv_format_spec),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.settings_csv_example),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.settings_csv_quoted),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SettingItem(
                    title = stringResource(R.string.settings_export_csv_title),
                    description = stringResource(R.string.settings_export_csv_desc)
                ) {
                    TextButton(onClick = { csvExportLauncher.launch("runbeat-library.csv") }) {
                        Text(
                            text = stringResource(R.string.settings_export_button),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            
            
            
            // HELP Section
            SettingsSection(title = "❓ ${stringResource(R.string.help_section_title)}") {
                // Introduction
                SettingItem(
                    title = stringResource(R.string.help_intro_title),
                    description = stringResource(R.string.help_intro_description)
                ) {
                    TextButton(
                        onClick = { showIntroDialog = true }
                    ) {
                        Text(
                            text = stringResource(R.string.help_intro_view),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            
            
            
            // ABOUT Section
            SettingsSection(title = "ℹ️ ${stringResource(R.string.settings_section_about)}") {
                // Privacy policy
                SettingItem(
                    title = stringResource(R.string.about_privacy_title),
                    description = stringResource(R.string.about_privacy_description)
                ) {
                    TextButton(
                        onClick = { showPrivacyDialog = true }
                    ) {
                        Text(
                            text = stringResource(R.string.settings_view),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Project repository
                SettingItem(
                    title = stringResource(R.string.about_repo_title),
                    description = stringResource(R.string.about_repo_description)
                ) {
                    TextButton(
                        onClick = { uriHandler.openUri(repoUrl) }
                    ) {
                        Text(
                            text = stringResource(R.string.help_intro_view),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Version
                SettingItem(
                    title = stringResource(R.string.settings_version),
                    description = versionInfo
                ) {
                    // Display only - no interactive element
                }
                
                // App license
                SettingItem(
                    title = stringResource(R.string.settings_license),
                    description = appLicense
                ) {
                    // Display only - no interactive element
                }

            }
            // LIBRARIES Section
            SettingsSection(title = "📚 ${stringResource(R.string.settings_libraries)}") {
                Text(
                    text = stringResource(R.string.settings_libraries_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                    libraries.forEach { library ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = AppSpacing.xxxs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
                            ) {
                                Text(
                                    text = library.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = library.license,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { uriHandler.openUri(library.url) }
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_view),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
            }
        }
    }
    }

    // HELP / INTRO DIALOG
    if (showIntroDialog) {
        AlertDialog(
            onDismissRequest = { showIntroDialog = false },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    RunBeatIntroContent()
                }
            },
            confirmButton = {
                TextButton(onClick = { showIntroDialog = false }) {
                    Text(stringResource(R.string.intro_got_it))
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.about_privacy_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Text(
                        text = stringResource(R.string.privacy_policy_intro),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.privacy_policy_garmin),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.privacy_policy_permissions),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.privacy_policy_contact),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.dialog_ok))
                }
            }
        )
    }
}
/**
 * Settings Section Component
 */
@Composable
fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        content()
    }
}

/**
 * Individual Setting Item Component
 */
@Composable
fun SettingItem(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    contentBelow: Boolean = false,
    content: @Composable () -> Unit
) {
    if (contentBelow) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.xxxs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.xxxs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxxs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() {
    MaterialTheme {
        SettingsScreen()
    }
}
