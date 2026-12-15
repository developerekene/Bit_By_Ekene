package com.devekene.bit.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devekene.bit.model.TrimConfig
import com.devekene.bit.ui.theme.BitPurple
import com.devekene.bit.ui.theme.BitPurpleContainer
import kotlin.math.sin

@Composable
fun TrimStudioCard(
    durationMs: Long,
    trimConfig: TrimConfig,
    onTrimToggled: (Boolean) -> Unit,
    onTrimRangeChanged: (Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val effectiveMaxMs = if (durationMs > 1000L) durationMs else 180_000L
    val currentEnd = if (trimConfig.endMs > 0L) trimConfig.endMs.coerceAtMost(effectiveMaxMs) else effectiveMaxMs
    val currentStart = trimConfig.startMs.coerceIn(0L, (currentEnd - 1000L).coerceAtLeast(0L))

    val waveformBars = remember {
        List(44) { i ->
            val v = (0.32f + 0.58f * kotlin.math.abs(sin(i * 0.62 + 0.4))).toFloat()
            v.coerceIn(0.18f, 0.96f)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("trim_studio_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (trimConfig.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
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
                        imageVector = Icons.Rounded.ContentCut,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Clip Trimmer",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (trimConfig.enabled) {
                                "${formatMillis(currentStart)} → ${formatMillis(currentEnd)} (${formatMillis(currentEnd - currentStart)})"
                            } else {
                                "Optional start & end range before export"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (trimConfig.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse trimmer" else "Expand trimmer",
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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Enable clip trimming",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = trimConfig.enabled,
                            onCheckedChange = { enabled ->
                                onTrimToggled(enabled)
                                if (enabled && trimConfig.endMs == 0L) {
                                    onTrimRangeChanged(0L, effectiveMaxMs)
                                }
                            },
                            modifier = Modifier.testTag("trim_enable_switch")
                        )
                    }

                    // Waveform trim visual preview
                    val startFrac = (currentStart.toFloat() / effectiveMaxMs.toFloat()).coerceIn(0f, 1f)
                    val endFrac = (currentEnd.toFloat() / effectiveMaxMs.toFloat()).coerceIn(startFrac, 1f)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        val count = waveformBars.size
                        val slot = size.width / count
                        val barW = (slot * 0.56f).coerceAtLeast(3.dp.toPx())

                        waveformBars.forEachIndexed { idx, amp ->
                            val pos = (idx + 0.5f) / count.toFloat()
                            val active = !trimConfig.enabled || (pos in startFrac..endFrac)
                            val barH = size.height * amp
                            val x = idx * slot + (slot - barW) / 2f
                            val y = (size.height - barH) / 2f
                            drawRoundRect(
                                color = if (active) BitPurple else BitPurpleContainer,
                                topLeft = Offset(x, y),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                        }
                    }

                    RangeSlider(
                        value = currentStart.toFloat()..currentEnd.toFloat(),
                        onValueChange = { range ->
                            val s = range.start.toLong()
                            val e = range.endInclusive.toLong().coerceAtLeast(s + 1000L)
                            onTrimRangeChanged(s, e.coerceAtMost(effectiveMaxMs))
                        },
                        valueRange = 0f..effectiveMaxMs.toFloat(),
                        enabled = trimConfig.enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = BitPurple,
                            activeTrackColor = BitPurple,
                            inactiveTrackColor = BitPurpleContainer
                        ),
                        modifier = Modifier.testTag("trim_range_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimeBadge(label = "Start", value = formatMillis(currentStart))
                        TimeBadge(
                            label = "Clip",
                            value = formatMillis((currentEnd - currentStart).coerceAtLeast(0L)),
                            emphasized = true
                        )
                        TimeBadge(label = "End", value = formatMillis(currentEnd))
                    }

                    if (durationMs <= 0L) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Using 3:00 timeline preview until full media duration is fetched.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeBadge(label: String, value: String, emphasized: Boolean = false) {
    Surface(
        shape = CircleShape,
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
