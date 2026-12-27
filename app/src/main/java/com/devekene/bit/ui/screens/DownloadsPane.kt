package com.devekene.bit.ui.screens

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.devekene.bit.R
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.data.local.PlaylistSummary
import com.devekene.bit.data.preferences.BitUserPreferences
import com.devekene.bit.model.ConversionStatus
import com.devekene.bit.model.DownloadsSortOrder
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.StorageStats
import com.devekene.bit.ui.DownloadsFilter
import com.devekene.bit.ui.DownloadsQueryState
import com.devekene.bit.ui.components.ActiveTaskProgressCard
import com.devekene.bit.ui.components.QueueHeaderControls
import com.devekene.bit.ui.components.StorageDashboardCard
import com.devekene.bit.ui.components.formatMillis
import com.devekene.bit.ui.theme.BitSuccess
import com.devekene.bit.ui.theme.BitSuccessContainer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DownloadsPane(
    activeTasks: List<MediaTaskEntity>,
    historyTasks: List<MediaTaskEntity>,
    queryState: DownloadsQueryState,
    storageStats: StorageStats,
    availableFolders: List<String>,
    preferences: BitUserPreferences,
    selectedTaskIds: Set<String>,
    vaultUnlocked: Boolean,
    onFilterSelected: (DownloadsFilter) -> Unit,
    onRequestUnlockVault: () -> Unit,
    onLockVault: () -> Unit,
    onSortSelected: (DownloadsSortOrder) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onFolderFilterSelected: (String?) -> Unit,
    onToggleBatteryFriendly: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onPauseTask: (String) -> Unit,
    onResumeTask: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onMoveTaskUp: (MediaTaskEntity) -> Unit,
    onMoveTaskDown: (MediaTaskEntity) -> Unit,
    onCancelTask: (String) -> Unit,
    onPlayInApp: (MediaTaskEntity) -> Unit,
    onInspectTask: (MediaTaskEntity) -> Unit,
    onExtractMp3: (MediaTaskEntity) -> Unit,
    onOpenExternal: (MediaTaskEntity) -> Unit,
    onShareTask: (MediaTaskEntity) -> Unit,
    onRetryTask: (MediaTaskEntity) -> Unit,
    onRetryAllFailed: () -> Unit,
    onDeleteTask: (MediaTaskEntity) -> Unit,
    onCleanCache: () -> Unit,
    onToggleSelectTask: (String) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onBulkMoveFolder: (String) -> Unit,
    onBulkExportZip: () -> Unit,
    onBulkShare: () -> Unit,
    onBulkDelete: () -> Unit,
    playlists: List<PlaylistSummary> = emptyList(),
    onSelectPlaylistFilter: (String?) -> Unit = {},
    onPlayPlaylist: (String) -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onDeletePlaylist: (String) -> Unit = {},
    onOpenAudioMerger: (List<String>) -> Unit = {},
    onBulkAddToPlaylist: (List<String>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hasFailed = storageStats.failedCount > 0
    val isSelectionMode = selectedTaskIds.isNotEmpty()
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var customMoveFolder by remember { mutableStateOf("") }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("New Offline Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist name") },
                    placeholder = { Text("e.g. Commute Mix, Study Beats") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_playlist_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName)
                            newPlaylistName = ""
                            showCreatePlaylistDialog = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMoveFolderDialog) {
        AlertDialog(
            onDismissRequest = { showMoveFolderDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Move ${selectedTaskIds.size} item(s)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = customMoveFolder.isEmpty(),
                            onClick = { customMoveFolder = "" },
                            label = { Text("Root") }
                        )
                        preferences.savedFolders.forEach { folder ->
                            FilterChip(
                                selected = customMoveFolder.equals(folder, ignoreCase = true),
                                onClick = { customMoveFolder = folder },
                                label = { Text(folder) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customMoveFolder,
                        onValueChange = { customMoveFolder = it },
                        label = { Text("Destination folder") },
                        placeholder = { Text("Leave blank for Downloads/bit") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onBulkMoveFolder(customMoveFolder)
                        showMoveFolderDialog = false
                    }
                ) { Text("Move") }
            },
            dismissButton = {
                TextButton(onClick = { showMoveFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBulkDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Delete ${selectedTaskIds.size} file(s)?") },
            text = { Text("This removes the selected media files permanently from your local storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onBulkDelete()
                        showBulkDeleteDialog = false
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp)
                .padding(horizontal = 20.dp)
                .testTag("downloads_list"),
            contentPadding = PaddingValues(top = 16.dp, bottom = if (isSelectionMode) 96.dp else 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Retry Failed / Sort button
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (queryState.filter == DownloadsFilter.VAULT) "Private Vault" else stringResource(R.string.nav_downloads),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (queryState.filter == DownloadsFilter.VAULT) {
                                "Hidden from public gallery • 100% local"
                            } else {
                                "Saved locally • Long-press to multi-select"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (queryState.filter == DownloadsFilter.VAULT && vaultUnlocked) {
                            IconButton(
                                onClick = onLockVault,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("lock_vault_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Lock Private Vault",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (queryState.filter != DownloadsFilter.VAULT) {
                            IconButton(
                                onClick = { onOpenAudioMerger(emptyList()) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_merger_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Merge,
                                    contentDescription = stringResource(R.string.action_merge),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (hasFailed) {
                            TextButton(
                                onClick = onRetryAllFailed,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("retry_all_failed_button")
                            ) {
                                Text("Retry failed")
                            }
                        }

                        Box {
                            TextButton(
                                onClick = { sortMenuExpanded = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sort,
                                    contentDescription = "Sort downloads",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(queryState.sortOrder.label)
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                DownloadsSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.label,
                                                fontWeight = if (order == queryState.sortOrder) FontWeight.Bold else FontWeight.Normal,
                                                color = if (order == queryState.sortOrder) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        },
                                        onClick = {
                                            onSortSelected(order)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Local Storage Dashboard + Cache Cleaner
            item(key = "storage_dashboard") {
                StorageDashboardCard(
                    stats = storageStats,
                    onCleanCache = onCleanCache
                )
            }

            // Smart Search Bar
            item(key = "search_bar") {
                OutlinedTextField(
                    value = queryState.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("downloads_search_input"),
                    placeholder = { Text("Search title, artist, quality, folder…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (queryState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChanged("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            // Format, Vault & Folder Filter Chips
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DownloadsFilter.entries.forEach { filter ->
                            val isVault = filter == DownloadsFilter.VAULT
                            FilterChip(
                                selected = queryState.filter == filter,
                                onClick = {
                                    if (isVault && !vaultUnlocked) {
                                        onRequestUnlockVault()
                                    } else {
                                        onFilterSelected(filter)
                                    }
                                },
                                label = {
                                    Text(
                                        if (isVault && storageStats.privateCount > 0) {
                                            "${filter.label} (${storageStats.privateCount})"
                                        } else {
                                            filter.label
                                        }
                                    )
                                },
                                leadingIcon = if (isVault) {
                                    {
                                        Icon(
                                            imageVector = if (vaultUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("filter_${filter.name.lowercase(Locale.ROOT)}"),
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }

                    if (availableFolders.isNotEmpty() && queryState.filter != DownloadsFilter.VAULT) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = queryState.folderFilter == null,
                                onClick = { onFolderFilterSelected(null) },
                                label = { Text("All folders") },
                                shape = CircleShape
                            )
                            availableFolders.forEach { folder ->
                                FilterChip(
                                    selected = queryState.folderFilter.equals(folder, ignoreCase = true),
                                    onClick = { onFolderFilterSelected(folder) },
                                    label = { Text(folder) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    shape = CircleShape
                                )
                            }
                        }
                    }
                    // Offline Playlists Strip
                    if (queryState.filter != DownloadsFilter.VAULT) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("playlists_strip"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = { showCreatePlaylistDialog = true },
                                label = { Text("New Playlist") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("create_playlist_chip"),
                                shape = CircleShape
                            )

                            playlists.forEach { summary ->
                                val isSelectedPl = queryState.playlistFilterId == summary.playlist.id
                                FilterChip(
                                    selected = isSelectedPl,
                                    onClick = {
                                        onSelectPlaylistFilter(if (isSelectedPl) null else summary.playlist.id)
                                    },
                                    label = {
                                        Text("${summary.playlist.name} (${summary.trackCount})")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("playlist_chip_${summary.playlist.id}"),
                                    shape = CircleShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                )
                            }
                        }

                        val activePlaylist = playlists.firstOrNull { it.playlist.id == queryState.playlistFilterId }
                        if (activePlaylist != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${activePlaylist.playlist.name} • ${activePlaylist.trackCount} track(s)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { onPlayPlaylist(activePlaylist.playlist.id) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("play_active_playlist_button")
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Play All")
                                        }
                                        IconButton(
                                            onClick = { onDeletePlaylist(activePlaylist.playlist.id) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("delete_active_playlist_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete playlist",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Queue inside Downloads tab as well
            if (activeTasks.isNotEmpty()) {
                item(key = "queue_controls") {
                    QueueHeaderControls(
                        activeTasks = activeTasks,
                        batteryFriendlyMode = preferences.batteryFriendlyMode,
                        hapticFeedbackEnabled = preferences.hapticFeedbackEnabled,
                        wifiOnlyMode = preferences.wifiOnlyMode,
                        onToggleBatteryFriendly = onToggleBatteryFriendly,
                        onToggleHaptics = onToggleHaptics,
                        onToggleWifiOnly = onToggleWifiOnly,
                        onPauseAll = onPauseAll,
                        onResumeAll = onResumeAll
                    )
                }

                val queuedReorderable = activeTasks.filterNot { it.statusEnum.isRunning }
                items(activeTasks, key = { "active_${it.id}" }) { task ->
                    val reorderIdx = queuedReorderable.indexOfFirst { it.id == task.id }
                    ActiveTaskProgressCard(
                        task = task,
                        canMoveUp = reorderIdx > 0,
                        canMoveDown = reorderIdx >= 0 && reorderIdx < queuedReorderable.lastIndex,
                        onPause = { onPauseTask(task.id) },
                        onResume = { onResumeTask(task.id) },
                        onMoveUp = { onMoveTaskUp(task) },
                        onMoveDown = { onMoveTaskDown(task) },
                        onCancel = { onCancelTask(task.id) }
                    )
                }
            }

            if (activeTasks.isEmpty() && historyTasks.isEmpty()) {
                item(key = "empty_state") {
                    EmptyDownloadsState(
                        isVault = queryState.filter == DownloadsFilter.VAULT,
                        isSearchFiltered = queryState.searchQuery.isNotBlank() || queryState.folderFilter != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp)
                    )
                }
            } else {
                items(historyTasks, key = { it.id }) { task ->
                    val isSelected = task.id in selectedTaskIds
                    SavedMediaCard(
                        task = task,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onToggleSelect = { onToggleSelectTask(task.id) },
                        onPlayInApp = { onPlayInApp(task) },
                        onInspect = { onInspectTask(task) },
                        onExtractMp3 = { onExtractMp3(task) },
                        onOpenExternal = { onOpenExternal(task) },
                        onShare = { onShareTask(task) },
                        onRetry = { onRetryTask(task) },
                        onDelete = { onDeleteTask(task) }
                    )
                }
            }
        }

        // Floating Multi-Select Batch Action Bar
        if (isSelectionMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .testTag("batch_selection_bar"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                        Text(
                            text = "${selectedTaskIds.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val selectedMp3Ids = historyTasks
                            .filter { it.id in selectedTaskIds && it.formatType == MediaFormatType.MP3 }
                            .map { it.id }

                        IconButton(
                            onClick = onSelectAllVisible,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                        }
                        IconButton(
                            onClick = { onBulkAddToPlaylist(selectedTaskIds.toList()) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("batch_playlist_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add selected to playlist")
                        }
                        if (selectedMp3Ids.size >= 2) {
                            IconButton(
                                onClick = { onOpenAudioMerger(selectedMp3Ids) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("batch_merge_button")
                            ) {
                                Icon(Icons.Rounded.Merge, contentDescription = "Merge selected MP3s")
                            }
                        }
                        IconButton(
                            onClick = { showMoveFolderDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("batch_move_button")
                        ) {
                            Icon(Icons.Rounded.DriveFileMove, contentDescription = "Move selected to folder")
                        }
                        IconButton(
                            onClick = onBulkExportZip,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("batch_zip_button")
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = "Export selected as ZIP")
                        }
                        IconButton(
                            onClick = onBulkShare,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("batch_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share selected files")
                        }
                        IconButton(
                            onClick = { showBulkDeleteDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("batch_delete_button")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete selected files")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedMediaCard(
    task: MediaTaskEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPlayInApp: () -> Unit,
    onInspect: () -> Unit,
    onExtractMp3: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val isCompleted = task.statusEnum == ConversionStatus.COMPLETED
    val isMp3 = task.formatType == MediaFormatType.MP3
    val sizeText = if (task.fileSizeBytes > 0L) {
        Formatter.formatShortFileSize(context, task.fileSizeBytes)
    } else null
    val durationText = if (task.durationMs > 0L) formatMillis(task.durationMs) else null
    val dateText = formatDate(task.completedAt ?: task.createdAt)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode && isCompleted) {
                        onToggleSelect()
                    } else if (isCompleted) {
                        onInspect()
                    }
                },
                onLongClick = {
                    if (isCompleted) onToggleSelect()
                }
            )
            .testTag("download_item_${task.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = when {
                isSelected -> MaterialTheme.colorScheme.primary
                isCompleted -> MaterialTheme.colorScheme.outlineVariant
                else -> MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isSelectionMode && isCompleted) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isCompleted) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val thumbModel: Any? = when {
                        !isCompleted -> null
                        !task.coverArtUri.isNullOrBlank() -> Uri.parse(task.coverArtUri)
                        !task.thumbnailPath.isNullOrBlank() -> File(task.thumbnailPath)
                        else -> null
                    }
                    if (thumbModel != null) {
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = "Saved media thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Icon(
                            imageVector = when {
                                !isCompleted -> Icons.Rounded.ErrorOutline
                                isMp3 -> Icons.Rounded.MusicNote
                                else -> Icons.Rounded.Movie
                            },
                            contentDescription = null,
                            tint = if (isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.id3Title?.takeIf { it.isNotBlank() }
                            ?: "${task.fileName}.${task.formatType.extension}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!task.id3Artist.isNullOrBlank()) {
                        Text(
                            text = task.id3Artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isCompleted) BitSuccessContainer else MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = if (isCompleted) {
                                    "${task.formatType.shortLabel} • ${task.qualityLabel}"
                                } else {
                                    task.statusEnum.name.lowercase().replaceFirstChar { it.uppercase() }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCompleted) BitSuccess else MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (sizeText != null) {
                            Text(
                                text = sizeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (durationText != null) {
                            Text(
                                text = "• $durationText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (isCompleted) {
                    IconButton(
                        onClick = onInspect,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("inspect_download_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.action_details),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_download_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isCompleted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (task.isPrivate) Icons.Rounded.Lock else Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = if (task.isPrivate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${task.displayLocation ?: "Downloads/bit"} • $dateText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onPlayInApp,
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("play_download_${task.id}"),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_play),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    if (!isMp3) {
                        OutlinedButton(
                            onClick = onExtractMp3,
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("extract_mp3_${task.id}"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Audiotrack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("To MP3", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenExternal,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_download_${task.id}"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_open),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("share_download_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.action_share),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                Text(
                    text = task.errorMessage ?: task.stageLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry conversion")
                }
            }
        }
    }
}

@Composable
private fun EmptyDownloadsState(
    isVault: Boolean,
    isSearchFiltered: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_bit_empty_vault_1796414780844),
            contentDescription = "Empty local media vault illustration",
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(160.dp)
                .clip(MaterialTheme.shapes.large),
            contentScale = ContentScale.Fit
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = when {
                isVault -> "Private Vault is empty"
                isSearchFiltered -> "No matching media"
                else -> "No saved media yet"
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                isVault -> "Tap Details on any saved download to move it into your biometric-protected Private Vault."
                isSearchFiltered -> "Try clearing your search or switching folder filters."
                else -> "Paste links or pick local files to convert them into MP3 audio or MP4 video stored directly on your device."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp)
        )
    }
}

private fun formatDate(timestampMs: Long): String {
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMs))
}
