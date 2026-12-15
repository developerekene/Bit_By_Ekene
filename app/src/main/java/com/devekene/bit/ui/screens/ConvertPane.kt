package com.devekene.bit.ui.screens

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devekene.bit.R
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.data.preferences.BitUserPreferences
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.Mp3TagConfig
import com.devekene.bit.model.VideoResolution
import com.devekene.bit.ui.ConvertComposerState
import com.devekene.bit.ui.components.ActiveTaskProgressCard
import com.devekene.bit.ui.components.MediaPreviewCard
import com.devekene.bit.ui.components.Mp3StudioCard
import com.devekene.bit.ui.components.QueueHeaderControls
import com.devekene.bit.ui.components.TrimStudioCard
import com.devekene.bit.ui.theme.BitPurple
import com.devekene.bit.ui.theme.BitPurpleContainer
import com.devekene.bit.ui.theme.BitWhite

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConvertPane(
    composer: ConvertComposerState,
    preferences: BitUserPreferences,
    activeTasks: List<MediaTaskEntity>,
    showHeader: Boolean,
    onUrlChanged: (String) -> Unit,
    onFileNameChanged: (String) -> Unit,
    onPasteClick: () -> Unit,
    onPickLocalFilesClick: () -> Unit,
    onPickCoverArtClick: () -> Unit,
    onClearClick: () -> Unit,
    onFormatSelected: (MediaFormatType) -> Unit,
    onResolutionSelected: (VideoResolution) -> Unit,
    onAudioQualitySelected: (AudioQuality) -> Unit,
    onTrimToggled: (Boolean) -> Unit,
    onTrimRangeChanged: (Long, Long) -> Unit,
    onMp3TagChanged: ((Mp3TagConfig) -> Mp3TagConfig) -> Unit,
    onSubfolderSelected: (String) -> Unit,
    onAddCustomFolder: (String) -> Unit,
    onToggleBatteryFriendly: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onConvertClick: () -> Unit,
    onPauseTask: (String) -> Unit,
    onResumeTask: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onMoveTaskUp: (MediaTaskEntity) -> Unit,
    onMoveTaskDown: (MediaTaskEntity) -> Unit,
    onCancelTask: (String) -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderInput by remember { mutableStateOf("") }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = BitWhite,
            title = { Text("New Local Subfolder") },
            text = {
                OutlinedTextField(
                    value = newFolderInput,
                    onValueChange = { newFolderInput = it },
                    label = { Text("Folder name inside Downloads/bit") },
                    singleLine = true,
                    placeholder = { Text("e.g. Workout, Lectures") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newFolderInput.isNotBlank()) {
                            onAddCustomFolder(newFolderInput)
                            newFolderInput = ""
                            showNewFolderDialog = false
                        }
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (showHeader) {
                BitCompactHeader()
            }

            // 1. Single / Batch URL & Local Files Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.paste_link_label),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (composer.validBatchCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = if (composer.isBatchMode) {
                                        "Batch • ${composer.validBatchCount} links"
                                    } else {
                                        composer.inspection.sourceKind
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = composer.urlInput,
                        onValueChange = onUrlChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("url_input"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.paste_link_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        minLines = 1,
                        maxLines = 4,
                        shape = MaterialTheme.shapes.medium,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = BitWhite,
                            unfocusedContainerColor = BitWhite,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        trailingIcon = {
                            if (composer.urlInput.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearClick,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onPasteClick,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("paste_button"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_paste),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalButton(
                            onClick = onPickLocalFilesClick,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_local_file_button"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_pick_file),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Live Media Preview (single item)
                    AnimatedVisibility(visible = composer.preview != null && !composer.isBatchMode) {
                        composer.preview?.let { preview ->
                            MediaPreviewCard(
                                preview = preview,
                                selectedFormat = composer.selectedFormat,
                                selectedResolution = composer.selectedResolution,
                                selectedAudioQuality = composer.selectedAudioQuality,
                                effectiveDurationMs = composer.effectiveDurationMs
                            )
                        }
                    }

                    AnimatedVisibility(visible = composer.inspection.isValid && !composer.isBatchMode) {
                        OutlinedTextField(
                            value = composer.customFileName,
                            onValueChange = onFileNameChanged,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("filename_input"),
                            label = { Text("Output file name") },
                            suffix = {
                                Text(
                                    text = ".${composer.selectedFormat.extension}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = BitWhite,
                                unfocusedContainerColor = BitWhite,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            )
                        )
                    }
                }
            }

            // 2. Output Extension Selector (MP3 vs MP4)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Output format",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FormatOptionCard(
                        title = stringResource(R.string.format_audio_mp3),
                        subtitle = "Audio + ID3 Studio",
                        icon = Icons.Rounded.MusicNote,
                        selected = composer.selectedFormat == MediaFormatType.MP3,
                        onClick = { onFormatSelected(MediaFormatType.MP3) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("format_mp3_option")
                    )
                    FormatOptionCard(
                        title = stringResource(R.string.format_video_mp4),
                        subtitle = "Multi-resolution HD",
                        icon = Icons.Rounded.Movie,
                        selected = composer.selectedFormat == MediaFormatType.MP4,
                        onClick = { onFormatSelected(MediaFormatType.MP4) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("format_mp4_option")
                    )
                }
            }

            // 3. Resolution / Bitrate Options with live estimated sizes
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (composer.selectedFormat == MediaFormatType.MP4) {
                            Icons.Rounded.HighQuality
                        } else {
                            Icons.Rounded.Audiotrack
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (composer.selectedFormat == MediaFormatType.MP4) {
                            "Video resolution"
                        } else {
                            "Audio bitrate"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                AnimatedContent(
                    targetState = composer.selectedFormat,
                    label = "quality_options_transition"
                ) { format ->
                    when (format) {
                        MediaFormatType.MP4 -> {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val columns = if (maxWidth >= 460.dp) 4 else 2
                                val rows = VideoResolution.entries.chunked(columns)
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowItems.forEach { res ->
                                                val estBytes = res.estimateSizeBytes(composer.effectiveDurationMs)
                                                val sub = if (estBytes > 0L) {
                                                    "~${Formatter.formatShortFileSize(context, estBytes)}"
                                                } else res.description
                                                QualityChipCard(
                                                    title = res.shortLabel,
                                                    subtitle = sub,
                                                    selected = composer.selectedResolution == res,
                                                    onClick = { onResolutionSelected(res) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("resolution_${res.shortLabel}")
                                                )
                                            }
                                            if (rowItems.size < columns) {
                                                repeat(columns - rowItems.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        MediaFormatType.MP3 -> {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                maxItemsInEachRow = 3
                            ) {
                                AudioQuality.entries.forEach { quality ->
                                    val estBytes = quality.estimateSizeBytes(composer.effectiveDurationMs)
                                    val sub = if (estBytes > 0L) {
                                        "~${Formatter.formatShortFileSize(context, estBytes)}"
                                    } else quality.description
                                    QualityChipCard(
                                        title = quality.label,
                                        subtitle = sub,
                                        selected = composer.selectedAudioQuality == quality,
                                        onClick = { onAudioQualitySelected(quality) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("audio_quality_${quality.bitrateKbps}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Destination Folder Organizer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Save subfolder",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = preferences.selectedSubfolder.isEmpty(),
                        onClick = { onSubfolderSelected("") },
                        label = { Text("Downloads/bit") },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = BitWhite
                        )
                    )
                    preferences.savedFolders.forEach { folder ->
                        FilterChip(
                            selected = preferences.selectedSubfolder.equals(folder, ignoreCase = true),
                            onClick = { onSubfolderSelected(folder) },
                            label = { Text(folder) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = BitWhite
                            )
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showNewFolderDialog = true },
                        label = { Text("New") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("new_folder_chip")
                    )
                }
            }

            // 5. Clip Trimmer Studio (for single item)
            AnimatedVisibility(visible = !composer.isBatchMode) {
                TrimStudioCard(
                    durationMs = composer.preview?.durationMs ?: 0L,
                    trimConfig = composer.trimConfig,
                    onTrimToggled = onTrimToggled,
                    onTrimRangeChanged = onTrimRangeChanged
                )
            }

            // 6. MP3 Tag Editor & Audio Polish Studio (when MP3 is selected)
            AnimatedVisibility(visible = composer.selectedFormat == MediaFormatType.MP3) {
                Mp3StudioCard(
                    config = composer.mp3TagConfig,
                    onConfigChanged = onMp3TagChanged,
                    onPickCoverArtClick = onPickCoverArtClick
                )
            }

            // Inline feedback banner
            AnimatedVisibility(
                visible = !composer.inlineMessage.isNullOrBlank(),
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(200))
            ) {
                composer.inlineMessage?.let { msg ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onDismissMessage,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("OK")
                            }
                        }
                    }
                }
            }

            // 7. Primary Convert CTA
            val profileTag = if (composer.selectedFormat == MediaFormatType.MP4) {
                "MP4 • ${composer.selectedResolution.shortLabel}"
            } else {
                "MP3 • ${composer.selectedAudioQuality.label}"
            }
            val ctaLabel = if (composer.isBatchMode) {
                "Queue ${composer.validBatchCount} Items ($profileTag)"
            } else {
                "${stringResource(R.string.action_convert_download)} ($profileTag)"
            }

            Button(
                onClick = onConvertClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("convert_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = ctaLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 8. Active Background Queue with Pause/Resume, Battery Saver, Reorder
            AnimatedVisibility(visible = activeTasks.isNotEmpty()) {
                val queuedReorderable = activeTasks.filterNot { it.statusEnum.isRunning }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QueueHeaderControls(
                        activeTasks = activeTasks,
                        batteryFriendlyMode = preferences.batteryFriendlyMode,
                        hapticFeedbackEnabled = preferences.hapticFeedbackEnabled,
                        onToggleBatteryFriendly = onToggleBatteryFriendly,
                        onToggleHaptics = onToggleHaptics,
                        onPauseAll = onPauseAll,
                        onResumeAll = onResumeAll
                    )

                    activeTasks.forEach { task ->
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
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun BitCompactHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = RoundedCornerShape(13.dp),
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
                    text = "Local MP3 & MP4 media studio",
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
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(BitPurple)
                )
                Text(
                    text = "On-Device",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun FormatOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val subColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = modifier
            .heightIn(min = 74.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) BitWhite.copy(alpha = 0.18f) else BitPurpleContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) BitWhite else BitPurple,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QualityChipCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else BitWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
