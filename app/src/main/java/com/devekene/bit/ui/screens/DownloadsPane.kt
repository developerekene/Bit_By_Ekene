package com.devekene.bit.ui.screens

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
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
import com.devekene.bit.ui.theme.BitPurple
import com.devekene.bit.ui.theme.BitPurpleContainer
import com.devekene.bit.ui.theme.BitSuccess
import com.devekene.bit.ui.theme.BitSuccessContainer
import com.devekene.bit.ui.theme.BitWhite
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
    onFilterSelected: (DownloadsFilter) -> Unit,
    onSortSelected: (DownloadsSortOrder) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onFolderFilterSelected: (String?) -> Unit,
    onToggleBatteryFriendly: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onPauseTask: (String) -> Unit,
    onResumeTask: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onMoveTaskUp: (MediaTaskEntity) -> Unit,
    onMoveTaskDown: (MediaTaskEntity) -> Unit,
    onCancelTask: (String) -> Unit,
    onPlayInApp: (MediaTaskEntity) -> Unit,
    onOpenExternal: (MediaTaskEntity) -> Unit,
    onShareTask: (MediaTaskEntity) -> Unit,
    onRetryTask: (MediaTaskEntity) -> Unit,
    onDeleteTask: (MediaTaskEntity) -> Unit,
    onClearFailed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasFailed = historyTasks.any {
        it.statusEnum == ConversionStatus.FAILED || it.statusEnum == ConversionStatus.CANCELLED
    }
    var sortMenuExpanded by remember { mutableStateOf(false) }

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
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Sort button
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.nav_downloads),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Saved locally in Downloads/bit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasFailed) {
                            TextButton(
                                onClick = onClearFailed,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Clear failed")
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
                                containerColor = BitWhite
                            ) {
                                DownloadsSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.label,
                                                fontWeight = if (order == queryState.sortOrder) FontWeight.Bold else FontWeight.Normal,
                                                color = if (order == queryState.sortOrder) BitPurple else MaterialTheme.colorScheme.onSurface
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

            // Local Storage Dashboard
            item(key = "storage_dashboard") {
                StorageDashboardCard(stats = storageStats)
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

            // Format & Folder Filter Chips
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DownloadsFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = queryState.filter == filter,
                                onClick = { onFilterSelected(filter) },
                                label = { Text(filter.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("filter_${filter.name.lowercase(Locale.ROOT)}"),
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = BitWhite
                                )
                            )
                        }
                    }

                    if (availableFolders.isNotEmpty()) {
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
                }
            }

            // Active Queue inside Downloads tab as well
            if (activeTasks.isNotEmpty()) {
                item(key = "queue_controls") {
                    QueueHeaderControls(
                        activeTasks = activeTasks,
                        batteryFriendlyMode = preferences.batteryFriendlyMode,
                        hapticFeedbackEnabled = preferences.hapticFeedbackEnabled,
                        onToggleBatteryFriendly = onToggleBatteryFriendly,
                        onToggleHaptics = onToggleHaptics,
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
                        isSearchFiltered = queryState.searchQuery.isNotBlank() || queryState.folderFilter != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp)
                    )
                }
            } else {
                items(historyTasks, key = { it.id }) { task ->
                    SavedMediaCard(
                        task = task,
                        onPlayInApp = { onPlayInApp(task) },
                        onOpenExternal = { onOpenExternal(task) },
                        onShare = { onShareTask(task) },
                        onRetry = { onRetryTask(task) },
                        onDelete = { onDeleteTask(task) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedMediaCard(
    task: MediaTaskEntity,
    onPlayInApp: () -> Unit,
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
            .testTag("download_item_${task.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (isCompleted) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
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
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isCompleted) BitPurpleContainer else MaterialTheme.colorScheme.errorContainer),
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
                            tint = if (isCompleted) BitPurple else MaterialTheme.colorScheme.error,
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
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPlayInApp,
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("play_download_${task.id}"),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_play),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenExternal,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_download_${task.id}"),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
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
            text = if (isSearchFiltered) "No matching media" else "No saved media yet",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isSearchFiltered) {
                "Try clearing your search or switching folder filters."
            } else {
                "Paste links or pick local files to convert them into MP3 audio or MP4 video stored directly on your device."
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
