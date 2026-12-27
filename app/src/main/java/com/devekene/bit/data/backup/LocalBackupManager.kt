package com.devekene.bit.data.backup

import android.content.Context
import android.net.Uri
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.data.local.PlaylistEntity
import com.devekene.bit.data.local.PlaylistTrackEntity
import com.devekene.bit.data.preferences.BitPreferences
import com.devekene.bit.data.repository.MediaRepository
import com.devekene.bit.model.AppAccentPalette
import com.devekene.bit.model.AppThemeMode
import com.devekene.bit.model.ConversionPreset
import com.devekene.bit.util.FilenameTemplateFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

@Serializable
data class BackupHistoryEntry(
    val id: String,
    val sourceUrl: String,
    val fileName: String,
    val format: String,
    val qualityLabel: String,
    val targetHeight: Int = 720,
    val targetBitrateKbps: Int = 192,
    val status: String,
    val displayLocation: String? = null,
    val subfolder: String = "",
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val id3Title: String? = null,
    val id3Artist: String? = null,
    val id3Album: String? = null,
    val eqPreset: String = "FLAT",
    val createdAt: Long = 0L,
    val completedAt: Long? = null
)

@Serializable
data class BitBackupPayload(
    val schemaVersion: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersionName: String = "2.0",
    val themeMode: String = AppThemeMode.LIGHT.name,
    val accentPalette: String = AppAccentPalette.PURPLE.name,
    val filenameTemplate: String = FilenameTemplateFormatter.DEFAULT_TEMPLATE,
    val wifiOnlyMode: Boolean = false,
    val autoRetryEnabled: Boolean = true,
    val chargingOnlyMode: Boolean = false,
    val scheduledQuietWindow: Boolean = false,
    val quietStartHour: Int = 23,
    val smartClipboardBanner: Boolean = true,
    val batteryFriendlyMode: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val savedFolders: List<String> = emptyList(),
    val customPresets: List<ConversionPreset> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistTracks: List<PlaylistTrackEntity> = emptyList(),
    val history: List<BackupHistoryEntry> = emptyList()
)

data class BackupRestoreSummary(
    val presetsRestored: Int,
    val playlistsRestored: Int,
    val historyRestored: Int,
    val foldersRestored: Int
)

/**
 * 100% local portable JSON backup & restore using Android Storage Access Framework (SAF).
 */
object LocalBackupManager {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToUri(context: Context, destinationUri: Uri): BackupRestoreSummary =
        withContext(Dispatchers.IO) {
            val prefs = BitPreferences.getInstance(context).getSnapshot()
            val repo = MediaRepository.getInstance(context)
            val tasks = repo.getAllTasksOnce().filterNot { it.isPrivate }
            val (playlists, tracks) = repo.getAllPlaylistsOnce()

            val payload = BitBackupPayload(
                themeMode = prefs.themeMode.name,
                accentPalette = prefs.accentPalette.name,
                filenameTemplate = prefs.filenameTemplate,
                wifiOnlyMode = prefs.wifiOnlyMode,
                autoRetryEnabled = prefs.autoRetryEnabled,
                chargingOnlyMode = prefs.chargingOnlyMode,
                scheduledQuietWindow = prefs.scheduledQuietWindow,
                quietStartHour = prefs.quietStartHour,
                smartClipboardBanner = prefs.smartClipboardBanner,
                batteryFriendlyMode = prefs.batteryFriendlyMode,
                hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
                savedFolders = prefs.savedFolders,
                customPresets = prefs.customPresets,
                playlists = playlists,
                playlistTracks = tracks,
                history = tasks.map { it.toBackupEntry() }
            )

            val rawJson = serializePayload(payload)
            context.contentResolver.openOutputStream(destinationUri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                writer.write(rawJson)
                writer.flush()
            } ?: throw IOException("Unable to open destination file for local backup.")

            BackupRestoreSummary(
                presetsRestored = payload.customPresets.size,
                playlistsRestored = payload.playlists.size,
                historyRestored = payload.history.size,
                foldersRestored = payload.savedFolders.size
            )
        }

    suspend fun importFromUri(context: Context, sourceUri: Uri): BackupRestoreSummary =
        withContext(Dispatchers.IO) {
            val rawJson = context.contentResolver.openInputStream(sourceUri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: throw IOException("Unable to read selected backup file.")

            val payload = deserializePayload(rawJson)
            val prefs = BitPreferences.getInstance(context)
            val repo = MediaRepository.getInstance(context)

            prefs.restoreFromBackup(
                savedFolders = payload.savedFolders,
                customPresets = payload.customPresets,
                filenameTemplate = payload.filenameTemplate,
                themeMode = AppThemeMode.fromString(payload.themeMode),
                accentPalette = AppAccentPalette.fromString(payload.accentPalette),
                wifiOnlyMode = payload.wifiOnlyMode,
                autoRetryEnabled = payload.autoRetryEnabled,
                chargingOnlyMode = payload.chargingOnlyMode,
                scheduledQuietWindow = payload.scheduledQuietWindow,
                quietStartHour = payload.quietStartHour,
                smartClipboardBanner = payload.smartClipboardBanner,
                batteryFriendlyMode = payload.batteryFriendlyMode,
                hapticFeedbackEnabled = payload.hapticFeedbackEnabled
            )

            val restoredTasks = payload.history.map { entry ->
                MediaTaskEntity(
                    id = entry.id,
                    sourceUrl = entry.sourceUrl,
                    fileName = entry.fileName,
                    format = entry.format,
                    qualityLabel = entry.qualityLabel,
                    targetHeight = entry.targetHeight,
                    targetBitrateKbps = entry.targetBitrateKbps,
                    status = entry.status,
                    progress = if (entry.status == "COMPLETED") 1f else 0f,
                    stageLabel = entry.displayLocation?.let { "Restored from backup ($it)" } ?: "Restored from backup",
                    displayLocation = entry.displayLocation,
                    subfolder = entry.subfolder,
                    fileSizeBytes = entry.fileSizeBytes,
                    durationMs = entry.durationMs,
                    id3Title = entry.id3Title,
                    id3Artist = entry.id3Artist,
                    id3Album = entry.id3Album,
                    eqPreset = entry.eqPreset,
                    createdAt = entry.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    completedAt = entry.completedAt
                )
            }

            repo.restorePlaylistsAndHistory(
                playlists = payload.playlists,
                tracks = payload.playlistTracks,
                tasks = restoredTasks
            )

            BackupRestoreSummary(
                presetsRestored = payload.customPresets.size,
                playlistsRestored = payload.playlists.size,
                historyRestored = restoredTasks.size,
                foldersRestored = payload.savedFolders.size
            )
        }

    fun serializePayload(payload: BitBackupPayload): String = json.encodeToString(payload)

    fun deserializePayload(rawJson: String): BitBackupPayload = json.decodeFromString(rawJson)

    private fun MediaTaskEntity.toBackupEntry(): BackupHistoryEntry = BackupHistoryEntry(
        id = id,
        sourceUrl = sourceUrl,
        fileName = fileName,
        format = format,
        qualityLabel = qualityLabel,
        targetHeight = targetHeight,
        targetBitrateKbps = targetBitrateKbps,
        status = status,
        displayLocation = displayLocation,
        subfolder = subfolder,
        fileSizeBytes = fileSizeBytes,
        durationMs = durationMs,
        id3Title = id3Title,
        id3Artist = id3Artist,
        id3Album = id3Album,
        eqPreset = eqPreset,
        createdAt = createdAt,
        completedAt = completedAt
    )
}
