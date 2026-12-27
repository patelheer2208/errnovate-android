package com.errnovate.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import org.json.JSONObject
import java.util.Calendar

data class TimelineTaskRow(
    val id: String,
    val title: String,
    val timeText: String,
    val startMin: Int,
    val endMin: Int,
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
    private var nowIndex = -1
    private var nowAfterAll = false
    private var nowLabel = ""

    override fun onCreate() {}

    override fun onDataSetChanged() {
        items.clear()
        nowIndex = -1
        nowAfterAll = false

        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val hr24 = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val ampm = if (hr24 >= 12) "PM" else "AM"
        val hr12 = when {
            hr24 == 0 -> 12
            hr24 > 12 -> hr24 - 12
            else -> hr24
        }
        nowLabel = String.format("NOW %d:%02d %s", hr12, min, ampm)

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
                        startMin = t.optInt("startMin", -1),
                        endMin = t.optInt("endMin", -1),
                        colorHex = t.optString("colorHex", "#6366f1"),
                        isDone = t.optBoolean("isDone", false)
                    )
                )
            }

            if (items.isNotEmpty()) {
                for (i in items.indices) {
                    val end = items[i].endMin
                    if (end >= 0 && nowMin < end) {
                        nowIndex = i
                        break
                    }
                }
                if (nowIndex == -1 && items.any { it.endMin >= 0 }) {
                    nowAfterAll = true
                }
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

        // Show live red NOW bar above active/next task, or below last task
        if (position == nowIndex) {
            rv.setViewVisibility(R.id.nowBarTop, View.VISIBLE)
            rv.setTextViewText(R.id.nowTimeTop, nowLabel)
        } else {
            rv.setViewVisibility(R.id.nowBarTop, View.GONE)
        }

        if (nowAfterAll && position == items.size - 1) {
            rv.setViewVisibility(R.id.nowBarBottom, View.VISIBLE)
            rv.setTextViewText(R.id.nowTimeBottom, nowLabel)
        } else {
            rv.setViewVisibility(R.id.nowBarBottom, View.GONE)
        }

        val accentColor = try {
            Color.parseColor(item.colorHex)
        } catch (_: Exception) {
            Color.parseColor("#6366f1")
        }
        rv.setInt(R.id.rowAccentBar, "setBackgroundColor", accentColor)

        if (item.isDone) {
            rv.setTextColor(R.id.rowTitle, Color.parseColor("#71717A"))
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
