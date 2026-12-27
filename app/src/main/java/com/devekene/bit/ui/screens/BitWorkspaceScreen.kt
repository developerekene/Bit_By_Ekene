package com.devekene.bit.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.devekene.bit.R
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.media.BitPlaybackManager
import com.devekene.bit.ui.BitViewModel
import com.devekene.bit.ui.components.AudioMergerSheet
import com.devekene.bit.ui.components.BitSettingsSheet
import com.devekene.bit.ui.components.GifStudioDialog
import com.devekene.bit.ui.components.MediaInspectorSheet
import com.devekene.bit.ui.components.MediaPlayerSheet
import com.devekene.bit.ui.components.MiniPlayerBar
import com.devekene.bit.ui.components.OnboardingOverlay
import com.devekene.bit.ui.components.VoiceRecorderSheet
import com.devekene.bit.util.BiometricVaultHelper
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
sealed interface BitRoute {
    @Serializable
    data object Splash : BitRoute

    @Serializable
    data object Home : BitRoute
}

@Composable
fun BitAppRoot(
    viewModel: BitViewModel,
    widthSizeClass: WindowWidthSizeClass,
    initialTab: Int = 0,
    autoPasteOnLaunch: Boolean = false,
    skipSplash: Boolean = false
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val startRoute: BitRoute = if (skipSplash) BitRoute.Home else BitRoute.Splash

    NavHost(
        navController = navController,
        startDestination = startRoute
    ) {
        composable<BitRoute.Splash> {
            SplashScreen(
                onSplashComplete = {
                    navController.navigate(BitRoute.Home) {
                        popUpTo<BitRoute.Splash> { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<BitRoute.Home> {
            val shouldShowGuide = uiState.forceShowOnboarding ||
                (!uiState.preferences.onboardingCompleted && !skipSplash)

            Box(modifier = Modifier.fillMaxSize()) {
                BitHomeWorkspace(
                    viewModel = viewModel,
                    widthSizeClass = widthSizeClass,
                    initialTab = initialTab,
                    autoPasteOnLaunch = autoPasteOnLaunch
                )
                if (shouldShowGuide) {
                    OnboardingOverlay(
                        onFinish = viewModel::completeOnboarding
                    )
                }
            }
        }
    }
}

@Composable
fun BitHomeWorkspace(
    viewModel: BitViewModel,
    widthSizeClass: WindowWidthSizeClass,
    initialTab: Int = 0,
    autoPasteOnLaunch: Boolean = false
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Vault PIN fallback dialog state
    var showVaultPinDialog by remember { mutableStateOf(false) }
    var vaultPinEntry by remember { mutableStateOf("") }
    var vaultPinError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialTab) {
        selectedTab = initialTab
    }

    LaunchedEffect(autoPasteOnLaunch) {
        if (autoPasteOnLaunch) {
            viewModel.pasteFromClipboard()
        }
    }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val localFilesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onLocalFilesPicked(uris)
        }
    }

    // Zero-permission Android Photo Picker for MP3 album cover art (Google Play Policy compliant)
    val coverArtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onMp3TagChanged { it.copy(coverArtUri = uri.toString()) }
        }
    }

    // SAF Portable Local Backup Export & Import launchers (zero storage permissions)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportLocalBackup(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalBackup(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startConversion()
    }

    val triggerConversion: () -> Unit = {
        if (uiState.preferences.hapticFeedbackEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startConversion()
        }
    }

    val requestUnlockVault: () -> Unit = {
        BiometricVaultHelper.authenticate(
            context = context,
            onSuccess = { viewModel.unlockVault() },
            onFallbackRequired = {
                if (uiState.preferences.vaultPin.isNotBlank()) {
                    vaultPinEntry = ""
                    vaultPinError = null
                    showVaultPinDialog = true
                } else {
                    viewModel.unlockVault()
                    viewModel.postBanner("Private Vault unlocked (set a Vault PIN in Settings for extra lock)")
                }
            },
            onError = { err -> viewModel.postBanner(err) }
        )
    }

    if (showVaultPinDialog) {
        AlertDialog(
            onDismissRequest = { showVaultPinDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Enter Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = vaultPinEntry,
                        onValueChange = {
                            vaultPinEntry = it.filter { ch -> ch.isDigit() }.take(6)
                            vaultPinError = null
                        },
                        label = { Text("PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = vaultPinError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    vaultPinError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (vaultPinEntry == uiState.preferences.vaultPin) {
                            showVaultPinDialog = false
                            viewModel.unlockVault()
                        } else {
                            vaultPinError = "Incorrect PIN"
                        }
                    }
                ) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showVaultPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Settings Sheet
    if (uiState.showSettings) {
        BitSettingsSheet(
            preferences = uiState.preferences,
            onDismiss = viewModel::closeSettings,
            onThemeSelected = viewModel::onThemeSelected,
            onAccentPaletteSelected = viewModel::onAccentPaletteSelected,
            onWifiOnlyToggled = viewModel::onWifiOnlyToggled,
            onAutoRetryToggled = viewModel::onAutoRetryToggled,
            onChargingOnlyToggled = viewModel::onChargingOnlyToggled,
            onScheduledQuietWindowToggled = viewModel::onScheduledQuietWindowToggled,
            onQuietStartHourSelected = viewModel::onQuietStartHourSelected,
            onSmartClipboardToggled = viewModel::onSmartClipboardToggled,
            onFilenameTemplateChanged = viewModel::onFilenameTemplateChanged,
            onBatteryFriendlyToggled = viewModel::onBatteryFriendlyToggled,
            onHapticsToggled = viewModel::onHapticsToggled,
            onSetVaultPin = viewModel::onSetVaultPin,
            onExportLocalBackup = {
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                exportBackupLauncher.launch("bit_backup_$stamp.json")
            },
            onImportLocalBackup = {
                importBackupLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onReplayOnboarding = viewModel::replayOnboarding
        )
    }

    // Built-in Background Media3 Player sheet (collapses to MiniPlayerBar while playing)
    if (uiState.showPlayerSheet && uiState.playbackState.hasActiveSession) {
        MediaPlayerSheet(
            playbackState = uiState.playbackState,
            onDismiss = viewModel::collapseBuiltInPlayer,
            onOpenExternal = { task -> openSavedMediaExternal(context, task) },
            onShare = { task -> shareSavedMedia(context, task) },
            onInspectDetails = { task ->
                viewModel.collapseBuiltInPlayer()
                viewModel.openInspector(task)
            },
            onSaveRingtone = { task ->
                viewModel.saveAsRingtone(task) {
                    openSoundSettingsHint(context)
                }
            },
            onCaptureSnapshot = { task, posMs ->
                viewModel.captureFrameSnapshot(task, posMs)
            },
            onOpenGifStudio = { task, posMs ->
                viewModel.collapseBuiltInPlayer()
                viewModel.openGifStudio(task, posMs)
            }
        )
    }

    // Detailed Media Inspector sheet
    uiState.inspectingTask?.let { inspectingTask ->
        MediaInspectorSheet(
            task = inspectingTask,
            onDismiss = viewModel::closeInspector,
            onReconvert = {
                viewModel.prepareReconvert(inspectingTask)
                selectedTab = 0
            },
            onExtractMp3 = { viewModel.extractMp3FromSaved(inspectingTask) },
            onSaveRingtone = {
                viewModel.saveAsRingtone(inspectingTask) {
                    openSoundSettingsHint(context)
                }
            },
            onTogglePrivateVault = { viewModel.togglePrivateVault(inspectingTask) },
            onAddToQueueNext = { viewModel.addToPlaybackQueueNext(inspectingTask) },
            onAddToPlaylist = { viewModel.openPlaylistPickerForTasks(listOf(inspectingTask.id)) },
            onCaptureSnapshot = {
                val midPos = (inspectingTask.durationMs / 4L).coerceAtLeast(1000L)
                viewModel.captureFrameSnapshot(inspectingTask, midPos)
            },
            onOpenGifStudio = { viewModel.openGifStudio(inspectingTask, 0L) }
        )
    }

    // Built-in Voice Recorder to MP3 Studio sheet
    if (uiState.showVoiceRecorder) {
        VoiceRecorderSheet(
            onDismiss = viewModel::closeVoiceRecorder,
            onLoadInStudio = { wavUri ->
                viewModel.loadRecordedAudioInStudio(wavUri)
                selectedTab = 0
            },
            onConvertImmediately = { wavUri ->
                viewModel.convertRecordedAudioNow(wavUri)
                selectedTab = 0
            }
        )
    }

    // Offline Audio Merger & Clip Stitcher sheet
    if (uiState.showAudioMerger) {
        AudioMergerSheet(
            availableAudioTasks = uiState.allCompletedAudioTasks,
            initialSelectedIds = uiState.mergerInitialIds,
            onDismiss = viewModel::closeAudioMerger,
            onMergeSubmit = { ordered, title, quality, transition, onProgress ->
                viewModel.mergeAudioTasks(ordered, title, quality, transition, onProgress)
            }
        )
    }

    // Video-to-GIF Studio dialog
    uiState.gifStudioTarget?.let { (gifTask, initialStartMs) ->
        GifStudioDialog(
            task = gifTask,
            initialStartMs = initialStartMs,
            onDismiss = viewModel::closeGifStudio,
            onExportGif = { startMs, durationMs, fps, widthPx, onProgress ->
                viewModel.exportAnimatedGif(gifTask, startMs, durationMs, fps, widthPx, onProgress)
            },
            onShareGif = { saved ->
                shareImageFile(context, saved.uriString, "image/gif")
            }
        )
    }

    // Add-to-Playlist Picker dialog
    uiState.playlistPickerTaskIds?.let { targetTaskIds ->
        var quickPlaylistName by remember(targetTaskIds) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = viewModel::closePlaylistPicker,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Add to Offline Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (uiState.playlists.isNotEmpty()) {
                        uiState.playlists.forEach { summary ->
                            Surface(
                                onClick = { viewModel.addTasksToPlaylist(summary.playlist.id, targetTaskIds) },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = summary.playlist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${summary.trackCount} track(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = quickPlaylistName,
                        onValueChange = { quickPlaylistName = it },
                        label = { Text("Or create new playlist") },
                        placeholder = { Text("e.g. Favorites") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = quickPlaylistName.isNotBlank(),
                    onClick = { viewModel.createPlaylist(quickPlaylistName, targetTaskIds) }
                ) { Text("Create & Add") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::closePlaylistPicker) { Text("Cancel") }
            }
        )
    }

    val isSplitScreen = widthSizeClass != WindowWidthSizeClass.Compact

    if (!isSplitScreen && uiState.isSelectionMode) {
        BackHandler { viewModel.clearSelection() }
    } else if (!isSplitScreen && selectedTab == 1) {
        BackHandler { selectedTab = 0 }
    }

    val handleBulkShare: () -> Unit = {
        val selected = uiState.historyTasks.filter { it.id in uiState.selectedTaskIds }
        shareMultipleMedia(context, selected)
    }

    val handleBulkZip: () -> Unit = {
        viewModel.exportSelectedToZip { zipLoc ->
            shareZipArchive(context, zipLoc.uriString)
        }
    }

    if (isSplitScreen) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (uiState.playbackState.hasActiveSession && !uiState.showPlayerSheet) {
                    MiniPlayerBar(
                        playbackState = uiState.playbackState,
                        onExpand = viewModel::expandMiniPlayer,
                        onTogglePlayPause = { BitPlaybackManager.togglePlayPause() },
                        onSkipNext = { BitPlaybackManager.skipNext() },
                        onClose = viewModel::stopAndClosePlayer
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "b",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Local URL to MP3 & MP4 Media Studio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Text(
                                    text = "100% On-Device",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        IconButton(
                            onClick = viewModel::openSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.action_settings),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                ) {
                    ConvertPane(
                        composer = uiState.composer,
                        preferences = uiState.preferences,
                        activeTasks = uiState.activeTasks,
                        showHeader = false,
                        onOpenSettings = viewModel::openSettings,
                        onApplyPreset = viewModel::applyPreset,
                        onSaveCurrentAsPreset = viewModel::saveCurrentAsPreset,
                        onDeleteCustomPreset = viewModel::deleteCustomPreset,
                        onPlayDuplicate = viewModel::openBuiltInPlayer,
                        onUrlChanged = viewModel::onUrlChanged,
                        onFileNameChanged = viewModel::onFileNameChanged,
                        onPasteClick = { viewModel.pasteFromClipboard() },
                        onPickLocalFilesClick = {
                            localFilesPicker.launch(arrayOf("video/*", "audio/*"))
                        },
                        onPickCoverArtClick = {
                            coverArtPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onClearClick = viewModel::clearUrl,
                        onFormatSelected = viewModel::onFormatSelected,
                        onResolutionSelected = viewModel::onResolutionSelected,
                        onAudioQualitySelected = viewModel::onAudioQualitySelected,
                        onTrimToggled = viewModel::onTrimToggled,
                        onTrimRangeChanged = viewModel::onTrimRangeChanged,
                        onMp3TagChanged = viewModel::onMp3TagChanged,
                        onSubfolderSelected = viewModel::onSubfolderSelected,
                        onAddCustomFolder = viewModel::onAddCustomFolder,
                        onToggleBatteryFriendly = viewModel::onBatteryFriendlyToggled,
                        onToggleHaptics = viewModel::onHapticsToggled,
                        onToggleWifiOnly = viewModel::onWifiOnlyToggled,
                        onConvertClick = triggerConversion,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onDismissMessage = viewModel::dismissInlineMessage,
                        clipboardSuggestion = uiState.clipboardSuggestion,
                        onAcceptClipboardBanner = viewModel::acceptClipboardBanner,
                        onDismissClipboardBanner = viewModel::dismissClipboardBanner,
                        onOpenVoiceRecorder = viewModel::openVoiceRecorder,
                        modifier = Modifier
                            .weight(1.05f)
                            .fillMaxHeight()
                    )

                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    DownloadsPane(
                        activeTasks = uiState.activeTasks,
                        historyTasks = uiState.historyTasks,
                        queryState = uiState.downloadsQuery,
                        storageStats = uiState.storageStats,
                        availableFolders = uiState.availableDownloadFolders,
                        preferences = uiState.preferences,
                        selectedTaskIds = uiState.selectedTaskIds,
                        vaultUnlocked = uiState.vaultUnlocked,
                        onFilterSelected = viewModel::onFilterSelected,
                        onRequestUnlockVault = requestUnlockVault,
                        onLockVault = viewModel::lockVault,
                        onSortSelected = viewModel::onSortOrderSelected,
                        onSearchQueryChanged = viewModel::onSearchQueryChanged,
                        onFolderFilterSelected = viewModel::onFolderFilterSelected,
                        onToggleBatteryFriendly = viewModel::onBatteryFriendlyToggled,
                        onToggleHaptics = viewModel::onHapticsToggled,
                        onToggleWifiOnly = viewModel::onWifiOnlyToggled,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onPlayInApp = viewModel::openBuiltInPlayer,
                        onInspectTask = viewModel::openInspector,
                        onExtractMp3 = viewModel::extractMp3FromSaved,
                        onOpenExternal = { openSavedMediaExternal(context, it) },
                        onShareTask = { shareSavedMedia(context, it) },
                        onRetryTask = viewModel::retryTask,
                        onRetryAllFailed = viewModel::retryAllFailed,
                        onDeleteTask = viewModel::deleteTask,
                        onCleanCache = viewModel::cleanTempCacheAndFailed,
                        onToggleSelectTask = viewModel::toggleTaskSelection,
                        onSelectAllVisible = viewModel::selectAllVisible,
                        onClearSelection = viewModel::clearSelection,
                        onBulkMoveFolder = viewModel::bulkMoveSelectedToFolder,
                        onBulkExportZip = handleBulkZip,
                        onBulkShare = handleBulkShare,
                        onBulkDelete = viewModel::bulkDeleteSelected,
                        playlists = uiState.playlists,
                        onSelectPlaylistFilter = viewModel::selectPlaylistFilter,
                        onPlayPlaylist = viewModel::playPlaylist,
                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                        onDeletePlaylist = viewModel::deletePlaylist,
                        onOpenAudioMerger = viewModel::openAudioMerger,
                        onBulkAddToPlaylist = viewModel::openPlaylistPickerForTasks,
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    } else {
        val badgeCount = uiState.activeTasks.size + uiState.totalCompletedCount

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                    if (uiState.playbackState.hasActiveSession && !uiState.showPlayerSheet) {
                        MiniPlayerBar(
                            playbackState = uiState.playbackState,
                            onExpand = viewModel::expandMiniPlayer,
                            onTogglePlayPause = { BitPlaybackManager.togglePlayPause() },
                            onSkipNext = { BitPlaybackManager.skipNext() },
                            onClose = viewModel::stopAndClosePlayer
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.testTag("nav_convert_tab"),
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Rounded.Link else Icons.Outlined.Link,
                                    contentDescription = stringResource(R.string.nav_convert)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_convert)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )

                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.testTag("nav_downloads_tab"),
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (badgeCount > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ) {
                                                Text(badgeCount.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == 1) {
                                            Icons.Rounded.DownloadForOffline
                                        } else {
                                            Icons.Outlined.DownloadForOffline
                                        },
                                        contentDescription = stringResource(R.string.nav_downloads)
                                    )
                                }
                            },
                            label = { Text(stringResource(R.string.nav_downloads)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                if (selectedTab == 0) {
                    ConvertPane(
                        composer = uiState.composer,
                        preferences = uiState.preferences,
                        activeTasks = uiState.activeTasks,
                        showHeader = true,
                        onOpenSettings = viewModel::openSettings,
                        onApplyPreset = viewModel::applyPreset,
                        onSaveCurrentAsPreset = viewModel::saveCurrentAsPreset,
                        onDeleteCustomPreset = viewModel::deleteCustomPreset,
                        onPlayDuplicate = viewModel::openBuiltInPlayer,
                        onUrlChanged = viewModel::onUrlChanged,
                        onFileNameChanged = viewModel::onFileNameChanged,
                        onPasteClick = { viewModel.pasteFromClipboard() },
                        onPickLocalFilesClick = {
                            localFilesPicker.launch(arrayOf("video/*", "audio/*"))
                        },
                        onPickCoverArtClick = {
                            coverArtPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onClearClick = viewModel::clearUrl,
                        onFormatSelected = viewModel::onFormatSelected,
                        onResolutionSelected = viewModel::onResolutionSelected,
                        onAudioQualitySelected = viewModel::onAudioQualitySelected,
                        onTrimToggled = viewModel::onTrimToggled,
                        onTrimRangeChanged = viewModel::onTrimRangeChanged,
                        onMp3TagChanged = viewModel::onMp3TagChanged,
                        onSubfolderSelected = viewModel::onSubfolderSelected,
                        onAddCustomFolder = viewModel::onAddCustomFolder,
                        onToggleBatteryFriendly = viewModel::onBatteryFriendlyToggled,
                        onToggleHaptics = viewModel::onHapticsToggled,
                        onToggleWifiOnly = viewModel::onWifiOnlyToggled,
                        onConvertClick = triggerConversion,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onDismissMessage = viewModel::dismissInlineMessage,
                        clipboardSuggestion = uiState.clipboardSuggestion,
                        onAcceptClipboardBanner = viewModel::acceptClipboardBanner,
                        onDismissClipboardBanner = viewModel::dismissClipboardBanner,
                        onOpenVoiceRecorder = viewModel::openVoiceRecorder
                    )
                } else {
                    DownloadsPane(
                        activeTasks = uiState.activeTasks,
                        historyTasks = uiState.historyTasks,
                        queryState = uiState.downloadsQuery,
                        storageStats = uiState.storageStats,
                        availableFolders = uiState.availableDownloadFolders,
                        preferences = uiState.preferences,
                        selectedTaskIds = uiState.selectedTaskIds,
                        vaultUnlocked = uiState.vaultUnlocked,
                        onFilterSelected = viewModel::onFilterSelected,
                        onRequestUnlockVault = requestUnlockVault,
                        onLockVault = viewModel::lockVault,
                        onSortSelected = viewModel::onSortOrderSelected,
                        onSearchQueryChanged = viewModel::onSearchQueryChanged,
                        onFolderFilterSelected = viewModel::onFolderFilterSelected,
                        onToggleBatteryFriendly = viewModel::onBatteryFriendlyToggled,
                        onToggleHaptics = viewModel::onHapticsToggled,
                        onToggleWifiOnly = viewModel::onWifiOnlyToggled,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onPlayInApp = viewModel::openBuiltInPlayer,
                        onInspectTask = viewModel::openInspector,
                        onExtractMp3 = viewModel::extractMp3FromSaved,
                        onOpenExternal = { openSavedMediaExternal(context, it) },
                        onShareTask = { shareSavedMedia(context, it) },
                        onRetryTask = viewModel::retryTask,
                        onRetryAllFailed = viewModel::retryAllFailed,
                        onDeleteTask = viewModel::deleteTask,
                        onCleanCache = viewModel::cleanTempCacheAndFailed,
                        onToggleSelectTask = viewModel::toggleTaskSelection,
                        onSelectAllVisible = viewModel::selectAllVisible,
                        onClearSelection = viewModel::clearSelection,
                        onBulkMoveFolder = viewModel::bulkMoveSelectedToFolder,
                        onBulkExportZip = handleBulkZip,
                        onBulkShare = handleBulkShare,
                        onBulkDelete = viewModel::bulkDeleteSelected,
                        playlists = uiState.playlists,
                        onSelectPlaylistFilter = viewModel::selectPlaylistFilter,
                        onPlayPlaylist = viewModel::playPlaylist,
                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                        onDeletePlaylist = viewModel::deletePlaylist,
                        onOpenAudioMerger = viewModel::openAudioMerger,
                        onBulkAddToPlaylist = viewModel::openPlaylistPickerForTasks
                    )
                }
            }
        }
    }
}

private fun openSavedMediaExternal(context: Context, task: MediaTaskEntity) {
    val uriString = task.outputUri ?: return
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(uriString), task.formatType.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Open ${task.fileName}.${task.formatType.extension}"))
    }.onFailure {
        Toast.makeText(context, "No media player found for ${task.formatType.shortLabel}.", Toast.LENGTH_SHORT).show()
    }
}

private fun shareSavedMedia(context: Context, task: MediaTaskEntity) {
    val uriString = task.outputUri ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = task.formatType.mimeType
        putExtra(Intent.EXTRA_STREAM, Uri.parse(uriString))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share ${task.fileName}.${task.formatType.extension}"))
    }.onFailure {
        Toast.makeText(context, "Unable to share this file.", Toast.LENGTH_SHORT).show()
    }
}

private fun shareMultipleMedia(context: Context, tasks: List<MediaTaskEntity>) {
    val uris = ArrayList<Uri>(tasks.mapNotNull { it.outputUri?.let(Uri::parse) })
    if (uris.isEmpty()) return
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share ${uris.size} files"))
    }.onFailure {
        Toast.makeText(context, "Unable to share selected files.", Toast.LENGTH_SHORT).show()
    }
}

private fun shareZipArchive(context: Context, zipUriString: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, Uri.parse(zipUriString))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share ZIP bundle"))
    }
}

private fun shareImageFile(context: Context, uriString: String, mimeType: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, Uri.parse(uriString))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share media export"))
    }
}

private fun openSoundSettingsHint(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
    }
}
