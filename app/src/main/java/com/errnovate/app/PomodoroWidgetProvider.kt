package com.errnovate.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.util.Locale

class PomodoroWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_POMO_TOGGLE -> handleToggle(context)
            ACTION_POMO_RESET -> handleReset(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updatePomoWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        const val ACTION_POMO_TOGGLE = "com.errnovate.app.ACTION_POMO_TOGGLE"
        const val ACTION_POMO_RESET = "com.errnovate.app.ACTION_POMO_RESET"

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, PomodoroWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updatePomoWidget(context, mgr, id)
            }
        }

        private fun handleToggle(context: Context) {
            val prefs = context.getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null) ?: return
            try {
                val obj = JSONObject(raw)
                val pomo = obj.optJSONObject("pomo") ?: return
                val running = pomo.optBoolean("running", false)
                val now = System.currentTimeMillis()
                if (running) {
                    val endAt = pomo.optLong("endAtMs", 0L)
                    val rem = if (endAt > now) ((endAt - now) / 1000L).toInt() else pomo.optInt("remainingSec", 1500)
                    pomo.put("running", false)
                    pomo.put("remainingSec", rem.coerceAtLeast(0))
                    pomo.put("endAtMs", 0L)
                } else {
                    var rem = pomo.optInt("remainingSec", 1500)
                    if (rem <= 0) rem = pomo.optInt("workMins", 25) * 60
                    pomo.put("running", true)
                    pomo.put("remainingSec", rem)
                    pomo.put("endAtMs", now + rem * 1000L)
                }
                obj.put("pomo", pomo)
                prefs.edit().putString(TimelineWidgetProvider.KEY_TIMELINE_JSON, obj.toString()).apply()
                refreshAll(context)
                PomodoroLiveService.syncFromPrefs(context)
            } catch (_: Exception) { }
        }

        private fun handleReset(context: Context) {
            val prefs = context.getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null) ?: return
            try {
                val obj = JSONObject(raw)
                val pomo = obj.optJSONObject("pomo") ?: return
                val phase = pomo.optString("phase", "work")
                val mins = when (phase) {
                    "short" -> pomo.optInt("shortMins", 5)
                    "long" -> pomo.optInt("longMins", 15)
                    else -> pomo.optInt("workMins", 25)
                }
                pomo.put("running", false)
                pomo.put("remainingSec", (mins.coerceAtLeast(1)) * 60)
                pomo.put("endAtMs", 0L)
                obj.put("pomo", pomo)
                prefs.edit().putString(TimelineWidgetProvider.KEY_TIMELINE_JSON, obj.toString()).apply()
                refreshAll(context)
                PomodoroLiveService.syncFromPrefs(context)
            } catch (_: Exception) { }
        }

        private fun formatMMSS(sec: Int): String {
            val s = sec.coerceAtLeast(0)
            return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
        }

        private fun updatePomoWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_pomodoro)
            WidgetStyleHelper.applyBackground(context, views, R.id.widgetBgImage)

            val raw = context.getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null)

            var phase = "work"
            var running = false
            var remainingSec = 25 * 60
            var endAtMs = 0L
            var roundsToday = 0
            var linkedTitle = "Tap to open Pomodoro"

            if (!raw.isNullOrBlank()) {
                try {
                    val pomo = JSONObject(raw).optJSONObject("pomo")
                    if (pomo != null) {
                        phase = pomo.optString("phase", "work")
                        running = pomo.optBoolean("running", false)
                        remainingSec = pomo.optInt("remainingSec", 25 * 60)
                        endAtMs = pomo.optLong("endAtMs", 0L)
                        roundsToday = pomo.optInt("roundsToday", 0)
                        val title = pomo.optString("linkedTitle", "")
                        if (title.isNotBlank()) linkedTitle = title
                    }
                } catch (_: Exception) { }
            }

            val (modeText, modeColor) = when (phase) {
                "short" -> "SHORT BREAK" to Color.parseColor("#38BDF8")
                "long" -> "LONG BREAK" to Color.parseColor("#A78BFA")
                else -> "FOCUS" to Color.parseColor("#34D399")
            }
            views.setTextViewText(R.id.pomoModeLabel, modeText)
            views.setTextColor(R.id.pomoModeLabel, modeColor)
            views.setTextViewText(R.id.pomoRoundsLabel, "$roundsToday rounds")
            views.setTextViewText(R.id.pomoTaskLabel, linkedTitle)

            val now = System.currentTimeMillis()
            val liveRemMs = if (running && endAtMs > now) (endAtMs - now) else (remainingSec * 1000L)
            if (running && liveRemMs > 0L && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                views.setViewVisibility(R.id.pomoChronometer, View.VISIBLE)
                views.setViewVisibility(R.id.pomoStaticTime, View.GONE)
                views.setChronometerCountDown(R.id.pomoChronometer, true)
                views.setChronometer(R.id.pomoChronometer, SystemClock.elapsedRealtime() + liveRemMs, null, true)
                views.setTextViewText(R.id.pomoToggleBtn, "⏸")
                views.setTextColor(R.id.pomoToggleBtn, Color.parseColor("#F59E0B"))
            } else {
                views.setViewVisibility(R.id.pomoChronometer, View.GONE)
                views.setViewVisibility(R.id.pomoStaticTime, View.VISIBLE)
                views.setTextViewText(R.id.pomoStaticTime, formatMMSS((liveRemMs / 1000L).toInt()))
                views.setTextViewText(R.id.pomoToggleBtn, "▶")
                views.setTextColor(R.id.pomoToggleBtn, Color.parseColor("#34D399"))
            }

            val toggleIntent = Intent(context, PomodoroWidgetProvider::class.java).apply { action = ACTION_POMO_TOGGLE }
            val togglePi = PendingIntent.getBroadcast(
                context, 201, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.pomoToggleBtn, togglePi)

            val resetIntent = Intent(context, PomodoroWidgetProvider::class.java).apply { action = ACTION_POMO_RESET }
            val resetPi = PendingIntent.getBroadcast(
                context, 202, resetIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.pomoResetBtn, resetPi)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context, 2, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.pomoWidgetRoot, openPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
