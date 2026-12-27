package com.devekene.bit.media

import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.devekene.bit.data.local.MediaTaskEntity
import com.devekene.bit.model.AudioEqPreset
import com.devekene.bit.model.SleepTimerOption
import com.devekene.bit.service.BitPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val queue: List<MediaTaskEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 1L,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val loopPointA: Long? = null,
    val loopPointB: Long? = null,
    val eqPreset: AudioEqPreset = AudioEqPreset.FLAT,
    val sleepTimer: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingMs: Long = 0L
) {
    val currentTask: MediaTaskEntity?
        get() = queue.getOrNull(currentIndex)

    val hasActiveSession: Boolean
        get() = currentTask != null

    val hasNext: Boolean
        get() = queue.size > 1 && (currentIndex < queue.lastIndex || repeatMode == Player.REPEAT_MODE_ALL || shuffleEnabled)

    val hasPrevious: Boolean
        get() = queue.size > 1 && (currentIndex > 0 || repeatMode == Player.REPEAT_MODE_ALL)
}

/**
 * Shared background-capable Media3 ExoPlayer controller powering both the full player sheet,
 * persistent mini-player bar, Up-Next queue, Sleep Timer, and MediaSession lock-screen controls.
 */
@OptIn(UnstableApi::class)
object BitPlaybackManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    @Volatile
    private var exoPlayer: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var tickerJob: Job? = null
    private var sleepDeadlineMs: Long = 0L

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = exoPlayer ?: return
            val idx = player.currentMediaItemIndex
            val prevState = _state.value
            if (prevState.sleepTimer == SleepTimerOption.END_OF_TRACK &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                player.pause()
                clearSleepTimer()
            }
            _state.update { current ->
                val task = current.queue.getOrNull(idx)
                current.copy(
                    currentIndex = idx.coerceIn(-1, current.queue.lastIndex),
                    durationMs = player.duration.takeIf { it > 0L } ?: (task?.durationMs?.coerceAtLeast(1L) ?: 1L),
                    positionMs = 0L,
                    loopPointA = null,
                    loopPointB = null
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            if (playbackState == Player.STATE_READY && player.duration > 0L) {
                _state.update { it.copy(durationMs = player.duration) }
            }
            if (playbackState == Player.STATE_ENDED && _state.value.sleepTimer == SleepTimerOption.END_OF_TRACK) {
                clearSleepTimer()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }
    }

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing

        val appCtx = context.applicationContext
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val created = ExoPlayer.Builder(appCtx)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(playerListener)
            }
        exoPlayer = created
        startTicker()
        return created
    }

    fun playQueue(
        context: Context,
        tasks: List<MediaTaskEntity>,
        startIndex: Int = 0
    ) {
        val playable = tasks.filter { !it.outputUri.isNullOrBlank() }
        if (playable.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, playable.lastIndex)

        val player = getOrCreatePlayer(context)
        val items = playable.map { it.toMediaItem() }
        player.setMediaItems(items, safeStart, 0L)
        player.prepare()
        player.playWhenReady = true

        val activeTask = playable[safeStart]
        val initialEq = activeTask.eqPresetEnum
        _state.update {
            it.copy(
                queue = playable,
                currentIndex = safeStart,
                isPlaying = true,
                positionMs = 0L,
                durationMs = activeTask.durationMs.coerceAtLeast(1L),
                loopPointA = null,
                loopPointB = null,
                eqPreset = initialEq
            )
        }
        applyEqPreset(initialEq)
        ensurePlaybackServiceStarted(context)
    }

    fun playSingle(context: Context, task: MediaTaskEntity, fallbackQueue: List<MediaTaskEntity> = emptyList()) {
        val candidates = if (fallbackQueue.any { it.id == task.id }) fallbackQueue else listOf(task)
        val playable = candidates.filter { !it.outputUri.isNullOrBlank() }
        val idx = playable.indexOfFirst { it.id == task.id }.coerceAtLeast(0)
        if (playable.isEmpty()) return
        playQueue(context, playable, idx)
    }

    fun addToQueueNext(context: Context, task: MediaTaskEntity) {
        if (task.outputUri.isNullOrBlank()) return
        val current = _state.value
        if (current.queue.isEmpty()) {
            playSingle(context, task)
            return
        }
        val player = getOrCreatePlayer(context)
        val insertIdx = (current.currentIndex + 1).coerceIn(0, current.queue.size)
        val mutable = current.queue.toMutableList()
        mutable.add(insertIdx, task)
        player.addMediaItem(insertIdx, task.toMediaItem())
        _state.update { it.copy(queue = mutable) }
    }

    fun jumpToQueueIndex(index: Int) {
        val player = exoPlayer ?: return
        val current = _state.value
        if (index !in current.queue.indices) return
        player.seekToDefaultPosition(index)
        player.play()
        _state.update {
            it.copy(
                currentIndex = index,
                positionMs = 0L,
                loopPointA = null,
                loopPointB = null
            )
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val player = exoPlayer ?: return
        val current = _state.value
        if (fromIndex !in current.queue.indices || toIndex !in current.queue.indices || fromIndex == toIndex) return
        val mutable = current.queue.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        player.moveMediaItem(fromIndex, toIndex)
        _state.update {
            it.copy(
                queue = mutable,
                currentIndex = player.currentMediaItemIndex.coerceIn(0, mutable.lastIndex)
            )
        }
    }

    fun removeQueueItem(index: Int) {
        val player = exoPlayer ?: return
        val current = _state.value
        if (index !in current.queue.indices) return
        if (current.queue.size <= 1) {
            stopAndClear(null)
            return
        }
        val mutable = current.queue.toMutableList()
        mutable.removeAt(index)
        player.removeMediaItem(index)
        _state.update {
            it.copy(
                queue = mutable,
                currentIndex = player.currentMediaItemIndex.coerceIn(0, mutable.lastIndex)
            )
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(_state.value.loopPointA ?: 0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val safe = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        player.seekTo(safe)
        _state.update { it.copy(positionMs = safe) }
    }

    fun skipBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        val target = (player.currentPosition + deltaMs).coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        seekTo(target)
    }

    fun skipNext() {
        val player = exoPlayer ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else if (_state.value.queue.size > 1) {
            player.seekToDefaultPosition(0)
        }
    }

    fun skipPrevious() {
        val player = exoPlayer ?: return
        if (player.currentPosition > 3500L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else if (_state.value.queue.size > 1) {
            player.seekToDefaultPosition(_state.value.queue.lastIndex)
        }
    }

    fun toggleShuffle() {
        val player = exoPlayer ?: return
        val next = !player.shuffleModeEnabled
        player.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val player = exoPlayer ?: return
        val next = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        player.repeatMode = next
        _state.update { it.copy(repeatMode = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val player = exoPlayer ?: return
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        val curPitch = _state.value.pitch
        player.playbackParameters = PlaybackParameters(safeSpeed, curPitch)
        _state.update { it.copy(speed = safeSpeed) }
    }

    fun setPlaybackPitch(pitch: Float) {
        val player = exoPlayer ?: return
        val safePitch = pitch.coerceIn(0.65f, 1.5f)
        val curSpeed = _state.value.speed
        player.playbackParameters = PlaybackParameters(curSpeed, safePitch)
        _state.update { it.copy(pitch = safePitch) }
    }

    fun toggleAbLoopPoint() {
        val player = exoPlayer ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val cur = _state.value
        when {
            cur.loopPointA == null -> {
                _state.update { it.copy(loopPointA = pos, loopPointB = null) }
            }
            cur.loopPointB == null -> {
                if (pos > cur.loopPointA + 300L) {
                    _state.update { it.copy(loopPointB = pos) }
                    player.seekTo(cur.loopPointA)
                } else {
                    _state.update { it.copy(loopPointA = pos) }
                }
            }
            else -> {
                _state.update { it.copy(loopPointA = null, loopPointB = null) }
            }
        }
    }

    fun applyEqPreset(preset: AudioEqPreset) {
        _state.update { it.copy(eqPreset = preset) }
        val player = exoPlayer ?: return
        runCatching {
            val sessionId = player.audioSessionId
            if (sessionId > 0) {
                val eq = equalizer ?: Equalizer(0, sessionId).also { equalizer = it }
                applyEqPresetToHardware(eq, preset)
            }
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        if (option == SleepTimerOption.OFF) {
            clearSleepTimer()
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            sleepDeadlineMs = 0L
            _state.update { it.copy(sleepTimer = option, sleepRemainingMs = 0L) }
            return
        }
        val durationMs = option.minutes * 60_000L
        sleepDeadlineMs = System.currentTimeMillis() + durationMs
        _state.update { it.copy(sleepTimer = option, sleepRemainingMs = durationMs) }
    }

    fun clearSleepTimer() {
        sleepDeadlineMs = 0L
        _state.update { it.copy(sleepTimer = SleepTimerOption.OFF, sleepRemainingMs = 0L) }
    }

    fun stopAndClear(context: Context?) {
        clearSleepTimer()
        exoPlayer?.let { player ->
            player.pause()
            player.clearMediaItems()
        }
        _state.value = PlaybackUiState()
        context?.let {
            runCatching { it.stopService(Intent(it, BitPlaybackService::class.java)) }
        }
    }

    fun removeDeletedTask(taskId: String) {
        val idx = _state.value.queue.indexOfFirst { it.id == taskId }
        if (idx >= 0) {
            removeQueueItem(idx)
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val player = exoPlayer
                val snap = _state.value
                if (player != null && snap.hasActiveSession) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L } ?: snap.durationMs
                    val a = snap.loopPointA
                    val b = snap.loopPointB
                    if (a != null && b != null && b > a + 300L && pos >= b) {
                        player.seekTo(a)
                    }

                    var remainingSleep = snap.sleepRemainingMs
                    if (snap.sleepTimer.minutes > 0 && sleepDeadlineMs > 0L) {
                        remainingSleep = (sleepDeadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
                        if (remainingSleep <= 0L) {
                            player.pause()
                            clearSleepTimer()
                        }
                    }

                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = player.isPlaying,
                            sleepRemainingMs = if (snap.sleepTimer.minutes > 0) remainingSleep else 0L
                        )
                    }
                }
                delay(200L)
            }
        }
    }

    private fun ensurePlaybackServiceStarted(context: Context) {
        runCatching {
            val intent = Intent(context.applicationContext, BitPlaybackService::class.java)
            context.applicationContext.startService(intent)
        }
    }

    private fun MediaTaskEntity.toMediaItem(): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(id3Title?.takeIf { it.isNotBlank() } ?: "$fileName.${formatType.extension}")
            .setArtist(id3Artist?.takeIf { it.isNotBlank() } ?: "bit • $qualityLabel")
            .setAlbumTitle(id3Album?.takeIf { it.isNotBlank() } ?: subfolder.ifBlank { "bit Local Library" })
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(outputUri.orEmpty()))
            .setMediaMetadata(meta)
            .build()
    }

    private fun applyEqPresetToHardware(equalizer: Equalizer, preset: AudioEqPreset) {
        equalizer.enabled = preset != AudioEqPreset.FLAT
        val bands = equalizer.numberOfBands.toInt()
        if (bands <= 0) return
        val range = equalizer.bandLevelRange
        val minLvl = range[0].toInt()
        val maxLvl = range[1].toInt()

        for (band in 0 until bands) {
            val ratio = if (bands > 1) band.toFloat() / (bands - 1).toFloat() else 0.5f
            val gainFraction = when (preset) {
                AudioEqPreset.FLAT -> 0f
                AudioEqPreset.BASS_BOOST -> when {
                    ratio <= 0.25f -> 0.65f
                    ratio <= 0.5f -> 0.25f
                    else -> 0f
                }
                AudioEqPreset.VOICE_CLARITY -> when {
                    ratio < 0.2f -> -0.25f
                    ratio in 0.35f..0.75f -> 0.55f
                    else -> 0.15f
                }
                AudioEqPreset.TREBLE_CRISP -> when {
                    ratio >= 0.7f -> 0.6f
                    ratio >= 0.5f -> 0.25f
                    else -> 0f
                }
            }
            val target = (gainFraction * maxLvl).toInt().coerceIn(minLvl, maxLvl).toShort()
            equalizer.setBandLevel(band.toShort(), target)
        }
    }
}
