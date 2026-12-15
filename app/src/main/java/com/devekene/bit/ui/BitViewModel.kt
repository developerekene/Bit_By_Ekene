package com.devekene.bit.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.data.preferences.BitPreferences
import com.devekene.bit.data.preferences.BitUserPreferences
import com.devekene.bit.data.repository.MediaRepository
import com.devekene.bit.media.MediaInspector
import com.devekene.bit.media.UrlParser
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.ConversionStatus
import com.devekene.bit.model.DownloadsSortOrder
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.MediaPreviewInfo
import com.devekene.bit.model.Mp3TagConfig
import com.devekene.bit.model.StorageStats
import com.devekene.bit.model.TrimConfig
import com.devekene.bit.model.UrlInspectionResult
import com.devekene.bit.model.VideoResolution
import com.devekene.bit.service.MediaConversionService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class DownloadsFilter(val label: String) {
    ALL("All"),
    MP3("MP3 Audio"),
    MP4("MP4 Video")
}

data class ConvertComposerState(
    val urlInput: String = "",
    val customFileName: String = "",
    val selectedFormat: MediaFormatType = MediaFormatType.MP4,
    val selectedResolution: VideoResolution = VideoResolution.P720,
    val selectedAudioQuality: AudioQuality = AudioQuality.KBPS_192,
    val inspection: UrlInspectionResult = UrlParser.inspect(""),
    val batchInspections: List<UrlInspectionResult> = emptyList(),
    val preview: MediaPreviewInfo? = null,
    val trimConfig: TrimConfig = TrimConfig(),
    val mp3TagConfig: Mp3TagConfig = Mp3TagConfig(),
    val inlineMessage: String? = null
) {
    val validBatchCount: Int
        get() = batchInspections.count { it.isValid }

    val isBatchMode: Boolean
        get() = validBatchCount > 1

    val effectiveDurationMs: Long
        get() {
            val base = preview?.durationMs ?: 0L
            return if (trimConfig.enabled && trimConfig.endMs > trimConfig.startMs) {
                trimConfig.endMs - trimConfig.startMs
            } else {
                base
            }
        }
}

data class DownloadsQueryState(
    val filter: DownloadsFilter = DownloadsFilter.ALL,
    val sortOrder: DownloadsSortOrder = DownloadsSortOrder.DATE_DESC,
    val searchQuery: String = "",
    val folderFilter: String? = null
)

data class BitUiState(
    val composer: ConvertComposerState = ConvertComposerState(),
    val preferences: BitUserPreferences = BitUserPreferences(),
    val downloadsQuery: DownloadsQueryState = DownloadsQueryState(),
    val activeTasks: List<MediaTaskEntity> = emptyList(),
    val historyTasks: List<MediaTaskEntity> = emptyList(),
    val storageStats: StorageStats = StorageStats(),
    val availableDownloadFolders: List<String> = emptyList(),
    val totalCompletedCount: Int = 0,
    val playingTask: MediaTaskEntity? = null
)

class BitViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = MediaRepository.getInstance(appContext)
    private val preferences = BitPreferences.getInstance(appContext)
    private val inspector = MediaInspector(appContext)

    private val composerState = MutableStateFlow(ConvertComposerState())
    private val downloadsQueryState = MutableStateFlow(DownloadsQueryState())
    private val playingTaskState = MutableStateFlow<MediaTaskEntity?>(null)

    private var previewJob: Job? = null

    val uiState: StateFlow<BitUiState> = combine(
        composerState,
        preferences.preferencesFlow,
        downloadsQueryState,
        repository.allTasks,
        playingTaskState
    ) { composer, userPrefs, query, allTasks, playingTask ->
        val active = allTasks
            .filter { it.statusEnum.isActive }
            .sortedWith(
                compareByDescending<MediaTaskEntity> { it.statusEnum.isRunning }
                    .thenBy { it.queueOrder }
                    .thenBy { it.createdAt }
            )

        val nonActive = allTasks.filterNot { it.statusEnum.isActive }
        val completed = nonActive.filter { it.statusEnum == ConversionStatus.COMPLETED }

        val mp3Completed = completed.filter { it.formatType == MediaFormatType.MP3 }
        val mp4Completed = completed.filter { it.formatType == MediaFormatType.MP4 }
        val storageStats = StorageStats(
            totalBytes = completed.sumOf { it.fileSizeBytes },
            mp3Bytes = mp3Completed.sumOf { it.fileSizeBytes },
            mp4Bytes = mp4Completed.sumOf { it.fileSizeBytes },
            mp3Count = mp3Completed.size,
            mp4Count = mp4Completed.size
        )

        val discoveredFolders = completed
            .map { it.subfolder }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val filtered = nonActive
            .filter { task ->
                when (query.filter) {
                    DownloadsFilter.ALL -> true
                    DownloadsFilter.MP3 -> task.formatType == MediaFormatType.MP3
                    DownloadsFilter.MP4 -> task.formatType == MediaFormatType.MP4
                }
            }
            .filter { task ->
                val folderFilter = query.folderFilter
                when {
                    folderFilter == null -> true
                    folderFilter.isEmpty() -> task.subfolder.isBlank()
                    else -> task.subfolder.equals(folderFilter, ignoreCase = true)
                }
            }
            .filter { task ->
                val q = query.searchQuery.trim()
                if (q.isBlank()) true
                else {
                    task.fileName.contains(q, ignoreCase = true) ||
                        (task.id3Title?.contains(q, ignoreCase = true) == true) ||
                        (task.id3Artist?.contains(q, ignoreCase = true) == true) ||
                        task.subfolder.contains(q, ignoreCase = true) ||
                        task.qualityLabel.contains(q, ignoreCase = true)
                }
            }

        val sortedHistory = when (query.sortOrder) {
            DownloadsSortOrder.DATE_DESC -> filtered.sortedByDescending { it.completedAt ?: it.createdAt }
            DownloadsSortOrder.SIZE_DESC -> filtered.sortedByDescending { it.fileSizeBytes }
            DownloadsSortOrder.NAME_ASC -> filtered.sortedBy { it.fileName.lowercase() }
        }

        BitUiState(
            composer = composer,
            preferences = userPrefs,
            downloadsQuery = query,
            activeTasks = active,
            historyTasks = sortedHistory,
            storageStats = storageStats,
            availableDownloadFolders = discoveredFolders,
            totalCompletedCount = completed.size,
            playingTask = playingTask
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BitUiState()
    )

    fun onUrlChanged(newUrl: String) {
        val batch = UrlParser.parseBatch(newUrl, appContext)
        val primary = batch.firstOrNull { it.isValid } ?: UrlParser.inspect(newUrl, appContext)

        composerState.update { current ->
            val nextFileName = if (current.customFileName.isBlank() ||
                current.customFileName == current.inspection.suggestedTitle
            ) {
                primary.suggestedTitle
            } else {
                current.customFileName
            }
            current.copy(
                urlInput = newUrl,
                customFileName = nextFileName,
                inspection = primary,
                batchInspections = batch,
                trimConfig = if (primary.normalizedUrl != current.inspection.normalizedUrl) {
                    TrimConfig()
                } else {
                    current.trimConfig
                },
                preview = if (!primary.isValid || batch.count { it.isValid } > 1) null else current.preview,
                inlineMessage = null
            )
        }

        triggerPreviewProbe(primary, batch.count { it.isValid })
    }

    private fun triggerPreviewProbe(primary: UrlInspectionResult, validCount: Int) {
        previewJob?.cancel()
        if (!primary.isValid || validCount != 1) {
            composerState.update { it.copy(preview = null) }
            return
        }

        val targetUrl = primary.normalizedUrl
        previewJob = viewModelScope.launch {
            composerState.update {
                it.copy(preview = MediaPreviewInfo(sourceUrl = targetUrl, isLoading = true))
            }
            delay(300L)
            val info = inspector.inspectMedia(targetUrl)
            composerState.update { current ->
                if (current.inspection.normalizedUrl != targetUrl) return@update current
                val updatedTags = current.mp3TagConfig.copy(
                    title = current.mp3TagConfig.title.ifBlank { info.embeddedTitle.orEmpty() },
                    artist = current.mp3TagConfig.artist.ifBlank { info.embeddedArtist.orEmpty() },
                    album = current.mp3TagConfig.album.ifBlank { info.embeddedAlbum.orEmpty() }
                )
                val updatedTrim = if (info.durationMs > 0L && current.trimConfig.endMs == 0L) {
                    current.trimConfig.copy(startMs = 0L, endMs = info.durationMs)
                } else {
                    current.trimConfig
                }
                current.copy(
                    preview = info,
                    mp3TagConfig = updatedTags,
                    trimConfig = updatedTrim
                )
            }
        }
    }

    fun onFileNameChanged(name: String) {
        composerState.update { it.copy(customFileName = name, inlineMessage = null) }
    }

    fun onFormatSelected(format: MediaFormatType) {
        composerState.update { it.copy(selectedFormat = format, inlineMessage = null) }
    }

    fun onResolutionSelected(resolution: VideoResolution) {
        composerState.update { it.copy(selectedResolution = resolution, inlineMessage = null) }
    }

    fun onAudioQualitySelected(quality: AudioQuality) {
        composerState.update { it.copy(selectedAudioQuality = quality, inlineMessage = null) }
    }

    fun onTrimToggled(enabled: Boolean) {
        composerState.update { current ->
            val maxDur = current.preview?.durationMs ?: 0L
            val nextEnd = if (current.trimConfig.endMs > 0L) current.trimConfig.endMs else maxDur
            current.copy(
                trimConfig = current.trimConfig.copy(
                    enabled = enabled,
                    endMs = nextEnd
                )
            )
        }
    }

    fun onTrimRangeChanged(startMs: Long, endMs: Long) {
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart)
        composerState.update {
            it.copy(
                trimConfig = it.trimConfig.copy(
                    enabled = true,
                    startMs = safeStart,
                    endMs = safeEnd
                )
            )
        }
    }

    fun onMp3TagChanged(transform: (Mp3TagConfig) -> Mp3TagConfig) {
        composerState.update { it.copy(mp3TagConfig = transform(it.mp3TagConfig)) }
    }

    fun onSubfolderSelected(folder: String) {
        viewModelScope.launch {
            preferences.setSelectedSubfolder(folder)
        }
    }

    fun onAddCustomFolder(folder: String) {
        viewModelScope.launch {
            preferences.addCustomFolder(folder)
        }
    }

    fun onBatteryFriendlyToggled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setBatteryFriendlyMode(enabled)
        }
    }

    fun onHapticsToggled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setHapticFeedbackEnabled(enabled)
        }
    }

    fun onFilterSelected(filter: DownloadsFilter) {
        downloadsQueryState.update { it.copy(filter = filter) }
    }

    fun onSortOrderSelected(sortOrder: DownloadsSortOrder) {
        downloadsQueryState.update { it.copy(sortOrder = sortOrder) }
    }

    fun onSearchQueryChanged(query: String) {
        downloadsQueryState.update { it.copy(searchQuery = query) }
    }

    fun onFolderFilterSelected(folder: String?) {
        downloadsQueryState.update { it.copy(folderFilter = folder) }
    }

    fun openBuiltInPlayer(task: MediaTaskEntity) {
        playingTaskState.value = task
    }

    fun closeBuiltInPlayer() {
        playingTaskState.value = null
    }

    fun clearUrl() {
        previewJob?.cancel()
        composerState.update {
            it.copy(
                urlInput = "",
                customFileName = "",
                inspection = UrlParser.inspect(""),
                batchInspections = emptyList(),
                preview = null,
                trimConfig = TrimConfig(),
                mp3TagConfig = Mp3TagConfig(),
                inlineMessage = null
            )
        }
    }

    fun pasteFromClipboard(): Boolean {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()?.trim()
        return if (!clipText.isNullOrBlank()) {
            onUrlChanged(clipText)
            true
        } else {
            composerState.update { it.copy(inlineMessage = "Clipboard is empty — paste or type a link.") }
            false
        }
    }

    fun onLocalFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        uris.forEach { uri ->
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        onUrlChanged(uris.joinToString("\n") { it.toString() })
    }

    fun handleSharedText(sharedText: String?) {
        if (sharedText.isNullOrBlank()) return
        val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        val matches = urlRegex.findAll(sharedText).map { it.value }.toList()
        val extracted = if (matches.isNotEmpty()) matches.joinToString("\n") else sharedText.trim()
        onUrlChanged(extracted)
    }

    fun startConversion() {
        val snapshot = composerState.value
        val validItems = UrlParser.parseBatch(snapshot.urlInput, appContext).filter { it.isValid }
        if (validItems.isEmpty()) {
            composerState.update {
                it.copy(inlineMessage = "Enter at least one valid media URL or pick local files.")
            }
            return
        }

        val selectedFolder = uiState.value.preferences.selectedSubfolder
        val qualityLabel = when (snapshot.selectedFormat) {
            MediaFormatType.MP4 -> snapshot.selectedResolution.shortLabel
            MediaFormatType.MP3 -> snapshot.selectedAudioQuality.label
        }

        val now = System.currentTimeMillis()
        val isSingle = validItems.size == 1
        val trimStart = if (isSingle && snapshot.trimConfig.enabled) snapshot.trimConfig.startMs else 0L
        val trimEnd = if (isSingle && snapshot.trimConfig.enabled) snapshot.trimConfig.endMs else 0L

        val tasks = validItems.mapIndexed { index, item ->
            val resolvedName = if (isSingle) {
                UrlParser.sanitizeFileBaseName(snapshot.customFileName.ifBlank { item.suggestedTitle })
            } else {
                UrlParser.sanitizeFileBaseName(item.suggestedTitle)
            }

            MediaTaskEntity(
                id = UUID.randomUUID().toString(),
                sourceUrl = item.normalizedUrl,
                fileName = resolvedName,
                format = snapshot.selectedFormat.name,
                qualityLabel = qualityLabel,
                targetHeight = snapshot.selectedResolution.heightPx,
                targetBitrateKbps = snapshot.selectedAudioQuality.bitrateKbps,
                status = ConversionStatus.QUEUED.name,
                progress = 0.02f,
                stageLabel = "Queued for background conversion...",
                subfolder = selectedFolder,
                trimStartMs = trimStart,
                trimEndMs = trimEnd,
                id3Title = if (snapshot.selectedFormat == MediaFormatType.MP3 && isSingle) {
                    snapshot.mp3TagConfig.title.takeIf { it.isNotBlank() }
                } else null,
                id3Artist = if (snapshot.selectedFormat == MediaFormatType.MP3) {
                    snapshot.mp3TagConfig.artist.takeIf { it.isNotBlank() }
                } else null,
                id3Album = if (snapshot.selectedFormat == MediaFormatType.MP3) {
                    snapshot.mp3TagConfig.album.takeIf { it.isNotBlank() }
                } else null,
                coverArtUri = if (snapshot.selectedFormat == MediaFormatType.MP3) {
                    snapshot.mp3TagConfig.coverArtUri
                } else null,
                normalizeAudio = snapshot.selectedFormat == MediaFormatType.MP3 && snapshot.mp3TagConfig.normalizeAudio,
                fadeInOut = snapshot.selectedFormat == MediaFormatType.MP3 && snapshot.mp3TagConfig.fadeInOut,
                thumbnailPath = if (isSingle) snapshot.preview?.thumbnailPath else null,
                queueOrder = now + index
            )
        }

        viewModelScope.launch {
            repository.upsertTasks(tasks)
            MediaConversionService.startQueue(appContext)
            previewJob?.cancel()
            val summary = if (tasks.size == 1) {
                "Queued ${tasks.first().fileName}.${snapshot.selectedFormat.extension} ($qualityLabel)"
            } else {
                "Queued ${tasks.size} items as ${snapshot.selectedFormat.shortLabel} ($qualityLabel)"
            }
            composerState.update {
                it.copy(
                    urlInput = "",
                    customFileName = "",
                    inspection = UrlParser.inspect(""),
                    batchInspections = emptyList(),
                    preview = null,
                    trimConfig = TrimConfig(),
                    inlineMessage = summary
                )
            }
        }
    }

    fun pauseTask(taskId: String) = MediaConversionService.pauseTask(appContext, taskId)

    fun resumeTask(taskId: String) = MediaConversionService.resumeTask(appContext, taskId)

    fun pauseAll() = MediaConversionService.pauseAll(appContext)

    fun resumeAll() = MediaConversionService.resumeAll(appContext)

    fun moveTaskUp(task: MediaTaskEntity) {
        val active = uiState.value.activeTasks.filterNot { it.statusEnum.isRunning }
        val idx = active.indexOfFirst { it.id == task.id }
        if (idx > 0) {
            val prev = active[idx - 1]
            viewModelScope.launch { repository.swapQueueOrder(task, prev) }
        }
    }

    fun moveTaskDown(task: MediaTaskEntity) {
        val active = uiState.value.activeTasks.filterNot { it.statusEnum.isRunning }
        val idx = active.indexOfFirst { it.id == task.id }
        if (idx >= 0 && idx < active.lastIndex) {
            val next = active[idx + 1]
            viewModelScope.launch { repository.swapQueueOrder(task, next) }
        }
    }

    fun cancelTask(taskId: String) = MediaConversionService.cancelTask(appContext, taskId)

    fun retryTask(task: MediaTaskEntity) {
        viewModelScope.launch {
            val resetTask = task.copy(
                status = ConversionStatus.QUEUED.name,
                progress = 0.02f,
                stageLabel = "Retrying conversion...",
                queueOrder = System.currentTimeMillis(),
                errorMessage = null
            )
            repository.upsertTask(resetTask)
            MediaConversionService.startQueue(appContext)
        }
    }

    fun deleteTask(task: MediaTaskEntity) {
        viewModelScope.launch {
            if (playingTaskState.value?.id == task.id) {
                playingTaskState.value = null
            }
            repository.deleteTask(task)
        }
    }

    fun clearFailedTasks() {
        viewModelScope.launch {
            repository.clearFailedTasks()
        }
    }

    fun dismissInlineMessage() {
        composerState.update { it.copy(inlineMessage = null) }
    }
}
