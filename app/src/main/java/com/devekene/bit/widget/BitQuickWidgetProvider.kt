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

class BitQuickWidgetProvider : AppWidgetProvider() {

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
            val component = ComponentName(context, BitQuickWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                updateWidgetsAsync(context, manager, ids)
            }
            BitRecentWidgetProvider.updateAllWidgets(context)
        }

        private fun updateWidgetsAsync(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val appCtx = context.applicationContext
            widgetScope.launch {
                val (completedCount, activeCount) = runCatching {
                    MediaRepository.getInstance(appCtx).getWidgetCounts()
                }.getOrDefault(0 to 0)

                val statusText = when {
                    activeCount > 0 -> "$activeCount converting • $completedCount saved"
                    completedCount > 0 -> "$completedCount local files saved"
                    else -> "Local MP3 & MP4 ready"
                }

                for (widgetId in appWidgetIds) {
                    val views = buildRemoteViews(appCtx, statusText)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            }
        }

        private fun buildRemoteViews(context: Context, statusText: String): RemoteViews {
            val pasteIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_TAB, 0)
                putExtra(MainActivity.EXTRA_AUTO_PASTE, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pastePending = PendingIntent.getActivity(
                context,
                101,
                pasteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val vaultIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_TAB, 1)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val vaultPending = PendingIntent.getActivity(
                context,
                102,
                vaultIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return RemoteViews(context.packageName, R.layout.widget_bit_quick).apply {
                setTextViewText(R.id.widget_status, statusText)
                setOnClickPendingIntent(R.id.widget_btn_paste, pastePending)
                setOnClickPendingIntent(R.id.widget_btn_vault, vaultPending)
                setOnClickPendingIntent(R.id.widget_root, pastePending)
            }
        }
    }
}
