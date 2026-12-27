package com.devekene.bit.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.devekene.bit.MainActivity
import com.devekene.bit.R
import com.devekene.bit.data.repository.MediaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Home-screen widget displaying the latest saved local file with one-tap Quick Play,
 * Voice Recorder shortcut, and Library launcher.
 */
class BitRecentWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgetsAsync(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, BitRecentWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                updateWidgetsAsync(context, manager, ids)
            }
        }

        private fun updateWidgetsAsync(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val appCtx = context.applicationContext
            widgetScope.launch {
                val latest = runCatching {
                    MediaRepository.getInstance(appCtx).getLatestPublicCompletedTask()
                }.getOrNull()

                val title = latest?.let {
                    it.id3Title?.takeIf { t -> t.isNotBlank() } ?: "${it.fileName}.${it.formatType.extension}"
                } ?: "No saved media yet"

                val meta = latest?.let {
                    "${it.formatType.shortLabel} • ${it.qualityLabel}" +
                        if (it.subfolder.isNotBlank()) " • ${it.subfolder}" else ""
                } ?: "Convert a link or record audio locally"

                for (widgetId in appWidgetIds) {
                    val views = buildRemoteViews(appCtx, title, meta, latest?.id)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            }
        }

        private fun buildRemoteViews(
            context: Context,
            title: String,
            meta: String,
            latestTaskId: String?
        ): RemoteViews {
            val playIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_TAB, 1)
                if (!latestTaskId.isNullOrBlank()) {
                    putExtra(MainActivity.EXTRA_PLAY_TASK_ID, latestTaskId)
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val playPending = PendingIntent.getActivity(
                context,
                201,
                playIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val recordIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_TAB, 0)
                putExtra(MainActivity.EXTRA_OPEN_RECORDER, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val recordPending = PendingIntent.getActivity(
                context,
                202,
                recordIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val libIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_TAB, 1)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val libPending = PendingIntent.getActivity(
                context,
                203,
                libIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return RemoteViews(context.packageName, R.layout.widget_bit_recent).apply {
                setTextViewText(R.id.widget_recent_title, title)
                setTextViewText(R.id.widget_recent_meta, meta)
                setOnClickPendingIntent(R.id.widget_recent_play, playPending)
                setOnClickPendingIntent(R.id.widget_recent_record, recordPending)
                setOnClickPendingIntent(R.id.widget_recent_library, libPending)
                setOnClickPendingIntent(R.id.widget_recent_root, playPending)
            }
        }
    }
}
