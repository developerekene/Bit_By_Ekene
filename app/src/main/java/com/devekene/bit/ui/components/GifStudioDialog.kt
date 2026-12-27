package com.devekene.bit.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.media.SavedMediaLocation
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GifStudioDialog(
    task: MediaTaskEntity,
    initialStartMs: Long,
    onDismiss: () -> Unit,
    onExportGif: suspend (
        startMs: Long,
        durationMs: Long,
        fps: Int,
        widthPx: Int,
        onProgress: (Float, String) -> Unit
    ) -> Result<SavedMediaLocation>,
    onShareGif: (SavedMediaLocation) -> Unit
) {
    val scope = rememberCoroutineScope()
    val maxVideoMs = task.durationMs.coerceAtLeast(3000L)
    var startSec by remember(initialStartMs) {
        mutableFloatStateOf((initialStartMs / 1000f).coerceIn(0f, (maxVideoMs / 1000f - 1f).coerceAtLeast(0f)))
    }
    var clipLengthSec by remember { mutableIntStateOf(4) }
    var fps by remember { mutableIntStateOf(10) }
    var widthPx by remember { mutableIntStateOf(360) }
    var isExporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Video-to-GIF Studio") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gif_studio_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Export a looping GIF locally to Pictures/bit/GIFs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Start timestamp slider
                Column {
                    Text(
                        text = "Start at ${formatMillis((startSec * 1000f).toLong())} (of ${formatMillis(maxVideoMs)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Slider(
                        value = startSec,
                        onValueChange = { startSec = it },
                        enabled = !isExporting,
                        valueRange = 0f..(maxVideoMs / 1000f).coerceAtLeast(1f)
                    )
                }

                // Clip duration chips
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Clip Length", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 4, 6, 8).forEach { sec ->
                            FilterChip(
                                selected = clipLengthSec == sec,
                                onClick = { if (!isExporting) clipLengthSec = sec },
                                label = { Text("${sec}s") },
                                shape = CircleShape
                            )
                        }
                    }
                }

                // FPS & Width
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Frame Rate & Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(8, 10, 14).forEach { f ->
                            FilterChip(
                                selected = fps == f,
                                onClick = { if (!isExporting) fps = f },
                                label = { Text("$f fps") },
                                shape = CircleShape
                            )
                        }
                        listOf(320 to "Compact", 480 to "Sharp").forEach { (w, lbl) ->
                            FilterChip(
                                selected = widthPx == w,
                                onClick = { if (!isExporting) widthPx = w },
                                label = { Text(lbl) },
                                shape = CircleShape
                            )
                        }
                    }
                }

                if (isExporting || statusText != null) {
                    if (isExporting) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                    statusText?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isExporting,
                shape = RoundedCornerShape(12.dp),
                onClick = {
                    isExporting = true
                    progress = 0.05f
                    statusText = "Extracting video frames..."
                    scope.launch {
                        val res = onExportGif(
                            (startSec * 1000f).toLong(),
                            clipLengthSec * 1000L,
                            fps,
                            widthPx
                        ) { frac, msg ->
                            progress = frac
                            statusText = msg
                        }
                        isExporting = false
                        res.onSuccess { saved ->
                            onShareGif(saved)
                            onDismiss()
                        }.onFailure { err ->
                            statusText = err.message ?: "Unable to export GIF"
                        }
                    }
                }
            ) {
                Icon(Icons.Rounded.GifBox, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isExporting) "Encoding..." else "Export GIF", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !isExporting, onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
