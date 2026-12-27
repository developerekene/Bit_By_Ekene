package com.devekene.bit

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.data.preferences.BitPreferences
import com.devekene.bit.data.repository.MediaRepository
import com.devekene.bit.media.UrlParser
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.ConversionStatus
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.VideoResolution
import com.devekene.bit.service.MediaConversionService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devekene.bit.data.preferences.BitUserPreferences
import com.devekene.bit.ui.theme.BitTheme
import com.devekene.bit.util.FilenameTemplateFormatter
import com.devekene.bit.util.HapticUtils
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Translucent Share-sheet overlay allowing users to convert shared URLs in the background
 * without leaving the app they shared from.
 */
class ShareConvertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        val extracted = urlRegex.findAll(sharedText).map { it.value }.joinToString("\n").ifBlank { sharedText.trim() }
        val inspection = UrlParser.inspect(extracted, this)

        val prefsFlow = BitPreferences.getInstance(applicationContext).preferencesFlow

        setContent {
            val userPrefs by prefsFlow.collectAsStateWithLifecycle(initialValue = BitUserPreferences())
            BitTheme(
                themeMode = userPrefs.themeMode,
                accentPalette = userPrefs.accentPalette
            ) {
                ShareOverlaySheet(
                    rawLink = extracted,
                    suggestedTitle = inspection.suggestedTitle.ifBlank { "bit_media" },
                    isValid = inspection.isValid,
                    onDismiss = { finish() },
                    onOpenFullStudio = {
                        val fullIntent = Intent(this, MainActivity::class.java).apply {
                            putExtra(MainActivity.EXTRA_PREFILL_TEXT, extracted)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(fullIntent)
                        finish()
                    },
                    onQuickConvert = { format, resolution, audioQuality ->
                        enqueueFromOverlay(extracted, format, resolution, audioQuality)
                    }
                )
            }
        }
    }

    private fun enqueueFromOverlay(
        rawLink: String,
        format: MediaFormatType,
        resolution: VideoResolution,
        audioQuality: AudioQuality
    ) {
        val validItems = UrlParser.parseBatch(rawLink, this).filter { it.isValid }
        if (validItems.isEmpty()) {
            Toast.makeText(this, "No valid media link found.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        lifecycleScope.launch {
            val repo = MediaRepository.getInstance(applicationContext)
            val prefs = BitPreferences.getInstance(applicationContext).getSnapshot()
            val qualityLabel = if (format == MediaFormatType.MP4) resolution.shortLabel else audioQuality.label
            val now = System.currentTimeMillis()

            val tasks = validItems.mapIndexed { idx, item ->
                val formattedName = FilenameTemplateFormatter.format(
                    template = prefs.filenameTemplate,
                    title = item.suggestedTitle,
                    artist = "",
                    quality = qualityLabel,
                    format = format,
                    folder = prefs.selectedSubfolder
                )
                MediaTaskEntity(
                    id = UUID.randomUUID().toString(),
                    sourceUrl = item.normalizedUrl,
                    fileName = formattedName,
                    format = format.name,
                    qualityLabel = qualityLabel,
                    targetHeight = resolution.heightPx,
                    targetBitrateKbps = audioQuality.bitrateKbps,
                    status = ConversionStatus.QUEUED.name,
                    progress = 0.02f,
                    stageLabel = "Queued from Share sheet...",
                    subfolder = prefs.selectedSubfolder,
                    queueOrder = now + idx
                )
            }

            repo.upsertTasks(tasks)
            MediaConversionService.startQueue(applicationContext)
            if (prefs.hapticFeedbackEnabled) {
                HapticUtils.triggerSuccessHaptic(applicationContext)
            }
            Toast.makeText(
                applicationContext,
                "bit: Converting ${tasks.first().fileName}.${format.extension} in background",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareOverlaySheet(
    rawLink: String,
    suggestedTitle: String,
    isValid: Boolean,
    onDismiss: () -> Unit,
    onOpenFullStudio: () -> Unit,
    onQuickConvert: (MediaFormatType, VideoResolution, AudioQuality) -> Unit
) {
    var format by remember { mutableStateOf(MediaFormatType.MP3) }
    var resolution by remember { mutableStateOf(VideoResolution.P720) }
    var audioQuality by remember { mutableStateOf(AudioQuality.KBPS_192) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(34.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "b",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Quick Convert with bit",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = suggestedTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close quick convert"
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = rawLink.ifBlank { "No URL shared" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = format == MediaFormatType.MP3,
                        onClick = { format = MediaFormatType.MP3 },
                        label = { Text("Audio (MP3)") },
                        leadingIcon = {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                    FilterChip(
                        selected = format == MediaFormatType.MP4,
                        onClick = { format = MediaFormatType.MP4 },
                        label = { Text("Video (MP4)") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (format == MediaFormatType.MP4) {
                        VideoResolution.entries.forEach { res ->
                            FilterChip(
                                selected = resolution == res,
                                onClick = { resolution = res },
                                label = { Text(res.shortLabel) },
                                shape = CircleShape
                            )
                        }
                    } else {
                        AudioQuality.entries.forEach { q ->
                            FilterChip(
                                selected = audioQuality == q,
                                onClick = { audioQuality = q },
                                label = { Text(q.label) },
                                shape = CircleShape
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenFullStudio,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Studio")
                    }

                    Button(
                        onClick = { onQuickConvert(format, resolution, audioQuality) },
                        enabled = isValid,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Convert Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
