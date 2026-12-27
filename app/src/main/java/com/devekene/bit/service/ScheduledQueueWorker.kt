package com.devekene.bit.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.devekene.bit.data.preferences.BitUserPreferences
import com.devekene.bit.data.repository.MediaRepository
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that automatically starts queued bit conversions when charging,
 * Wi-Fi, or quiet-window scheduling constraints are satisfied.
 */
class ScheduledQueueWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = MediaRepository.getInstance(applicationContext)
        repo.resumeAllPaused()
        runCatching {
            MediaConversionService.startQueue(applicationContext)
        }
        return Result.success()
    }
}

data class ScheduleCheckResult(
    val shouldDefer: Boolean,
    val reasonLabel: String,
    val delayMinutes: Long = 0L
)

object QueueScheduler {

    private const val UNIQUE_WORK_NAME = "bit_scheduled_conversion_queue"

    fun isDeviceCharging(context: Context): Boolean {
        val batteryStatus = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return false
        val status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = batteryStatus.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
    }

    fun evaluateConstraints(
        context: Context,
        prefs: BitUserPreferences,
        nowCalendar: Calendar = Calendar.getInstance()
    ): ScheduleCheckResult {
        if (prefs.chargingOnlyMode && !isDeviceCharging(context)) {
            return ScheduleCheckResult(
                shouldDefer = true,
                reasonLabel = "Waiting for charger (WorkManager)"
            )
        }

        if (prefs.scheduledQuietWindow) {
            val currentHour = nowCalendar.get(Calendar.HOUR_OF_DAY)
            val startHour = prefs.quietStartHour.coerceIn(0, 23)
            // Quiet window spans 6 hours starting at quietStartHour (e.g. 23:00 -> 05:00)
            val inWindow = isHourInsideQuietWindow(currentHour, startHour)
            if (!inWindow) {
                val delayMins = minutesUntilHour(nowCalendar, startHour)
                return ScheduleCheckResult(
                    shouldDefer = true,
                    reasonLabel = "Scheduled for ${formatHour(startHour)} (WorkManager)",
                    delayMinutes = delayMins
                )
            }
        }

        return ScheduleCheckResult(shouldDefer = false, reasonLabel = "")
    }

    fun isHourInsideQuietWindow(currentHour: Int, startHour: Int, windowHours: Int = 6): Boolean {
        val diff = ((currentHour - startHour) % 24 + 24) % 24
        return diff in 0 until windowHours
    }

    fun minutesUntilHour(now: Calendar, targetHour: Int): Long {
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, targetHour.coerceIn(0, 23))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val diffMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
        return diffMs / 60_000L
    }

    fun formatHour(hour24: Int): String {
        val h = hour24.coerceIn(0, 23)
        val suffix = if (h < 12) "AM" else "PM"
        val display = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return "$display:00 $suffix"
    }

    fun scheduleWork(
        context: Context,
        prefs: BitUserPreferences,
        hasRemoteLinks: Boolean,
        delayMinutes: Long = 0L
    ) {
        val constraints = Constraints.Builder()
            .setRequiresCharging(prefs.chargingOnlyMode)
            .setRequiredNetworkType(
                if (prefs.wifiOnlyMode && hasRemoteLinks) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED
            )
            .build()

        val request = OneTimeWorkRequestBuilder<ScheduledQueueWorker>()
            .setConstraints(constraints)
            .apply {
                if (delayMinutes > 0L) {
                    setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                }
            }
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    fun cancelScheduledWork(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
