package com.devekene.bit.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.devekene.bit.data.backup.LocalBackupManager
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.data.local.PlaylistSummary
import com.devekene.bit.data.preferences.BitPreferences
import com.devekene.bit.data.preferences.BitUserPreferences
import com.devekene.bit.data.repository.MediaRepository
import com.devekene.bit.media.AudioMerger
import com.devekene.bit.media.BitPlaybackManager
import com.devekene.bit.media.GifAndFrameExporter
import com.devekene.bit.media.MediaInspector
import com.devekene.bit.media.MediaStoreStorage
import com.devekene.bit.media.PlaybackUiState
import com.devekene.bit.media.SavedMediaLocation
import com.devekene.bit.media.UrlParser
import com.devekene.bit.media.ZipArchiver
import com.devekene.bit.model.AppAccentPalette
import com.devekene.bit.model.AppThemeMode
import com.devekene.bit.model.AudioMergeTransition
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.ConversionPreset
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
import com.devekene.bit.service.QueueScheduler
import com.devekene.bit.util.BitCacheCleaner
import com.devekene.bit.util.FilenameTemplateFormatter
import com.devekene.bit.util.NetworkUtils
import com.devekene.bit.widget.BitQuickWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class DownloadsFilter(val label: String) {
    ALL("All"),
    MP3("MP3 Audio"),
    MP4("MP4 Video"),
    VAULT("Private Vault")
}

data class ConvertComposerState(
    val urlInput: String = "",
    val customFileName: String = "",
    val selectedFormat: MediaFormatType = MediaFormatType.MP4,
    val selectedResolution: VideoResolution = VideoResolution.P720,
    val selectedAudioQuality: AudioQuality = AudioQuality.KBPS_192,
    val activePresetId: String? = null,
    val inspection: UrlInspectionResult = UrlParser.inspect(""),
    val batchInspections: List<UrlInspectionResult> = emptyList(),
    val duplicateMatches: List<MediaTaskEntity> = emptyList(),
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
    val folderFilter: String? = null,
    val playlistFilterId: String? = null
)

data class WorkspaceOverlayState(
    val showPlayerSheet: Boolean = false,
    val inspectingTask: MediaTaskEntity? = null,
    val selectedTaskIds: Set<String> = emptySet(),
    val vaultUnlocked: Boolean = false,
    val showSettings: Boolean = false,
    val showVoiceRecorder: Boolean = false,
    val showAudioMerger: Boolean = false,
    val mergerInitialIds: List<String> = emptyList(),
    val gifStudioTarget: Pair<MediaTaskEntity, Long>? = null,
    val playlistPickerTaskIds: List<String>? = null,
    val clipboardSuggestion: UrlInspectionResult? = null,
    val forceShowOnboarding: Boolean = false,
    val tempCacheBytes: Long = 0L,
    val bannerMessage: String? = null
)

data class BitUiState(
    val composer: ConvertComposerState = ConvertComposerState(),
    val preferences: BitUserPreferences = BitUserPreferences(),
    val downloadsQuery: DownloadsQueryState = DownloadsQueryState(),
    val activeTasks: List<MediaTaskEntity> = emptyList(),
    val historyTasks: List<MediaTaskEntity> = emptyList(),
    val allCompletedAudioTasks: List<MediaTaskEntity> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val playbackState: PlaybackUiState = PlaybackUiState(),
    val storageStats: StorageStats = StorageStats(),
    val availableDownloadFolders: List<String> = emptyList(),
    val totalCompletedCount: Int = 0,
    val showPlayerSheet: Boolean = false,
    val inspectingTask: MediaTaskEntity? = null,
    val selectedTaskIds: Set<String> = emptySet(),
    val vaultUnlocked: Boolean = false,
    val showSettings: Boolean = false,
    val showVoiceRecorder: Boolean = false,
    val showAudioMerger: Boolean = false,
    val mergerInitialIds: List<String> = emptyList(),
    val gifStudioTarget: Pair<MediaTaskEntity, Long>? = null,
    val playlistPickerTaskIds: List<String>? = null,
    val clipboardSuggestion: UrlInspectionResult? = null,
    val forceShowOnboarding: Boolean = false,
    val bannerMessage: String? = null
) {
    val isSelectionMode: Boolean get() = selectedTaskIds.isNotEmpty()
    val playingTask: MediaTaskEntity? get() = if (showPlayerSheet) playbackState.currentTask else null
}

class BitViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = MediaRepository.getInstance(appContext)
    private val preferences = BitPreferences.getInstance(appContext)
    private val inspector = MediaInspector(appContext)

    private val composerState = MutableStateFlow(ConvertComposerState())
    private val downloadsQueryState = MutableStateFlow(DownloadsQueryState())
    private val overlayState = MutableStateFlow(WorkspaceOverlayState())

    private var previewJob: Job? = null
    private var duplicateCheckJob: Job? = null
    private var lastDismissedClipboardUrl: String? = null

    init {
        refreshCacheSize()
    }

    private val coreDataFlow = combine(
        composerState,
        preferences.preferencesFlow,
        downloadsQueryState,
        repository.allTasks,
        overlayState
    ) { composer, userPrefs, query, allTasks, overlay ->
        CoreBundle(composer, userPrefs, query, allTasks, overlay)
    }

    val uiState: StateFlow<BitUiState> = combine(
        coreDataFlow,
        repository.playlists,
        BitPlaybackManager.state
    ) { bundle, playlists, playback ->
        val (composer, userPrefs, query, allTasks, overlay) = bundle

        val active = allTasks
            .filter { it.statusEnum.isActive }
            .sortedWith(
                compareByDescending<MediaTaskEntity> { it.statusEnum.isRunning }
                    .thenBy { it.queueOrder }
                    .thenBy { it.createdAt }
            )

        val nonActive = allTasks.filterNot { it.statusEnum.isActive }
        val completed = nonActive.filter { it.statusEnum == ConversionStatus.COMPLETED }
        val failedCount = nonActive.count {
            it.statusEnum == ConversionStatus.FAILED || it.statusEnum == ConversionStatus.CANCELLED
        }
        val privateCount = completed.count { it.isPrivate }

        val mp3Completed = completed.filter { it.formatType == MediaFormatType.MP3 }
        val mp4Completed = completed.filter { it.formatType == MediaFormatType.MP4 }
        val storageStats = StorageStats(
            totalBytes = completed.sumOf { it.fileSizeBytes },
            mp3Bytes = mp3Completed.sumOf { it.fileSizeBytes },
            mp4Bytes = mp4Completed.sumOf { it.fileSizeBytes },
            mp3Count = mp3Completed.size,
            mp4Count = mp4Completed.size,
            privateCount = privateCount,
            tempCacheBytes = overlay.tempCacheBytes,
            failedCount = failedCount
        )

        val discoveredFolders = completed
            .filterNot { it.isPrivate }
            .map { it.subfolder }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val activePlaylistTaskIds = query.playlistFilterId?.let { plId ->
            playlists.firstOrNull { it.playlist.id == plId }?.taskIds?.toSet()
        }

        val filtered = nonActive
            .filter { task ->
                when (query.filter) {
                    DownloadsFilter.VAULT -> task.isPrivate && overlay.vaultUnlocked
                    DownloadsFilter.ALL -> !task.isPrivate
                    DownloadsFilter.MP3 -> !task.isPrivate && task.formatType == MediaFormatType.MP3
                    DownloadsFilter.MP4 -> !task.isPrivate && task.formatType == MediaFormatType.MP4
                }
            }
            .filter { task ->
                if (activePlaylistTaskIds != null) {
                    task.id in activePlaylistTaskIds
                } else {
                    true
                }
            }
            .filter { task ->
                if (query.filter == DownloadsFilter.VAULT || activePlaylistTaskIds != null) return@filter true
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

        val validIds = sortedHistory.map { it.id }.toSet()
        val liveSelection = overlay.selectedTaskIds.intersect(validIds)

        BitUiState(
            composer = composer,
            preferences = userPrefs,
            downloadsQuery = query,
            activeTasks = active,
            historyTasks = sortedHistory,
            allCompletedAudioTasks = mp3Completed.filterNot { it.isPrivate },
            playlists = playlists,
            playbackState = playback,
            storageStats = storageStats,
            availableDownloadFolders = discoveredFolders,
            totalCompletedCount = completed.size,
            showPlayerSheet = overlay.showPlayerSheet,
            inspectingTask = overlay.inspectingTask,
            selectedTaskIds = liveSelection,
            vaultUnlocked = overlay.vaultUnlocked,
            showSettings = overlay.showSettings,
            showVoiceRecorder = overlay.showVoiceRecorder,
            showAudioMerger = overlay.showAudioMerger,
            mergerInitialIds = overlay.mergerInitialIds,
            gifStudioTarget = overlay.gifStudioTarget,
            playlistPickerTaskIds = overlay.playlistPickerTaskIds,
            clipboardSuggestion = overlay.clipboardSuggestion,
            forceShowOnboarding = overlay.forceShowOnboarding,
            bannerMessage = overlay.bannerMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BitUiState()
    )

    private data class CoreBundle(
        val composer: ConvertComposerState,
        val userPrefs: BitUserPreferences,
        val query: DownloadsQueryState,
        val allTasks: List<MediaTaskEntity>,
        val overlay: WorkspaceOverlayState
    )

    fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = BitCacheCleaner.calculateTempCacheBytes(appContext)
            overlayState.update { it.copy(tempCacheBytes = bytes) }
        }
    }

    // Smart Clipboard Banner (opt-in)
    fun checkClipboardForBanner() {
        if (!uiState.value.preferences.smartClipboardBanner) return
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val raw = runCatching {
            clipboard.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()?.trim()
        }.getOrNull() ?: return
        if (raw.isBlank()) return

        val inspected = UrlParser.inspect(raw, appContext)
        if (!inspected.isValid) return
        if (inspected.normalizedUrl == composerState.value.inspection.normalizedUrl) return
        if (inspected.normalizedUrl == lastDismissedClipboardUrl) return

        overlayState.update { it.copy(clipboardSuggestion = inspected) }
    }

    fun acceptClipboardBanner() {
        val suggestion = overlayState.value.clipboardSuggestion ?: return
        lastDismissedClipboardUrl = suggestion.normalizedUrl
        overlayState.update { it.copy(clipboardSuggestion = null) }
        onUrlChanged(suggestion.normalizedUrl)
        if (suggestion.detectedExtension?.lowercase() in listOf("mp3", "m4a", "wav", "ogg", "flac", "aac")) {
            onFormatSelected(MediaFormatType.MP3)
        }
    }

    fun dismissClipboardBanner() {
        lastDismissedClipboardUrl = overlayState.value.clipboardSuggestion?.normalizedUrl
        overlayState.update { it.copy(clipboardSuggestion = null) }
    }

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
                duplicateMatches = emptyList(),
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
        triggerDuplicateCheck(batch.filter { it.isValid }.map { it.normalizedUrl })
    }

    private fun triggerDuplicateCheck(validUrls: List<String>) {
        duplicateCheckJob?.cancel()
        if (validUrls.isEmpty()) return
        duplicateCheckJob = viewModelScope.launch {
            val matches = repository.findCompletedDuplicates(validUrls)
            composerState.update { it.copy(duplicateMatches = matches) }
        }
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

    fun applyPreset(preset: ConversionPreset) {
        composerState.update { current ->
            current.copy(
                selectedFormat = preset.formatType,
                selectedResolution = preset.videoResolution,
                selectedAudioQuality = preset.audioQuality,
                activePresetId = preset.id,
                mp3TagConfig = current.mp3TagConfig.copy(
                    normalizeAudio = preset.normalizeAudio,
                    fadeInOut = preset.fadeInOut,
                    trimSilence = preset.trimSilence,
                    tempoFactor = preset.tempoFactor,
                    pitchSemitones = preset.pitchSemitones,
                    eqPreset = preset.audioEqPreset
                ),
                inlineMessage = "Applied preset: ${preset.name}"
            )
        }
        viewModelScope.launch {
            preferences.setSelectedSubfolder(preset.subfolder)
        }
    }

    fun saveCurrentAsPreset(name: String) {
        val snap = composerState.value
        val folder = uiState.value.preferences.selectedSubfolder
        val subtitle = if (snap.selectedFormat == MediaFormatType.MP3) {
            buildList {
                add("MP3 ${snap.selectedAudioQuality.shortLabel}")
                if (snap.mp3TagConfig.trimSilence) add("Silence Trim")
                if (snap.mp3TagConfig.normalizeAudio) add("Norm")
                if (snap.mp3TagConfig.eqPreset.name != "FLAT") add(snap.mp3TagConfig.eqPreset.label)
            }.joinToString(" • ")
        } else {
            "MP4 ${snap.selectedResolution.shortLabel}" + if (folder.isNotBlank()) " • $folder" else ""
        }

        val preset = ConversionPreset(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name,
            subtitle = subtitle,
            format = snap.selectedFormat.name,
            videoHeight = snap.selectedResolution.heightPx,
            audioBitrateKbps = snap.selectedAudioQuality.bitrateKbps,
            subfolder = folder,
            normalizeAudio = snap.mp3TagConfig.normalizeAudio,
            fadeInOut = snap.mp3TagConfig.fadeInOut,
            trimSilence = snap.mp3TagConfig.trimSilence,
            tempoFactor = snap.mp3TagConfig.tempoFactor,
            pitchSemitones = snap.mp3TagConfig.pitchSemitones,
            eqPreset = snap.mp3TagConfig.eqPreset.name,
            isBuiltIn = false
        )
        viewModelScope.launch {
            preferences.saveCustomPreset(preset)
            composerState.update {
                it.copy(activePresetId = preset.id, inlineMessage = "Saved custom preset: ${preset.name}")
            }
        }
    }

    fun deleteCustomPreset(presetId: String) {
        viewModelScope.launch {
            preferences.deleteCustomPreset(presetId)
            composerState.update {
                if (it.activePresetId == presetId) it.copy(activePresetId = null) else it
            }
        }
    }

    fun onFileNameChanged(name: String) {
        composerState.update { it.copy(customFileName = name, inlineMessage = null) }
    }

    fun onFormatSelected(format: MediaFormatType) {
        composerState.update { it.copy(selectedFormat = format, activePresetId = null, inlineMessage = null) }
    }

    fun onResolutionSelected(resolution: VideoResolution) {
        composerState.update { it.copy(selectedResolution = resolution, activePresetId = null, inlineMessage = null) }
    }

    fun onAudioQualitySelected(quality: AudioQuality) {
        composerState.update { it.copy(selectedAudioQuality = quality, activePresetId = null, inlineMessage = null) }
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
        composerState.update { it.copy(mp3TagConfig = transform(it.mp3TagConfig), activePresetId = null) }
    }

    fun onSubfolderSelected(folder: String) {
        viewModelScope.launch { preferences.setSelectedSubfolder(folder) }
    }

    fun onAddCustomFolder(folder: String) {
        viewModelScope.launch { preferences.addCustomFolder(folder) }
    }

    fun onBatteryFriendlyToggled(enabled: Boolean) {
        viewModelScope.launch { preferences.setBatteryFriendlyMode(enabled) }
    }

    fun onHapticsToggled(enabled: Boolean) {
        viewModelScope.launch { preferences.setHapticFeedbackEnabled(enabled) }
    }

    fun onWifiOnlyToggled(enabled: Boolean) {
        viewModelScope.launch { preferences.setWifiOnlyMode(enabled) }
    }

    fun onAutoRetryToggled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoRetryEnabled(enabled) }
    }

    fun onChargingOnlyToggled(enabled: Boolean) {
        viewModelScope.launch { preferences.setChargingOnlyMode(enabled) }
    }

    fun onScheduledQuietWindowToggled(enabled: Boolean) {
        viewModelScope.launch { preferences.setScheduledQuietWindow(enabled) }
    }

    fun onQuietStartHourSelected(hour: Int) {
        viewModelScope.launch { preferences.setQuietStartHour(hour) }
    }

    fun onSmartClipboardToggled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setSmartClipboardBanner(enabled)
            if (!enabled) overlayState.update { it.copy(clipboardSuggestion = null) }
        }
    }

    fun onFilenameTemplateChanged(template: String) {
        viewModelScope.launch { preferences.setFilenameTemplate(template) }
    }

    fun onThemeSelected(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun onAccentPaletteSelected(palette: AppAccentPalette) {
        viewModelScope.launch { preferences.setAccentPalette(palette) }
    }

    fun onSetVaultPin(pin: String) {
        viewModelScope.launch {
            preferences.setVaultPin(pin)
            postBanner(if (pin.isBlank()) "Vault PIN cleared" else "Vault PIN saved locally")
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            preferences.setOnboardingCompleted(true)
            overlayState.update { it.copy(forceShowOnboarding = false) }
        }
    }

    fun replayOnboarding() {
        overlayState.update { it.copy(forceShowOnboarding = true) }
    }

    fun openSettings() {
        overlayState.update { it.copy(showSettings = true) }
    }

    fun closeSettings() {
        overlayState.update { it.copy(showSettings = false) }
    }

    // Voice Recorder Sheet
    fun openVoiceRecorder() {
        overlayState.update { it.copy(showVoiceRecorder = true) }
    }

    fun closeVoiceRecorder() {
        overlayState.update { it.copy(showVoiceRecorder = false) }
    }

    fun loadRecordedAudioInStudio(wavUri: Uri) {
        val defaultName = "voice_note_${(System.currentTimeMillis() / 1000L) % 10000L}"
        onUrlChanged(wavUri.toString())
        composerState.update {
            it.copy(
                customFileName = defaultName,
                selectedFormat = MediaFormatType.MP3,
                mp3TagConfig = it.mp3TagConfig.copy(
                    title = defaultName,
                    normalizeAudio = true,
                    trimSilence = true
                ),
                inlineMessage = "Voice recording loaded — adjust MP3 Studio & tap Convert"
            )
        }
    }

    fun convertRecordedAudioNow(wavUri: Uri) {
        loadRecordedAudioInStudio(wavUri)
        startConversion()
    }

    // Audio Merger Sheet
    fun openAudioMerger(initialIds: List<String> = emptyList()) {
        overlayState.update {
            it.copy(
                showAudioMerger = true,
                mergerInitialIds = initialIds
            )
        }
    }

    fun closeAudioMerger() {
        overlayState.update { it.copy(showAudioMerger = false, mergerInitialIds = emptyList()) }
    }

    suspend fun mergeAudioTasks(
        orderedTasks: List<MediaTaskEntity>,
        outputTitle: String,
        quality: AudioQuality,
        transition: AudioMergeTransition,
        onProgress: (Float, String) -> Unit
    ): Result<String> {
        return runCatching {
            val result = AudioMerger.mergeAudioTasks(
                context = appContext,
                tasks = orderedTasks,
                outputTitle = outputTitle,
                quality = quality,
                transition = transition,
                onProgress = onProgress
            )
            val entity = MediaTaskEntity(
                id = UUID.randomUUID().toString(),
                sourceUrl = result.savedLocation.uriString,
                fileName = result.outputFileName,
                format = MediaFormatType.MP3.name,
                qualityLabel = quality.label,
                targetHeight = 720,
                targetBitrateKbps = quality.bitrateKbps,
                status = ConversionStatus.COMPLETED.name,
                progress = 1f,
                stageLabel = "Merged ${orderedTasks.size} tracks locally",
                outputUri = result.savedLocation.uriString,
                displayLocation = result.savedLocation.displayLocation,
                subfolder = "Merged",
                fileSizeBytes = result.savedLocation.fileSizeBytes,
                durationMs = result.totalDurationMs,
                audioCodec = "MP3 (LAME)",
                sampleRateHz = 44_100,
                id3Title = outputTitle.ifBlank { result.outputFileName },
                id3Artist = "bit Audio Merger",
                completedAt = System.currentTimeMillis()
            )
            repository.upsertTask(entity)
            BitQuickWidgetProvider.updateAllWidgets(appContext)
            clearSelection()
            postBanner("Merged MP3 saved to ${result.savedLocation.displayLocation}")
            result.savedLocation.displayLocation
        }
    }

    // GIF Studio & Frame Snapshot
    fun openGifStudio(task: MediaTaskEntity, startMs: Long = 0L) {
        overlayState.update { it.copy(gifStudioTarget = task to startMs.coerceAtLeast(0L)) }
    }

    fun closeGifStudio() {
        overlayState.update { it.copy(gifStudioTarget = null) }
    }

    fun captureFrameSnapshot(
        task: MediaTaskEntity,
        positionMs: Long,
        onSaved: (SavedMediaLocation) -> Unit = {}
    ) {
        val uri = task.outputUri ?: return
        viewModelScope.launch {
            runCatching {
                GifAndFrameExporter.captureFrameSnapshot(
                    context = appContext,
                    videoUriString = uri,
                    positionMs = positionMs,
                    baseTitle = task.fileName
                )
            }.onSuccess { loc ->
                postBanner("Snapshot saved to ${loc.displayLocation}")
                onSaved(loc)
            }.onFailure { err ->
                postBanner(err.message ?: "Unable to capture frame snapshot")
            }
        }
    }

    suspend fun exportAnimatedGif(
        task: MediaTaskEntity,
        startMs: Long,
        durationMs: Long,
        fps: Int,
        widthPx: Int,
        onProgress: (Float, String) -> Unit
    ): Result<SavedMediaLocation> {
        val uri = task.outputUri ?: return Result.failure(IllegalStateException("Video URI missing"))
        return runCatching {
            val loc = GifAndFrameExporter.exportAnimatedGif(
                context = appContext,
                videoUriString = uri,
                startMs = startMs,
                clipDurationMs = durationMs,
                fps = fps,
                targetWidthPx = widthPx,
                baseTitle = task.fileName,
                onProgress = onProgress
            )
            postBanner("GIF saved to ${loc.displayLocation}")
            loc
        }
    }

    // Portable Local Backup (SAF JSON)
    fun exportLocalBackup(destinationUri: Uri) {
        viewModelScope.launch {
            runCatching {
                LocalBackupManager.exportToUri(appContext, destinationUri)
            }.onSuccess { summary ->
                postBanner("Backup exported (${summary.presetsRestored} presets, ${summary.playlistsRestored} playlists, ${summary.historyRestored} items)")
            }.onFailure { err ->
                postBanner(err.message ?: "Unable to export local backup")
            }
        }
    }

    fun importLocalBackup(sourceUri: Uri) {
        viewModelScope.launch {
            runCatching {
                LocalBackupManager.importFromUri(appContext, sourceUri)
            }.onSuccess { summary ->
                postBanner("Restored ${summary.presetsRestored} presets, ${summary.playlistsRestored} playlists & ${summary.historyRestored} history items")
            }.onFailure { err ->
                postBanner(err.message ?: "Invalid or unreadable backup file")
            }
        }
    }

    // Offline Playlists
    fun selectPlaylistFilter(playlistId: String?) {
        downloadsQueryState.update {
            it.copy(
                playlistFilterId = playlistId,
                folderFilter = if (playlistId != null) null else it.folderFilter
            )
        }
    }

    fun openPlaylistPickerForTasks(taskIds: List<String>) {
        if (taskIds.isEmpty()) return
        overlayState.update { it.copy(playlistPickerTaskIds = taskIds) }
    }

    fun closePlaylistPicker() {
        overlayState.update { it.copy(playlistPickerTaskIds = null) }
    }

    fun createPlaylist(name: String, initialTaskIds: List<String> = emptyList()) {
        viewModelScope.launch {
            val created = repository.createPlaylist(name, initialTaskIds)
            closePlaylistPicker()
            clearSelection()
            postBanner("Created playlist \"${created.name}\"")
        }
    }

    fun addTasksToPlaylist(playlistId: String, taskIds: List<String>) {
        viewModelScope.launch {
            repository.addTasksToPlaylist(playlistId, taskIds)
            closePlaylistPicker()
            clearSelection()
            postBanner("Added ${taskIds.size} item(s) to playlist")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            if (downloadsQueryState.value.playlistFilterId == playlistId) {
                downloadsQueryState.update { it.copy(playlistFilterId = null) }
            }
            repository.deletePlaylist(playlistId)
            postBanner("Playlist deleted")
        }
    }

    fun playPlaylist(playlistId: String) {
        val summary = uiState.value.playlists.firstOrNull { it.playlist.id == playlistId } ?: return
        val byId = uiState.value.historyTasks.associateBy { it.id }
        viewModelScope.launch {
            val allById = repository.getAllTasksOnce().associateBy { it.id }
            val ordered = summary.taskIds.mapNotNull { id -> byId[id] ?: allById[id] }
                .filter { it.statusEnum == ConversionStatus.COMPLETED && !it.outputUri.isNullOrBlank() }
            if (ordered.isEmpty()) {
                postBanner("No playable files in \"${summary.playlist.name}\" yet")
                return@launch
            }
            BitPlaybackManager.playQueue(appContext, ordered, 0)
            overlayState.update { it.copy(showPlayerSheet = true) }
        }
    }

    fun unlockVault() {
        overlayState.update { it.copy(vaultUnlocked = true) }
        downloadsQueryState.update { it.copy(filter = DownloadsFilter.VAULT, playlistFilterId = null) }
    }

    fun lockVault() {
        overlayState.update { it.copy(vaultUnlocked = false, selectedTaskIds = emptySet()) }
        if (downloadsQueryState.value.filter == DownloadsFilter.VAULT) {
            downloadsQueryState.update { it.copy(filter = DownloadsFilter.ALL) }
        }
    }

    fun onFilterSelected(filter: DownloadsFilter) {
        downloadsQueryState.update {
            it.copy(
                filter = filter,
                playlistFilterId = if (filter == DownloadsFilter.VAULT) null else it.playlistFilterId
            )
        }
        overlayState.update { it.copy(selectedTaskIds = emptySet()) }
    }

    fun onSortOrderSelected(sortOrder: DownloadsSortOrder) {
        downloadsQueryState.update { it.copy(sortOrder = sortOrder) }
    }

    fun onSearchQueryChanged(query: String) {
        downloadsQueryState.update { it.copy(searchQuery = query) }
    }

    fun onFolderFilterSelected(folder: String?) {
        downloadsQueryState.update { it.copy(folderFilter = folder, playlistFilterId = null) }
    }

    // Shared Background Player Controls
    fun openBuiltInPlayer(task: MediaTaskEntity) {
        val currentQueue = uiState.value.historyTasks.filter {
            it.statusEnum == ConversionStatus.COMPLETED && !it.outputUri.isNullOrBlank()
        }
        BitPlaybackManager.playSingle(appContext, task, currentQueue)
        overlayState.update { it.copy(showPlayerSheet = true) }
    }

    fun playTaskByIdFromWidget(taskId: String) {
        viewModelScope.launch {
            val task = repository.getTaskById(taskId) ?: return@launch
            if (task.statusEnum == ConversionStatus.COMPLETED && !task.outputUri.isNullOrBlank()) {
                BitPlaybackManager.playSingle(appContext, task)
                overlayState.update { it.copy(showPlayerSheet = true) }
            }
        }
    }

    fun expandMiniPlayer() {
        if (BitPlaybackManager.state.value.hasActiveSession) {
            overlayState.update { it.copy(showPlayerSheet = true) }
        }
    }

    fun collapseBuiltInPlayer() {
        // Collapses to MiniPlayerBar while background Media3 playback continues!
        overlayState.update { it.copy(showPlayerSheet = false) }
    }

    fun stopAndClosePlayer() {
        BitPlaybackManager.stopAndClear(appContext)
        overlayState.update { it.copy(showPlayerSheet = false) }
    }

    fun addToPlaybackQueueNext(task: MediaTaskEntity) {
        BitPlaybackManager.addToQueueNext(appContext, task)
        postBanner("Added \"${task.fileName}\" to Up Next")
    }

    fun openInspector(task: MediaTaskEntity) {
        overlayState.update { it.copy(inspectingTask = task) }
    }

    fun closeInspector() {
        overlayState.update { it.copy(inspectingTask = null) }
    }

    // Multi-Select Library Actions
    fun toggleTaskSelection(taskId: String) {
        overlayState.update { current ->
            val next = if (taskId in current.selectedTaskIds) {
                current.selectedTaskIds - taskId
            } else {
                current.selectedTaskIds + taskId
            }
            current.copy(selectedTaskIds = next)
        }
    }

    fun selectAllVisible() {
        val visibleIds = uiState.value.historyTasks
            .filter { it.statusEnum == ConversionStatus.COMPLETED }
            .map { it.id }
            .toSet()
        overlayState.update { it.copy(selectedTaskIds = visibleIds) }
    }

    fun clearSelection() {
        overlayState.update { it.copy(selectedTaskIds = emptySet()) }
    }

    fun bulkMoveSelectedToFolder(folder: String) {
        val ids = uiState.value.selectedTaskIds.toList()
        if (ids.isEmpty()) return
        val clean = BitPreferences.sanitizeFolderName(folder)
        viewModelScope.launch {
            if (clean.isNotEmpty()) preferences.addCustomFolder(clean)
            repository.moveTasksToSubfolder(ids, clean)
            clearSelection()
            val label = clean.ifBlank { "Downloads/bit" }
            postBanner("Moved ${ids.size} item(s) to $label")
        }
    }

    fun bulkDeleteSelected() {
        val ids = uiState.value.selectedTaskIds
        val toDelete = uiState.value.historyTasks.filter { it.id in ids }
        if (toDelete.isEmpty()) return
        viewModelScope.launch {
            toDelete.forEach { BitPlaybackManager.removeDeletedTask(it.id) }
            repository.deleteTasks(toDelete)
            clearSelection()
            refreshCacheSize()
            BitQuickWidgetProvider.updateAllWidgets(appContext)
            postBanner("Deleted ${toDelete.size} item(s)")
        }
    }

    fun exportSelectedToZip(onZipReady: (SavedMediaLocation) -> Unit) {
        val ids = uiState.value.selectedTaskIds
        val selected = uiState.value.historyTasks.filter {
            it.id in ids && it.statusEnum == ConversionStatus.COMPLETED
        }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                ZipArchiver.bundleTasksToZip(appContext, selected)
            }.onSuccess { location ->
                clearSelection()
                postBanner("ZIP saved to ${location.displayLocation}")
                onZipReady(location)
            }.onFailure { err ->
                postBanner(err.message ?: "Unable to create ZIP archive")
            }
        }
    }

    fun extractMp3FromSaved(task: MediaTaskEntity) {
        val localUri = task.outputUri ?: return
        viewModelScope.launch {
            val newTask = MediaTaskEntity(
                id = UUID.randomUUID().toString(),
                sourceUrl = localUri,
                fileName = UrlParser.sanitizeFileBaseName("${task.fileName}_audio"),
                format = MediaFormatType.MP3.name,
                qualityLabel = AudioQuality.KBPS_192.label,
                targetHeight = 720,
                targetBitrateKbps = AudioQuality.KBPS_192.bitrateKbps,
                status = ConversionStatus.QUEUED.name,
                progress = 0.02f,
                stageLabel = "Extracting MP3 audio locally...",
                subfolder = "Music",
                id3Title = task.id3Title ?: task.fileName,
                queueOrder = System.currentTimeMillis()
            )
            repository.upsertTask(newTask)
            MediaConversionService.startQueue(appContext)
            postBanner("Extracting MP3 from ${task.fileName}.mp4 in background")
        }
    }

    fun saveAsRingtone(task: MediaTaskEntity, onRingtoneSaved: (SavedMediaLocation) -> Unit) {
        val uri = task.outputUri ?: return
        if (task.formatType == MediaFormatType.MP3) {
            viewModelScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        MediaStoreStorage.saveAsRingtone(
                            context = appContext,
                            sourceUriString = uri,
                            title = task.id3Title?.takeIf { it.isNotBlank() } ?: task.fileName
                        )
                    }
                }.onSuccess { location ->
                    postBanner("Ringtone saved to ${location.displayLocation}")
                    onRingtoneSaved(location)
                }.onFailure { err ->
                    postBanner(err.message ?: "Unable to export ringtone")
                }
            }
        } else {
            viewModelScope.launch {
                val endMs = if (task.durationMs > 30_000L) 30_000L else task.durationMs
                val newTask = MediaTaskEntity(
                    id = UUID.randomUUID().toString(),
                    sourceUrl = uri,
                    fileName = UrlParser.sanitizeFileBaseName("${task.fileName}_ringtone"),
                    format = MediaFormatType.MP3.name,
                    qualityLabel = AudioQuality.KBPS_192.label,
                    targetHeight = 720,
                    targetBitrateKbps = AudioQuality.KBPS_192.bitrateKbps,
                    status = ConversionStatus.QUEUED.name,
                    progress = 0.02f,
                    stageLabel = "Creating 30s MP3 ringtone cut...",
                    subfolder = "Ringtones",
                    trimStartMs = 0L,
                    trimEndMs = endMs,
                    fadeInOut = true,
                    normalizeAudio = true,
                    id3Title = "${task.fileName} Ringtone",
                    queueOrder = System.currentTimeMillis()
                )
                repository.upsertTask(newTask)
                MediaConversionService.startQueue(appContext)
                postBanner("Creating 30s MP3 ringtone cut in background")
            }
        }
    }

    fun togglePrivateVault(task: MediaTaskEntity) {
        viewModelScope.launch {
            runCatching {
                repository.togglePrivateVault(task)
            }.onSuccess { updated ->
                BitQuickWidgetProvider.updateAllWidgets(appContext)
                val msg = if (updated.isPrivate) {
                    "Moved ${updated.fileName} to Private Vault"
                } else {
                    "Restored ${updated.fileName} to Public Downloads"
                }
                postBanner(msg)
            }.onFailure { err ->
                postBanner(err.message ?: "Unable to update privacy state")
            }
        }
    }

    fun prepareReconvert(task: MediaTaskEntity) {
        val source = if (task.sourceUrl.isNotBlank()) task.sourceUrl else task.outputUri.orEmpty()
        onUrlChanged(source)
        composerState.update { current ->
            current.copy(
                customFileName = task.fileName,
                selectedFormat = task.formatType,
                selectedResolution = VideoResolution.fromHeight(task.targetHeight),
                selectedAudioQuality = AudioQuality.fromBitrate(task.targetBitrateKbps),
                mp3TagConfig = Mp3TagConfig(
                    title = task.id3Title.orEmpty(),
                    artist = task.id3Artist.orEmpty(),
                    album = task.id3Album.orEmpty(),
                    coverArtUri = task.coverArtUri,
                    normalizeAudio = task.normalizeAudio,
                    fadeInOut = task.fadeInOut,
                    trimSilence = task.trimSilence,
                    tempoFactor = task.tempoFactor,
                    pitchSemitones = task.pitchSemitones,
                    eqPreset = task.eqPresetEnum
                ),
                inlineMessage = "Loaded ${task.fileName} — adjust settings & tap Convert"
            )
        }
    }

    fun cleanTempCacheAndFailed() {
        viewModelScope.launch {
            val result = BitCacheCleaner.cleanTempCache(appContext)
            repository.clearFailedTasks()
            refreshCacheSize()
            val freedStr = Formatter.formatShortFileSize(appContext, result.freedBytes)
            postBanner("Cleaned $freedStr cache & cleared failed jobs")
        }
    }

    fun retryAllFailed() {
        viewModelScope.launch {
            repository.retryAllFailed()
            MediaConversionService.startQueue(appContext)
            postBanner("Retrying failed conversions in background")
        }
    }

    fun postBanner(message: String) {
        overlayState.update { it.copy(bannerMessage = message) }
    }

    fun dismissBanner() {
        overlayState.update { it.copy(bannerMessage = null) }
    }

    fun clearUrl() {
        previewJob?.cancel()
        duplicateCheckJob?.cancel()
        composerState.update {
            it.copy(
                urlInput = "",
                customFileName = "",
                inspection = UrlParser.inspect(""),
                batchInspections = emptyList(),
                duplicateMatches = emptyList(),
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
            overlayState.update { it.copy(clipboardSuggestion = null) }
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

        val prefs = uiState.value.preferences
        val selectedFolder = prefs.selectedSubfolder
        val qualityLabel = when (snapshot.selectedFormat) {
            MediaFormatType.MP4 -> snapshot.selectedResolution.shortLabel
            MediaFormatType.MP3 -> snapshot.selectedAudioQuality.label
        }

        val scheduleCheck = QueueScheduler.evaluateConstraints(appContext, prefs)
        val initialStatus = if (scheduleCheck.shouldDefer) ConversionStatus.PAUSED else ConversionStatus.QUEUED
        val initialStage = if (scheduleCheck.shouldDefer) {
            scheduleCheck.reasonLabel
        } else {
            "Queued for background conversion..."
        }

        val now = System.currentTimeMillis()
        val isSingle = validItems.size == 1
        val trimStart = if (isSingle && snapshot.trimConfig.enabled) snapshot.trimConfig.startMs else 0L
        val trimEnd = if (isSingle && snapshot.trimConfig.enabled) snapshot.trimConfig.endMs else 0L

        val tasks = validItems.mapIndexed { index, item ->
            val rawBaseTitle = if (isSingle) {
                snapshot.customFileName.ifBlank { item.suggestedTitle }
            } else {
                item.suggestedTitle
            }
            val resolvedName = FilenameTemplateFormatter.format(
                template = prefs.filenameTemplate,
                title = rawBaseTitle,
                artist = snapshot.mp3TagConfig.artist,
                quality = qualityLabel,
                format = snapshot.selectedFormat,
                folder = selectedFolder,
                timestampMs = now
            )

            MediaTaskEntity(
                id = UUID.randomUUID().toString(),
                sourceUrl = item.normalizedUrl,
                fileName = resolvedName,
                format = snapshot.selectedFormat.name,
                qualityLabel = qualityLabel,
                targetHeight = snapshot.selectedResolution.heightPx,
                targetBitrateKbps = snapshot.selectedAudioQuality.bitrateKbps,
                status = initialStatus.name,
                progress = 0.02f,
                stageLabel = initialStage,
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
                trimSilence = snapshot.selectedFormat == MediaFormatType.MP3 && snapshot.mp3TagConfig.trimSilence,
                tempoFactor = if (snapshot.selectedFormat == MediaFormatType.MP3) snapshot.mp3TagConfig.tempoFactor else 1.0f,
                pitchSemitones = if (snapshot.selectedFormat == MediaFormatType.MP3) snapshot.mp3TagConfig.pitchSemitones else 0f,
                eqPreset = if (snapshot.selectedFormat == MediaFormatType.MP3) {
                    snapshot.mp3TagConfig.eqPreset.name
                } else "FLAT",
                thumbnailPath = if (isSingle) snapshot.preview?.thumbnailPath else null,
                queueOrder = now + index
            )
        }

        viewModelScope.launch {
            repository.upsertTasks(tasks)
            if (scheduleCheck.shouldDefer) {
                val hasRemote = validItems.any { NetworkUtils.isRemoteUrl(it.normalizedUrl) }
                QueueScheduler.scheduleWork(
                    context = appContext,
                    prefs = prefs,
                    hasRemoteLinks = hasRemote,
                    delayMinutes = scheduleCheck.delayMinutes
                )
            } else {
                MediaConversionService.startQueue(appContext)
            }

            previewJob?.cancel()
            duplicateCheckJob?.cancel()
            val summary = if (scheduleCheck.shouldDefer) {
                "${tasks.size} item(s) scheduled: ${scheduleCheck.reasonLabel}"
            } else if (tasks.size == 1) {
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
                    duplicateMatches = emptyList(),
                    preview = null,
                    trimConfig = TrimConfig(),
                    inlineMessage = summary
                )
            }
        }
    }

    fun pauseTask(taskId: String) = MediaConversionService.pauseTask(appContext, taskId)

    fun resumeTask(taskId: String) {
        QueueScheduler.cancelScheduledWork(appContext)
        MediaConversionService.resumeTask(appContext, taskId)
    }

    fun pauseAll() = MediaConversionService.pauseAll(appContext)

    fun resumeAll() {
        QueueScheduler.cancelScheduledWork(appContext)
        MediaConversionService.resumeAll(appContext)
    }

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
            BitPlaybackManager.removeDeletedTask(task.id)
            overlayState.update { current ->
                current.copy(
                    inspectingTask = if (current.inspectingTask?.id == task.id) null else current.inspectingTask,
                    selectedTaskIds = current.selectedTaskIds - task.id
                )
            }
            repository.deleteTask(task)
            refreshCacheSize()
            BitQuickWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun clearFailedTasks() {
        viewModelScope.launch {
            repository.clearFailedTasks()
            refreshCacheSize()
        }
    }

    fun dismissInlineMessage() {
        composerState.update { it.copy(inlineMessage = null) }
    }
}
