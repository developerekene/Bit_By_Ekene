package com.devekene.bit.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.devekene.bit.MainActivity
import com.devekene.bit.R
import com.devekene.bit.data.preferences.BitPreferences
import com.devekene.bit.data.repository.MediaRepository
import com.devekene.bit.media.ConversionRequest
import com.devekene.bit.media.OnDeviceMediaConverter
import com.devekene.bit.model.AudioEqPreset
import com.devekene.bit.model.AudioQuality
import com.devekene.bit.model.ConversionStatus
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.model.Mp3TagConfig
import com.devekene.bit.model.VideoResolution
import com.devekene.bit.util.HapticUtils
import com.devekene.bit.util.NetworkUtils
import com.devekene.bit.widget.BitQuickWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class MediaConversionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: MediaRepository
    private lateinit var preferences: BitPreferences
    private lateinit var converter: OnDeviceMediaConverter
    private lateinit var notificationManager: NotificationManager

    private val pauseRequestedIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelRequestedIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var activeTaskId: String? = null

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var isProcessing = false

    override fun onCreate() {
        super.onCreate()
        repository = MediaRepository.getInstance(applicationContext)
        preferences = BitPreferences.getInstance(applicationContext)
        converter = OnDeviceMediaConverter(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ENQUEUE, ACTION_START_QUEUE -> {
                promoteForeground(
                    title = "Preparing conversion queue...",
                    progress = 0,
                    indeterminate = true
                )
                drainQueueIfNeeded()
            }

            ACTION_PAUSE_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    pauseRequestedIds.add(taskId)
                    if (activeTaskId == taskId) {
                        activeJob?.cancel()
                    } else {
                        serviceScope.launch {
                            repository.updateProgress(taskId, ConversionStatus.PAUSED, 0f, "Paused")
                            BitQuickWidgetProvider.updateAllWidgets(applicationContext)
                        }
                    }
                }
            }

            ACTION_RESUME_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    pauseRequestedIds.remove(taskId)
                    cancelRequestedIds.remove(taskId)
                    promoteForeground(
                        title = "Resuming conversion...",
                        progress = 0,
                        indeterminate = true
                    )
                    serviceScope.launch {
                        repository.updateProgress(
                            taskId,
                            ConversionStatus.QUEUED,
                            0.02f,
                            "Queued for background conversion..."
                        )
                        drainQueueIfNeeded()
                    }
                }
            }

            ACTION_PAUSE_ALL -> {
                serviceScope.launch {
                    repository.pauseAllQueued()
                    activeTaskId?.let { runningId ->
                        pauseRequestedIds.add(runningId)
                        activeJob?.cancel()
                    }
                    BitQuickWidgetProvider.updateAllWidgets(applicationContext)
                }
            }

            ACTION_RESUME_ALL -> {
                pauseRequestedIds.clear()
                promoteForeground(
                    title = "Resuming conversion queue...",
                    progress = 0,
                    indeterminate = true
                )
                serviceScope.launch {
                    repository.resumeAllPaused()
                    drainQueueIfNeeded()
                }
            }

            ACTION_CANCEL -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    cancelRequestedIds.add(taskId)
                    pauseRequestedIds.remove(taskId)
                    if (activeTaskId == taskId) {
                        activeJob?.cancel()
                    } else {
                        serviceScope.launch {
                            repository.markFailed(
                                id = taskId,
                                status = ConversionStatus.CANCELLED,
                                stageLabel = "Cancelled",
                                errorMessage = null
                            )
                            BitQuickWidgetProvider.updateAllWidgets(applicationContext)
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteForeground(title: String, progress: Int, indeterminate: Boolean) {
        val notification = buildProgressNotification(
            title = title,
            subtitle = if (indeterminate) "Running locally in background" else "$progress% • On-device conversion",
            progress = progress,
            indeterminate = indeterminate,
            taskId = activeTaskId
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun drainQueueIfNeeded() {
        if (isProcessing) return
        isProcessing = true

        serviceScope.launch {
            try {
                while (true) {
                    val nextTask = repository.getNextQueuedTask() ?: break
                    val nextId = nextTask.id

                    if (cancelRequestedIds.remove(nextId)) {
                        repository.markFailed(
                            id = nextId,
                            status = ConversionStatus.CANCELLED,
                            stageLabel = "Cancelled",
                            errorMessage = null
                        )
                        continue
                    }
                    if (pauseRequestedIds.remove(nextId)) {
                        repository.updateProgress(nextId, ConversionStatus.PAUSED, 0f, "Paused")
                        continue
                    }

                    activeTaskId = nextId
                    BitQuickWidgetProvider.updateAllWidgets(applicationContext)
                    val job = launch { processSingleTask(nextId) }
                    activeJob = job
                    job.join()
                    activeJob = null
                    activeTaskId = null
                    BitQuickWidgetProvider.updateAllWidgets(applicationContext)
                }
            } finally {
                isProcessing = false
                val remaining = repository.getNextQueuedTask()
                if (remaining == null) {
                    ServiceCompat.stopForeground(
                        this@MediaConversionService,
                        ServiceCompat.STOP_FOREGROUND_REMOVE
                    )
                    BitQuickWidgetProvider.updateAllWidgets(applicationContext)
                    stopSelf()
                } else {
                    drainQueueIfNeeded()
                }
            }
        }
    }

    private suspend fun processSingleTask(taskId: String) {
        val task = repository.getTaskById(taskId) ?: return
        val prefs = preferences.getSnapshot()

        // Wi-Fi Only guard for remote web links (local files always run offline)
        if (prefs.wifiOnlyMode && NetworkUtils.isRemoteUrl(task.sourceUrl) && !NetworkUtils.isOnWifi(applicationContext)) {
            repository.updateProgress(
                id = task.id,
                status = ConversionStatus.PAUSED,
                progress = task.progress,
                stageLabel = "Waiting for Wi-Fi connection"
            )
            return
        }

        val format = MediaFormatType.fromString(task.format)
        val resolution = VideoResolution.fromHeight(task.targetHeight)
        val audioQuality = AudioQuality.fromBitrate(task.targetBitrateKbps)
        var lastNotifyAt = 0L

        val conversionRequest = ConversionRequest(
            taskId = task.id,
            sourceUrl = task.sourceUrl,
            fileName = task.fileName,
            format = format,
            videoResolution = resolution,
            audioQuality = audioQuality,
            subfolder = task.subfolder,
            trimStartMs = task.trimStartMs,
            trimEndMs = task.trimEndMs,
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
                eqPreset = AudioEqPreset.fromString(task.eqPreset)
            ),
            batteryFriendlyMode = prefs.batteryFriendlyMode,
            autoRetryEnabled = prefs.autoRetryEnabled
        )

        try {
            val output = converter.convertAndSave(
                request = conversionRequest,
                onProgress = { status, progress, stageLabel ->
                    repository.updateProgress(task.id, status, progress, stageLabel)
                    val now = System.currentTimeMillis()
                    if (now - lastNotifyAt > 250L || progress >= 0.99f) {
                        lastNotifyAt = now
                        val pct = (progress * 100).toInt().coerceIn(0, 100)
                        notificationManager.notify(
                            PROGRESS_NOTIFICATION_ID,
                            buildProgressNotification(
                                title = "${task.fileName}.${format.extension}",
                                subtitle = "$stageLabel ($pct%)",
                                progress = pct,
                                indeterminate = false,
                                taskId = task.id
                            )
                        )
                    }
                }
            )

            repository.markCompleted(
                id = task.id,
                stageLabel = "Saved to ${output.savedLocation.displayLocation}",
                outputUri = output.savedLocation.uriString,
                displayLocation = output.savedLocation.displayLocation,
                fileSizeBytes = output.savedLocation.fileSizeBytes,
                durationMs = output.durationMs,
                videoWidth = output.videoWidth,
                videoHeight = output.videoHeight,
                videoCodec = output.videoCodec,
                audioCodec = output.audioCodec,
                sampleRateHz = output.sampleRateHz,
                thumbnailPath = output.thumbnailPath
            )

            if (prefs.hapticFeedbackEnabled) {
                HapticUtils.triggerSuccessHaptic(applicationContext)
            }

            postAlertNotification(
                notificationId = task.id.hashCode(),
                title = "Ready: ${task.fileName}.${format.extension}",
                text = "Saved locally (${task.qualityLabel}) to ${output.savedLocation.displayLocation}"
            )
        } catch (_: CancellationException) {
            if (pauseRequestedIds.remove(task.id)) {
                repository.updateProgress(task.id, ConversionStatus.PAUSED, task.progress, "Paused")
            } else {
                cancelRequestedIds.remove(task.id)
                repository.markFailed(
                    id = task.id,
                    status = ConversionStatus.CANCELLED,
                    stageLabel = "Cancelled",
                    errorMessage = null
                )
            }
        } catch (t: Throwable) {
            val message = t.message?.takeIf { it.isNotBlank() } ?: "Unable to convert media from this link."
            repository.markFailed(
                id = task.id,
                status = ConversionStatus.FAILED,
                stageLabel = "Failed",
                errorMessage = message
            )
            postAlertNotification(
                notificationId = task.id.hashCode(),
                title = "Conversion failed: ${task.fileName}",
                text = message
            )
        }
    }

    private fun buildProgressNotification(
        title: String,
        subtitle: String,
        progress: Int,
        indeterminate: Boolean,
        taskId: String?
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(0xFF6D28D9.toInt())
            .setProgress(100, progress, indeterminate)

        if (!taskId.isNullOrBlank()) {
            val pauseIntent = PendingIntent.getService(
                this,
                taskId.hashCode() + 17,
                Intent(this, MediaConversionService::class.java).apply {
                    action = ACTION_PAUSE_TASK
                    putExtra(EXTRA_TASK_ID, taskId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.action_pause),
                pauseIntent
            )

            val cancelIntent = PendingIntent.getService(
                this,
                taskId.hashCode(),
                Intent(this, MediaConversionService::class.java).apply {
                    action = ACTION_CANCEL
                    putExtra(EXTRA_TASK_ID, taskId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_cancel),
                cancelIntent
            )
        }

        return builder.build()
    }

    private fun postAlertNotification(notificationId: Int, title: String, text: String) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            notificationId,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .setColor(0xFF6D28D9.toInt())
            .build()

        runCatching { notificationManager.notify(notificationId, notification) }
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }

            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS,
                "Completed Downloads",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when local MP3 or MP4 conversions finish."
            }

            notificationManager.createNotificationChannel(progressChannel)
            notificationManager.createNotificationChannel(alertsChannel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_PROGRESS = "bit_conversions_progress"
        private const val CHANNEL_ALERTS = "bit_conversions_alerts"
        private const val PROGRESS_NOTIFICATION_ID = 4096

        const val ACTION_ENQUEUE = "com.devekene.bit.action.ENQUEUE"
        const val ACTION_START_QUEUE = "com.devekene.bit.action.START_QUEUE"
        const val ACTION_PAUSE_TASK = "com.devekene.bit.action.PAUSE_TASK"
        const val ACTION_RESUME_TASK = "com.devekene.bit.action.RESUME_TASK"
        const val ACTION_PAUSE_ALL = "com.devekene.bit.action.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.devekene.bit.action.RESUME_ALL"
        const val ACTION_CANCEL = "com.devekene.bit.action.CANCEL"
        const val EXTRA_TASK_ID = "extra_task_id"

        fun startQueue(context: Context) {
            val intent = Intent(context, MediaConversionService::class.java).apply {
                action = ACTION_START_QUEUE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun enqueueTask(context: Context, taskId: String) {
            val intent = Intent(context, MediaConversionService::class.java).apply {
                action = ACTION_ENQUEUE
                putExtra(EXTRA_TASK_ID, taskId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseTask(context: Context, taskId: String) {
            val intent = Intent(context, MediaConversionService::class.java).apply {
                action = ACTION_PAUSE_TASK
                putExtra(EXTRA_TASK_ID, taskId)
            }
            context.startService(intent)
        }

        fun resumeTask(context: Context, taskId: String) {
            val intent = Intent(context, MediaConversionService::class.java).apply {
                action = ACTION_RESUME_TASK
                putExtra(EXTRA_TASK_ID, taskId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseAll(context: Context) {
            val intent = Intent(context, MediaConversionService::class.java).apply {
                action = ACTION_PAUSE_ALL
            }
            context.startService(intent)
        }

        fun resumeAll(context: Context) {
            val intent = Intent(context, MediaConversionService::class.java).apply {
                action = ACTION_RESUME_ALL
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancelTask(context: Context, taskId: String) {
            val intent = Intent(context, MediaConversionService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, taskId)
            }
            context.startService(intent)
        }
    }
}
