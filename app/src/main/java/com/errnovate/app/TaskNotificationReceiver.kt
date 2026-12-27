package com.errnovate.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class TaskNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            TaskNotificationScheduler.rescheduleSaved(context)
            TimelineWidgetProvider.refreshAll(context)
            ScoreWidgetProvider.refreshAll(context)
            return
        }

        if (intent.action != ACTION_TASK_REMINDER) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Errnovate Task"
        val timeText = intent.getStringExtra(EXTRA_TIME) ?: ""
        val lead = intent.getIntExtra(EXTRA_LEAD, 0)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 3001)

        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Errnovate Task Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Task start and lead-time reminders"
                enableVibration(true)
            }
            mgr.createNotificationChannel(channel)
        }

        val prefix = when {
            lead > 0 -> "In $lead min"
            else -> "Starting now"
        }
        val body = if (timeText.isNotBlank()) "$prefix · $timeText" else prefix

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        mgr.notify(notifId, notification)
    }

    companion object {
        const val ACTION_TASK_REMINDER = "com.errnovate.app.ACTION_TASK_REMINDER"
        const val CHANNEL_ID = "errnovate_reminders"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TIME = "extra_time"
        const val EXTRA_LEAD = "extra_lead"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
