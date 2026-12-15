package com.devekene.bit.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.devekene.bit.R
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.ui.BitViewModel
import com.devekene.bit.ui.components.MediaPlayerSheet
import com.devekene.bit.ui.theme.BitPurple
import com.devekene.bit.ui.theme.BitPurpleContainer
import com.devekene.bit.ui.theme.BitWhite
import kotlinx.serialization.Serializable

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
            BitHomeWorkspace(
                viewModel = viewModel,
                widthSizeClass = widthSizeClass,
                initialTab = initialTab,
                autoPasteOnLaunch = autoPasteOnLaunch
            )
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

    LaunchedEffect(initialTab) {
        selectedTab = initialTab
    }

    LaunchedEffect(autoPasteOnLaunch) {
        if (autoPasteOnLaunch) {
            viewModel.pasteFromClipboard()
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

    // Built-in Media3 ExoPlayer sheet when user taps Play on any saved MP3/MP4
    uiState.playingTask?.let { playingTask ->
        MediaPlayerSheet(
            task = playingTask,
            onDismiss = viewModel::closeBuiltInPlayer,
            onOpenExternal = { openSavedMediaExternal(context, playingTask) },
            onShare = { shareSavedMedia(context, playingTask) }
        )
    }

    val isSplitScreen = widthSizeClass != WindowWidthSizeClass.Compact

    if (!isSplitScreen && selectedTab == 1) {
        BackHandler { selectedTab = 0 }
    }

    if (isSplitScreen) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing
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
                            color = BitPurple
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "b",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = BitWhite,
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

                    Surface(
                        shape = CircleShape,
                        color = BitPurpleContainer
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
                                    .background(BitPurple)
                            )
                            Text(
                                text = "100% On-Device",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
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
                        onConvertClick = triggerConversion,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onDismissMessage = viewModel::dismissInlineMessage,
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
                        onFilterSelected = viewModel::onFilterSelected,
                        onSortSelected = viewModel::onSortOrderSelected,
                        onSearchQueryChanged = viewModel::onSearchQueryChanged,
                        onFolderFilterSelected = viewModel::onFolderFilterSelected,
                        onToggleBatteryFriendly = viewModel::onBatteryFriendlyToggled,
                        onToggleHaptics = viewModel::onHapticsToggled,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onPlayInApp = viewModel::openBuiltInPlayer,
                        onOpenExternal = { openSavedMediaExternal(context, it) },
                        onShareTask = { shareSavedMedia(context, it) },
                        onRetryTask = viewModel::retryTask,
                        onDeleteTask = viewModel::deleteTask,
                        onClearFailed = viewModel::clearFailedTasks,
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
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Column(modifier = Modifier.background(BitWhite)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding(),
                        containerColor = BitWhite,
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
                                                contentColor = BitWhite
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
                        onConvertClick = triggerConversion,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onDismissMessage = viewModel::dismissInlineMessage
                    )
                } else {
                    DownloadsPane(
                        activeTasks = uiState.activeTasks,
                        historyTasks = uiState.historyTasks,
                        queryState = uiState.downloadsQuery,
                        storageStats = uiState.storageStats,
                        availableFolders = uiState.availableDownloadFolders,
                        preferences = uiState.preferences,
                        onFilterSelected = viewModel::onFilterSelected,
                        onSortSelected = viewModel::onSortOrderSelected,
                        onSearchQueryChanged = viewModel::onSearchQueryChanged,
                        onFolderFilterSelected = viewModel::onFolderFilterSelected,
                        onToggleBatteryFriendly = viewModel::onBatteryFriendlyToggled,
                        onToggleHaptics = viewModel::onHapticsToggled,
                        onPauseTask = viewModel::pauseTask,
                        onResumeTask = viewModel::resumeTask,
                        onPauseAll = viewModel::pauseAll,
                        onResumeAll = viewModel::resumeAll,
                        onMoveTaskUp = viewModel::moveTaskUp,
                        onMoveTaskDown = viewModel::moveTaskDown,
                        onCancelTask = viewModel::cancelTask,
                        onPlayInApp = viewModel::openBuiltInPlayer,
                        onOpenExternal = { openSavedMediaExternal(context, it) },
                        onShareTask = { shareSavedMedia(context, it) },
                        onRetryTask = viewModel::retryTask,
                        onDeleteTask = viewModel::deleteTask,
                        onClearFailed = viewModel::clearFailedTasks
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
