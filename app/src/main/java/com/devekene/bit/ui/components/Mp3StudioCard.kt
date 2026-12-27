package com.devekene.bit.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.devekene.bit.model.AudioEqPreset
import com.devekene.bit.model.Mp3TagConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Mp3StudioCard(
    config: Mp3TagConfig,
    onConfigChanged: ((Mp3TagConfig) -> Mp3TagConfig) -> Unit,
    onPickCoverArtClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    val activeBadges = buildList {
        if (config.title.isNotBlank() || config.artist.isNotBlank() || config.album.isNotBlank()) add("ID3 Tags")
        if (!config.coverArtUri.isNullOrBlank()) add("Cover Art")
        if (config.normalizeAudio) add("Normalize")
        if (config.fadeInOut) add("Fade")
        if (config.trimSilence) add("Silence Trim")
        if (kotlin.math.abs(config.tempoFactor - 1.0f) > 0.02f) add("${String.format(java.util.Locale.US, "%.2fx", config.tempoFactor)}")
        if (kotlin.math.abs(config.pitchSemitones) > 0.1f) add("${if (config.pitchSemitones > 0f) "+" else ""}${config.pitchSemitones.toInt()}st")
        if (config.eqPreset != AudioEqPreset.FLAT) add(config.eqPreset.label)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mp3_studio_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (activeBadges.isNotEmpty()) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "MP3 Tag Editor & Audio Polish",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (activeBadges.isNotEmpty()) {
                                activeBadges.joinToString(" • ")
                            } else {
                                "ID3 tags, cover art, normalize, fade & EQ"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activeBadges.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse MP3 studio" else "Expand MP3 studio",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!config.coverArtUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = Uri.parse(config.coverArtUri),
                                    contentDescription = "Selected album cover art",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = onPickCoverArtClick,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_cover_art_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (config.coverArtUri.isNullOrBlank()) "Add Cover Art" else "Change Cover Art")
                        }

                        if (!config.coverArtUri.isNullOrBlank()) {
                            IconButton(
                                onClick = { onConfigChanged { it.copy(coverArtUri = null) } },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove cover art"
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = config.title,
                        onValueChange = { v -> onConfigChanged { it.copy(title = v) } },
                        label = { Text("Track Title (ID3)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("id3_title_input"),
                        shape = MaterialTheme.shapes.small,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = config.artist,
                            onValueChange = { v -> onConfigChanged { it.copy(artist = v) } },
                            label = { Text("Artist") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("id3_artist_input"),
                            shape = MaterialTheme.shapes.small,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                        OutlinedTextField(
                            value = config.album,
                            onValueChange = { v -> onConfigChanged { it.copy(album = v) } },
                            label = { Text("Album") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("id3_album_input"),
                            shape = MaterialTheme.shapes.small,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Volume Normalization",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Balances quiet recordings with soft peak limiting",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.normalizeAudio,
                            onCheckedChange = { checked ->
                                onConfigChanged { it.copy(normalizeAudio = checked) }
                            },
                            modifier = Modifier.testTag("normalize_audio_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Smooth Fade-In & Fade-Out",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Applies a gentle 1.5s volume ramp at both ends",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.fadeInOut,
                            onCheckedChange = { checked ->
                                onConfigChanged { it.copy(fadeInOut = checked) }
                            },
                            modifier = Modifier.testTag("fade_audio_switch")
                        )
                    }

                    // Trim Leading & Trailing Silence
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Trim Dead Silence",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Automatically strips quiet pauses from start & end",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.trimSilence,
                            onCheckedChange = { checked ->
                                onConfigChanged { it.copy(trimSilence = checked) }
                            },
                            modifier = Modifier.testTag("trim_silence_switch")
                        )
                    }

                    // Tempo & Pitch Effects
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tempo (${String.format(java.util.Locale.US, "%.2fx", config.tempoFactor)})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (kotlin.math.abs(config.tempoFactor - 1.0f) > 0.02f || kotlin.math.abs(config.pitchSemitones) > 0.1f) {
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        onConfigChanged { it.copy(tempoFactor = 1.0f, pitchSemitones = 0f) }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Reset")
                                }
                            }
                        }
                        androidx.compose.material3.Slider(
                            value = config.tempoFactor,
                            onValueChange = { v ->
                                val snapped = (kotlin.math.round(v * 20f) / 20f).coerceIn(0.75f, 1.50f)
                                onConfigChanged { it.copy(tempoFactor = snapped) }
                            },
                            valueRange = 0.75f..1.50f,
                            modifier = Modifier.testTag("tempo_slider")
                        )

                        val pitchLabel = if (config.pitchSemitones > 0f) {
                            "+${config.pitchSemitones.toInt()} st"
                        } else {
                            "${config.pitchSemitones.toInt()} st"
                        }
                        Text(
                            text = "Pitch Shift ($pitchLabel)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        androidx.compose.material3.Slider(
                            value = config.pitchSemitones,
                            onValueChange = { v ->
                                val snapped = kotlin.math.round(v).coerceIn(-6f, 6f)
                                onConfigChanged { it.copy(pitchSemitones = snapped) }
                            },
                            valueRange = -6f..6f,
                            steps = 11,
                            modifier = Modifier.testTag("pitch_slider")
                        )
                    }

                    // Export Audio EQ Preset
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Bake-In Audio EQ",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AudioEqPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = config.eqPreset == preset,
                                    onClick = { onConfigChanged { it.copy(eqPreset = preset) } },
                                    label = { Text(preset.label) },
                                    shape = CircleShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
