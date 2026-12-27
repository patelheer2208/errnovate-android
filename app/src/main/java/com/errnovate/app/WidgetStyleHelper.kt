package com.errnovate.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import org.json.JSONObject

object WidgetStyleHelper {
    fun applyBackground(context: Context, views: RemoteViews, imageViewId: Int) {
        val raw = context.getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null)

        var bgMode = "oled"
        var bgOpacity = 100
        if (!raw.isNullOrBlank()) {
            try {
                val style = JSONObject(raw).optJSONObject("widgetStyle")
                if (style != null) {
                    bgMode = style.optString("bgMode", "oled")
                    bgOpacity = style.optInt("bgOpacity", 100).coerceIn(0, 100)
                }
            } catch (_: Exception) { }
        }

        val alpha = if (bgMode == "oled") 255 else ((bgOpacity * 255) / 100)
        val bmp = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (alpha > 0) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(alpha, 0, 0, 0)
            }
            canvas.drawRoundRect(RectF(0f, 0f, 400f, 200f), 26f, 26f, paint)
        }
        views.setImageViewBitmap(imageViewId, bmp)
    }
}
