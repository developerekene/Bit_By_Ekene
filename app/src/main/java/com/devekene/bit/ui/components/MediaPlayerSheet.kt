package com.devekene.bit.ui.components

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.media.BitPlaybackManager
import com.devekene.bit.media.PlaybackUiState
import com.devekene.bit.model.AudioEqPreset
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.SleepTimerOption
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPlayerSheet(
    playbackState: PlaybackUiState,
    onDismiss: () -> Unit,
    onOpenExternal: (MediaTaskEntity) -> Unit,
    onShare: (MediaTaskEntity) -> Unit,
    onInspectDetails: (MediaTaskEntity) -> Unit = {},
    onSaveRingtone: ((MediaTaskEntity) -> Unit)? = null,
    onCaptureSnapshot: ((MediaTaskEntity, Long) -> Unit)? = null,
    onOpenGifStudio: ((MediaTaskEntity, Long) -> Unit)? = null
) {
    val task = playbackState.currentTask ?: return
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isVideo = task.formatType == MediaFormatType.MP4
    val exoPlayer = remember(context) { BitPlaybackManager.getOrCreatePlayer(context) }

    val speeds = remember { listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f) }
    var showSleepMenu by remember { mutableStateOf(false) }
    var showQueuePanel by remember { mutableStateOf(false) }

    val waveform = remember(task.id) {
        val seed = (task.id.hashCode() and 0xFF) * 0.05
        List(48) { idx ->
            (0.24f + 0.68f * abs(sin(idx * 0.55 + seed) * kotlin.math.cos(idx * 0.21 + 0.3)))
                .toFloat()
                .coerceIn(0.18f, 0.96f)
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackBgColor = MaterialTheme.colorScheme.primaryContainer

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("media_player_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.id3Title?.takeIf { it.isNotBlank() }
                            ?: "${task.fileName}.${task.formatType.extension}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildList {
                        task.id3Artist?.takeIf { it.isNotBlank() }?.let { add(it) }
                        add("${task.formatType.shortLabel} • ${task.qualityLabel}")
                        if (task.subfolder.isNotBlank()) add(task.subfolder)
                    }.joinToString(" · ")
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (isVideo && onCaptureSnapshot != null) {
                        FilledTonalIconButton(
                            onClick = { onCaptureSnapshot(task, playbackState.positionMs) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_snapshot_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = "Capture frame snapshot",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (isVideo && onOpenGifStudio != null) {
                        FilledTonalIconButton(
                            onClick = { onOpenGifStudio(task, playbackState.positionMs) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_gif_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GifBox,
                                contentDescription = "Export animated GIF",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (!isVideo && onSaveRingtone != null) {
                        FilledTonalIconButton(
                            onClick = { onSaveRingtone(task) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = "Save as Ringtone",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = { onInspectDetails(task) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Media specifications",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { onShare(task) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share media",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Video viewport OR Audio Cover/Art display
            if (isVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                        },
                        modifier = Modifier.matchParentSize()
                    )
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val artModel: Any? = when {
                            !task.coverArtUri.isNullOrBlank() -> Uri.parse(task.coverArtUri)
                            !task.thumbnailPath.isNullOrBlank() -> File(task.thumbnailPath)
                            else -> null
                        }
                        if (artModel != null) {
                            AsyncImage(
                                model = artModel,
                                contentDescription = "Audio track artwork",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                }
            }

            // Interactive Waveform Scrubber with A–B Loop Highlight
            val durationMs = playbackState.durationMs.coerceAtLeast(1L)
            val positionMs = playbackState.positionMs.coerceIn(0L, durationMs)
            val progressFrac = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val aFrac = playbackState.loopPointA?.let { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }
            val bFrac = playbackState.loopPointB?.let { (it.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .pointerInput(durationMs) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                BitPlaybackManager.seekTo((frac * durationMs).toLong())
                            }
                        }
                        .pointerInput(durationMs) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                BitPlaybackManager.seekTo((frac * durationMs).toLong())
                            }
                        }
                        .testTag("waveform_scrubber")
                ) {
                    if (aFrac != null && bFrac != null && bFrac > aFrac) {
                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.14f),
                            topLeft = Offset(aFrac * size.width, 0f),
                            size = Size((bFrac - aFrac) * size.width, size.height),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }

                    val count = waveform.size
                    val slot = size.width / count
                    val barW = (slot * 0.54f).coerceAtLeast(3.dp.toPx())

                    waveform.forEachIndexed { idx, amp ->
                        val frac = (idx + 0.5f) / count.toFloat()
                        val played = frac <= progressFrac
                        val barH = size.height * amp
                        val x = idx * slot + (slot - barW) / 2f
                        val y = (size.height - barH) / 2f
                        drawRoundRect(
                            color = if (played) primaryColor else trackBgColor,
                            topLeft = Offset(x, y),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }

                    aFrac?.let {
                        val ax = (it * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                        drawLine(
                            color = secondaryColor,
                            start = Offset(ax, 0f),
                            end = Offset(ax, size.height),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                    bFrac?.let {
                        val bx = (it * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                        drawLine(
                            color = secondaryColor,
                            start = Offset(bx, 0f),
                            end = Offset(bx, size.height),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    val headX = (progressFrac * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                    drawLine(
                        color = primaryColor,
                        start = Offset(headX, 2.dp.toPx()),
                        end = Offset(headX, size.height - 2.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMillis(positionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (playbackState.loopPointA != null || playbackState.loopPointB != null) {
                        Text(
                            text = "Loop ${playbackState.loopPointA?.let { formatMillis(it) } ?: "—"} → ${playbackState.loopPointB?.let { formatMillis(it) } ?: "…"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = formatMillis(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Transport Controls (Shuffle, Prev, -10s, Play/Pause, +10s, Next, Repeat)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { BitPlaybackManager.toggleShuffle() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("player_shuffle_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playbackState.shuffleEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                IconButton(
                    onClick = { BitPlaybackManager.skipPrevious() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                FilledTonalIconButton(
                    onClick = { BitPlaybackManager.skipBy(-10_000L) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "Rewind 10 seconds"
                    )
                }

                FilledIconButton(
                    onClick = { BitPlaybackManager.togglePlayPause() },
                    modifier = Modifier
                        .size(62.dp)
                        .testTag("player_play_pause_button"),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(32.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = { BitPlaybackManager.skipBy(10_000L) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "Forward 10 seconds"
                    )
                }

                IconButton(
                    onClick = { BitPlaybackManager.skipNext() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = { BitPlaybackManager.cycleRepeatMode() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("player_repeat_button")
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Repeat mode",
                        tint = if (playbackState.repeatMode != Player.REPEAT_MODE_OFF) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // Utility strip: A–B Loop, Sleep Timer, Speed, Queue, External
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = playbackState.loopPointA != null,
                    onClick = { BitPlaybackManager.toggleAbLoopPoint() },
                    label = {
                        Text(
                            when {
                                playbackState.loopPointA == null -> "A–B Loop"
                                playbackState.loopPointB == null -> "Set B"
                                else -> "Clear A–B"
                            }
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    shape = CircleShape,
                    modifier = Modifier.testTag("player_ab_loop_chip"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    )
                )

                Box {
                    val sleepLabel = when {
                        playbackState.sleepTimer == SleepTimerOption.OFF -> "Sleep"
                        playbackState.sleepTimer == SleepTimerOption.END_OF_TRACK -> "End of Track"
                        else -> {
                            val mins = ((playbackState.sleepRemainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                            "Sleep ${mins}m"
                        }
                    }
                    FilterChip(
                        selected = playbackState.sleepTimer != SleepTimerOption.OFF,
                        onClick = { showSleepMenu = true },
                        label = { Text(sleepLabel) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("player_sleep_timer_chip"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                    DropdownMenu(
                        expanded = showSleepMenu,
                        onDismissRequest = { showSleepMenu = false }
                    ) {
                        SleepTimerOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        fontWeight = if (playbackState.sleepTimer == option) FontWeight.Bold else FontWeight.Normal,
                                        color = if (playbackState.sleepTimer == option) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    BitPlaybackManager.setSleepTimer(option)
                                    showSleepMenu = false
                                }
                            )
                        }
                    }
                }

                FilterChip(
                    selected = playbackState.speed != 1f,
                    onClick = {
                        val nextIdx = (speeds.indexOf(playbackState.speed) + 1) % speeds.size
                        BitPlaybackManager.setPlaybackSpeed(speeds[nextIdx])
                    },
                    label = { Text("${playbackState.speed}x") },
                    shape = CircleShape,
                    modifier = Modifier.testTag("player_speed_button")
                )

                FilterChip(
                    selected = showQueuePanel,
                    onClick = { showQueuePanel = !showQueuePanel },
                    label = { Text("Up Next (${playbackState.queue.size})") },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    shape = CircleShape,
                    modifier = Modifier.testTag("player_up_next_chip")
                )

                TextButton(
                    onClick = { onOpenExternal(task) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("External")
                }
            }

            // Live Audio EQ Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "Audio Equalizer",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                AudioEqPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = playbackState.eqPreset == preset,
                        onClick = { BitPlaybackManager.applyEqPreset(preset) },
                        label = { Text(preset.label) },
                        shape = CircleShape,
                        modifier = Modifier.testTag("player_eq_${preset.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            // Expandable Up-Next Queue Panel
            AnimatedVisibility(visible = showQueuePanel) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("player_queue_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Up Next Queue (${playbackState.queue.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        playbackState.queue.forEachIndexed { idx, item ->
                            val isCurrent = idx == playbackState.currentIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .clickable { BitPlaybackManager.jumpToQueueIndex(idx) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.id3Title?.takeIf { it.isNotBlank() } ?: item.fileName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.formatType.shortLabel} • ${item.qualityLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    if (idx > 0) {
                                        IconButton(
                                            onClick = { BitPlaybackManager.moveQueueItem(idx, idx - 1) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = "Move up",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    if (idx < playbackState.queue.lastIndex) {
                                        IconButton(
                                            onClick = { BitPlaybackManager.moveQueueItem(idx, idx + 1) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDownward,
                                                contentDescription = "Move down",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    if (playbackState.queue.size > 1) {
                                        IconButton(
                                            onClick = { BitPlaybackManager.removeQueueItem(idx) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove from queue",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (idx < playbackState.queue.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
