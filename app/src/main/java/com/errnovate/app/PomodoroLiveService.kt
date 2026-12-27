package com.errnovate.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.util.Locale

class PomodoroLiveService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var pillView: LinearLayout? = null
    private var pillTextView: TextView? = null
    private var pillDotView: View? = null

    private var endAtMs = 0L
    private var phase = "work"
    private var linkedTitle = ""
    private var showCameraPill = true
    private var showNotifTimer = true

    private val tickRunnable = object : Runnable {
        override fun run() {
            val remSec = ((endAtMs - System.currentTimeMillis()) / 1000L).toInt()
            if (remSec <= 0) {
                stopSelf()
                return
            }
            pillTextView?.text = formatMMSS(remSec)
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        loadStateFromPrefs()
        if (endAtMs <= System.currentTimeMillis()) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (showNotifTimer || !showCameraPill) {
            startForeground(NOTIF_ID, buildLiveNotification())
        } else {
            startForeground(NOTIF_ID, buildLiveNotification())
        }

        if (showCameraPill && Settings.canDrawOverlays(this)) {
            showOrUpdateOverlayPill()
        } else {
            removeOverlayPill()
        }

        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        removeOverlayPill()
        super.onDestroy()
    }

    private fun loadStateFromPrefs() {
        val raw = getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null) ?: return
        try {
            val obj = JSONObject(raw)
            val style = obj.optJSONObject("widgetStyle")
            if (style != null) {
                showCameraPill = style.optBoolean("cameraPill", true)
                showNotifTimer = style.optBoolean("notifTimer", true)
            }
            val pomo = obj.optJSONObject("pomo") ?: return
            if (!pomo.optBoolean("running", false)) {
                endAtMs = 0L
                return
            }
            phase = pomo.optString("phase", "work")
            linkedTitle = pomo.optString("linkedTitle", "")
            endAtMs = pomo.optLong("endAtMs", 0L)
        } catch (_: Exception) { }
    }

    private fun formatMMSS(sec: Int): String {
        val s = sec.coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    private fun buildLiveNotification(): Notification {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Errnovate Live Pomodoro",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live countdown timer in status bar & lock screen"
                setShowBadge(false)
            }
            mgr.createNotificationChannel(ch)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this, 301, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, PomodoroWidgetProvider::class.java).apply {
            action = PomodoroWidgetProvider.ACTION_POMO_TOGGLE
        }
        val pausePi = PendingIntent.getBroadcast(
            this, 302, pauseIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val phaseName = when (phase) {
            "short" -> "Short Break"
            "long" -> "Long Break"
            else -> "Focus"
        }
        val titleText = if (linkedTitle.isNotBlank()) "$phaseName · $linkedTitle" else "Errnovate $phaseName"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleText)
            .setContentText("Pomodoro running")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(endAtMs)
            .setUsesChronometer(true)
            .setContentIntent(openPi)
            .addAction(0, "Pause", pausePi)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setChronometerCountDown(true)
        }
        return builder.build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOrUpdateOverlayPill() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val accentColor = when (phase) {
            "short" -> Color.parseColor("#38BDF8")
            "long" -> Color.parseColor("#A78BFA")
            else -> Color.parseColor("#34D399")
        }

        if (pillView != null) {
            (pillDotView?.background as? GradientDrawable)?.setColor(accentColor)
            return
        }

        val dp = { v: Float ->
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20f).toFloat()
                setColor(Color.BLACK)
                setStroke(dp(1f), Color.parseColor("#27272A"))
            }
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7f), dp(7f)).apply {
                marginEnd = dp(6f)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
        }

        val tv = TextView(this).apply {
            text = formatMMSS(((endAtMs - System.currentTimeMillis()) / 1000L).toInt())
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        container.addView(dot)
        container.addView(tv)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(6f)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) moved = true
                    params.x = startX + dx
                    params.y = (startY + dy).coerceAtLeast(0)
                    wm.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val open = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(open)
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(container, params)
            pillView = container
            pillTextView = tv
            pillDotView = dot
        } catch (_: Exception) { }
    }

    private fun removeOverlayPill() {
        val v = pillView ?: return
        try {
            windowManager?.removeView(v)
        } catch (_: Exception) { }
        pillView = null
        pillTextView = null
        pillDotView = null
    }

    companion object {
        const val CHANNEL_ID = "errnovate_pomo_live"
        const val NOTIF_ID = 4001
        const val ACTION_STOP = "com.errnovate.app.ACTION_POMO_LIVE_STOP"

        fun syncFromPrefs(context: Context) {
            val raw = context.getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
                .getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null)
            var shouldRun = false
            if (!raw.isNullOrBlank()) {
                try {
                    val obj = JSONObject(raw)
                    val pomo = obj.optJSONObject("pomo")
                    val style = obj.optJSONObject("widgetStyle")
                    val running = pomo?.optBoolean("running", false) == true
                    val endAt = pomo?.optLong("endAtMs", 0L) ?: 0L
                    val wantNotif = style?.optBoolean("notifTimer", true) != false
                    val wantPill = style?.optBoolean("cameraPill", true) != false
                    shouldRun = running && endAt > System.currentTimeMillis() && (wantNotif || wantPill)
                } catch (_: Exception) { }
            }

            val svcIntent = Intent(context, PomodoroLiveService::class.java)
            if (shouldRun) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(svcIntent)
                } else {
                    context.startService(svcIntent)
                }
            } else {
                context.stopService(svcIntent)
            }
        }
    }
}
