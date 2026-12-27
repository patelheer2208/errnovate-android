package com.errnovate.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import org.json.JSONObject

class TimelineWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val PREFS_NAME = "errnovate_widget"
        const val KEY_TIMELINE_JSON = "timeline_json"

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, TimelineWidgetProvider::class.java))
            if (ids.isEmpty()) return
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.widgetTimelineList)
            for (id in ids) {
                updateSingleWidget(context, mgr, id)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_timeline)

            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_TIMELINE_JSON, null)
            var dateLabel = "Open Errnovate to sync"
            var countLabel = ""
            if (!raw.isNullOrBlank()) {
                try {
                    val obj = JSONObject(raw)
                    dateLabel = obj.optString("dateLabel", "Today")
                    val done = obj.optInt("doneCount", 0)
                    val total = obj.optInt("totalCount", 0)
                    if (total > 0) countLabel = "$done/$total"
                } catch (_: Exception) { }
            }

            views.setTextViewText(R.id.widgetDateLabel, dateLabel)
            views.setTextViewText(R.id.widgetCountPill, countLabel)

            val svcIntent = Intent(context, TimelineRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widgetTimelineList, svcIntent)
            views.setEmptyView(R.id.widgetTimelineList, R.id.widgetEmptyView)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetHeaderRow, pendingIntent)
            views.setPendingIntentTemplate(R.id.widgetTimelineList, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
