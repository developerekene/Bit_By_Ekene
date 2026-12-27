package com.devekene.bit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.model.AudioMergeTransition
import com.devekene.bit.model.AudioQuality
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioMergerSheet(
    availableAudioTasks: List<MediaTaskEntity>,
    initialSelectedIds: List<String>,
    onDismiss: () -> Unit,
    onMergeSubmit: suspend (
        orderedTasks: List<MediaTaskEntity>,
        outputTitle: String,
        quality: AudioQuality,
        transition: AudioMergeTransition,
        onProgress: (Float, String) -> Unit
    ) -> Result<String>
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var orderedList by remember(availableAudioTasks, initialSelectedIds) {
        val byId = availableAudioTasks.associateBy { it.id }
        val seeded = initialSelectedIds.mapNotNull { byId[it] }.ifEmpty {
            availableAudioTasks.take(2)
        }
        mutableStateOf(seeded)
    }
    var outputTitle by remember { mutableStateOf("bit_merged_mix") }
    var quality by remember { mutableStateOf(AudioQuality.KBPS_192) }
    var transition by remember { mutableStateOf(AudioMergeTransition.CROSSFADE_1_5S) }
    var isMerging by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusLabel by remember { mutableStateOf<String?>(null) }

    val remainingAudio = remember(availableAudioTasks, orderedList) {
        val chosenIds = orderedList.map { it.id }.toSet()
        availableAudioTasks.filterNot { it.id in chosenIds }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isMerging) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("audio_merger_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "Offline Audio Merger",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Stitch saved MP3s locally with seamless join, pause, or crossfade",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = outputTitle,
                onValueChange = { outputTitle = it },
                enabled = !isMerging,
                label = { Text("Output Mix Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("merger_title_input"),
                shape = MaterialTheme.shapes.small
            )

            // Transition selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Clip Transition",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioMergeTransition.entries.forEach { option ->
                        FilterChip(
                            selected = transition == option,
                            onClick = { if (!isMerging) transition = option },
                            label = { Text(option.label) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }

            // Quality selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Output Bitrate",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioQuality.entries.forEach { q ->
                        FilterChip(
                            selected = quality == q,
                            onClick = { if (!isMerging) quality = q },
                            label = { Text(q.label) },
                            shape = CircleShape
                        )
                    }
                }
            }

            // Ordered clips list
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Stitch Order (${orderedList.size} clips)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (orderedList.isEmpty()) {
                        Text(
                            text = "Add at least 2 saved MP3 files below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        orderedList.forEachIndexed { idx, clip ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = clip.id3Title?.takeIf { it.isNotBlank() } ?: clip.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${clip.qualityLabel} • ${formatMillis(clip.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row {
                                    if (idx > 0) {
                                        IconButton(
                                            enabled = !isMerging,
                                            onClick = {
                                                val mutable = orderedList.toMutableList()
                                                val item = mutable.removeAt(idx)
                                                mutable.add(idx - 1, item)
                                                orderedList = mutable
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move clip up", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    if (idx < orderedList.lastIndex) {
                                        IconButton(
                                            enabled = !isMerging,
                                            onClick = {
                                                val mutable = orderedList.toMutableList()
                                                val item = mutable.removeAt(idx)
                                                mutable.add(idx + 1, item)
                                                orderedList = mutable
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move clip down", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(
                                        enabled = !isMerging,
                                        onClick = { orderedList = orderedList.filterNot { it.id == clip.id } },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove clip", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            if (idx < orderedList.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }

            // Quick-add remaining MP3 tracks
            if (remainingAudio.isNotEmpty() && !isMerging) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Add More Saved MP3s",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        remainingAudio.take(10).forEach { clip ->
                            FilterChip(
                                selected = false,
                                onClick = { orderedList = orderedList + clip },
                                label = {
                                    Text(
                                        text = clip.fileName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            if (isMerging || statusLabel != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isMerging) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                    statusLabel?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (orderedList.size < 2 || isMerging) return@Button
                    isMerging = true
                    progress = 0.05f
                    statusLabel = "Starting local merge..."
                    scope.launch {
                        val res = onMergeSubmit(orderedList, outputTitle, quality, transition) { frac, msg ->
                            progress = frac
                            statusLabel = msg
                        }
                        isMerging = false
                        res.onSuccess { onDismiss() }
                            .onFailure { statusLabel = it.message ?: "Unable to merge selected audio clips." }
                    }
                },
                enabled = orderedList.size >= 2 && !isMerging,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("merger_confirm_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = if (orderedList.size >= 2) Icons.Rounded.Merge else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isMerging) "Stitching Locally..." else "Merge ${orderedList.size} Clips to MP3",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
