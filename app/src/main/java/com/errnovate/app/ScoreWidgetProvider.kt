package com.errnovate.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import org.json.JSONObject
import java.util.Locale

class ScoreWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateScoreWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScoreWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateScoreWidget(context, mgr, id)
            }
        }

        private fun formatHours(mins: Int): String {
            if (mins <= 0) return "0.0h"
            return String.format(Locale.US, "%.1fh", mins / 60.0)
        }

        private fun drawScoreRingBitmap(score: Int): Bitmap {
            val size = 220
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val strokeWidth = 18f
            val pad = strokeWidth / 2f + 6f
            val rect = RectF(pad, pad, size - pad, size - pad)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                this.strokeWidth = strokeWidth
                color = Color.parseColor("#18181B")
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)

            val clamped = score.coerceIn(0, 100)
            val ringColor = when {
                clamped >= 80 -> Color.parseColor("#34D399")
                clamped >= 60 -> Color.parseColor("#38BDF8")
                clamped >= 40 -> Color.parseColor("#F59E0B")
                clamped > 0 -> Color.parseColor("#EF4444")
                else -> Color.parseColor("#3F3F46")
            }

            if (clamped > 0) {
                val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    this.strokeWidth = strokeWidth
                    color = ringColor
                    strokeCap = Paint.Cap.ROUND
                }
                val sweep = (clamped / 100f) * 360f
                canvas.drawArc(rect, -90f, sweep, false, progressPaint)
            }

            val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 58f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#71717A")
                textSize = 19f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            val cx = size / 2f
            canvas.drawText(clamped.toString(), cx, size / 2f + 12f, scorePaint)
            canvas.drawText("SCORE", cx, size / 2f + 40f, labelPaint)

            return bmp
        }

        private fun updateScoreWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_score)
            WidgetStyleHelper.applyBackground(context, views, R.id.widgetBgImage)
            val raw = context.getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null)

            var score = 0
            var dateLabel = "Open Errnovate"
            var prodMins = 0
            var distMins = 0

            if (!raw.isNullOrBlank()) {
                try {
                    val obj = JSONObject(raw)
                    score = obj.optInt("holisticScore", 0)
                    dateLabel = obj.optString("dateLabel", "Today")
                    prodMins = obj.optInt("productiveMins", 0)
                    distMins = obj.optInt("distractionMins", 0)
                } catch (_: Exception) { }
            }

            views.setImageViewBitmap(R.id.scoreRingImage, drawScoreRingBitmap(score))
            views.setTextViewText(R.id.scoreDateLabel, dateLabel)
            views.setTextViewText(R.id.scoreProductiveVal, formatHours(prodMins))
            views.setTextViewText(R.id.scoreDistractionVal, formatHours(distMins))

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                1,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.scoreWidgetRoot, pi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
