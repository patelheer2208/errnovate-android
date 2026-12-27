package com.errnovate.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import org.json.JSONObject

data class TimelineTaskRow(
    val id: String,
    val title: String,
    val timeText: String,
    val colorHex: String,
    val isDone: Boolean
)

class TimelineRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TimelineViewsFactory(applicationContext)
    }
}

class TimelineViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private val items = mutableListOf<TimelineTaskRow>()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        items.clear()
        val raw = context.getSharedPreferences(
            TimelineWidgetProvider.PREFS_NAME,
            Context.MODE_PRIVATE
        ).getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null) ?: return

        try {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("tasks") ?: return
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                items.add(
                    TimelineTaskRow(
                        id = t.optString("id", i.toString()),
                        title = t.optString("title", "Task"),
                        timeText = t.optString("timeText", ""),
                        colorHex = t.optString("colorHex", "#6366f1"),
                        isDone = t.optBoolean("isDone", false)
                    )
                )
            }
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        items.clear()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_timeline_row)
        val item = items.getOrNull(position) ?: return rv

        rv.setTextViewText(R.id.rowTitle, item.title)
        rv.setTextViewText(R.id.rowMeta, item.timeText)

        val accentColor = try {
            Color.parseColor(item.colorHex)
        } catch (_: Exception) {
            Color.parseColor("#6366f1")
        }
        rv.setInt(R.id.rowAccentBar, "setBackgroundColor", accentColor)

        if (item.isDone) {
            rv.setTextColor(R.id.rowTitle, Color.parseColor("#9CA3AF"))
            rv.setInt(R.id.rowTitle, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG)
            rv.setTextViewText(R.id.rowStatusBadge, "✓")
            rv.setTextColor(R.id.rowStatusBadge, Color.parseColor("#34D399"))
        } else {
            rv.setTextColor(R.id.rowTitle, Color.WHITE)
            rv.setInt(R.id.rowTitle, "setPaintFlags", Paint.ANTI_ALIAS_FLAG)
            rv.setTextViewText(R.id.rowStatusBadge, "○")
            rv.setTextColor(R.id.rowStatusBadge, Color.parseColor("#71717A"))
        }

        val fillIntent = Intent()
        rv.setOnClickFillInIntent(R.id.rowRoot, fillIntent)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
