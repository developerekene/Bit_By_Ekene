package com.devekene.bit.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.MediaPreviewInfo
import com.devekene.bit.model.VideoResolution
import com.devekene.bit.ui.theme.BitPurple
import com.devekene.bit.ui.theme.BitPurpleContainer
import com.devekene.bit.ui.theme.BitWhite
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPreviewCard(
    preview: MediaPreviewInfo,
    selectedFormat: MediaFormatType,
    selectedResolution: VideoResolution,
    selectedAudioQuality: AudioQuality,
    effectiveDurationMs: Long,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val estimatedBytes = when (selectedFormat) {
        MediaFormatType.MP4 -> selectedResolution.estimateSizeBytes(effectiveDurationMs)
        MediaFormatType.MP3 -> selectedAudioQuality.estimateSizeBytes(effectiveDurationMs)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("media_preview_card"),
        shape = MaterialTheme.shapes.medium,
        color = BitWhite,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thumbnail box
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 66.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BitPurpleContainer),
                contentAlignment = Alignment.Center
            ) {
                when {
                    preview.isLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = BitPurple
                        )
                    }

                    !preview.thumbnailPath.isNullOrBlank() -> {
                        AsyncImage(
                            model = File(preview.thumbnailPath),
                            contentDescription = "Media preview thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    }

                    else -> {
                        Icon(
                            imageVector = if (preview.hasVideo) Icons.Rounded.Movie else Icons.Rounded.Audiotrack,
                            contentDescription = null,
                            tint = BitPurple,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                if (preview.durationMs > 0L) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = formatMillis(preview.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = BitWhite,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = when {
                        preview.isLoading -> "Inspecting media stream..."
                        !preview.embeddedTitle.isNullOrBlank() -> preview.embeddedTitle
                        else -> "Live Media Preview"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (preview.isLoading) {
                    Text(
                        text = "Reading duration, native resolution & file size",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        preview.nativeResolutionLabel?.let { resLabel ->
                            MetaPill(text = "Native $resLabel")
                        }
                        if (preview.sourceSizeBytes > 0L) {
                            MetaPill(text = "Src ${Formatter.formatShortFileSize(context, preview.sourceSizeBytes)}")
                        }
                        if (estimatedBytes > 0L) {
                            MetaPill(
                                text = "Est. ~${Formatter.formatShortFileSize(context, estimatedBytes)}",
                                highlighted = true
                            )
                        }
                    }

                    if (!preview.note.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = preview.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaPill(text: String, highlighted: Boolean = false) {
    Surface(
        shape = CircleShape,
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

fun formatMillis(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
