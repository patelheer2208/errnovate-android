package com.errnovate.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TaskNotificationScheduler {

    private const val MAX_ALARMS = 60

    fun rescheduleSaved(context: Context) {
        val raw = context.getSharedPreferences(TimelineWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(TimelineWidgetProvider.KEY_TIMELINE_JSON, null) ?: return
        scheduleFromJson(context, raw)
    }

    fun scheduleFromJson(context: Context, rawJson: String) {
        val alarmMgr = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelAll(context, alarmMgr)

        try {
            val obj = JSONObject(rawJson)
            if (obj.has("notifEnabled") && !obj.optBoolean("notifEnabled", true)) return

            val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val payloadDate = obj.optString("dateISO", todayIso)
            if (payloadDate != todayIso) return

            val leadsObj = obj.optJSONObject("notifLeads")
            val leadMinutes = mutableListOf<Int>()
            if (leadsObj == null) {
                leadMinutes.addAll(listOf(15, 5, 0))
            } else {
                if (leadsObj.optBoolean("m15", true)) leadMinutes.add(15)
                if (leadsObj.optBoolean("m5", true)) leadMinutes.add(5)
                if (leadsObj.optBoolean("m0", true)) leadMinutes.add(0)
            }
            if (leadMinutes.isEmpty()) return

            val arr = obj.optJSONArray("tasks") ?: return
            val nowMs = System.currentTimeMillis()
            val baseCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val midnightMs = baseCal.timeInMillis

            var reqCode = 2000
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                if (t.optBoolean("isDone", false)) continue
                val startMin = t.optInt("startMin", -1)
                if (startMin < 0) continue

                val title = t.optString("title", "Task")
                val timeText = t.optString("timeText", "")

                for (lead in leadMinutes) {
                    if (reqCode >= 2000 + MAX_ALARMS) return
                    val triggerMs = midnightMs + ((startMin - lead) * 60_000L)
                    if (triggerMs <= nowMs + 5_000L) continue

                    val intent = Intent(context, TaskNotificationReceiver::class.java).apply {
                        action = TaskNotificationReceiver.ACTION_TASK_REMINDER
                        putExtra(TaskNotificationReceiver.EXTRA_TITLE, title)
                        putExtra(TaskNotificationReceiver.EXTRA_TIME, timeText)
                        putExtra(TaskNotificationReceiver.EXTRA_LEAD, lead)
                        putExtra(TaskNotificationReceiver.EXTRA_NOTIF_ID, reqCode)
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        reqCode,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmMgr.canScheduleExactAlarms()
                    if (canExact) {
                        alarmMgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                    } else {
                        alarmMgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                    }
                    reqCode++
                }
            }
        } catch (_: Exception) { }
    }

    private fun cancelAll(context: Context, alarmMgr: AlarmManager) {
        for (reqCode in 2000 until 2000 + MAX_ALARMS) {
            val intent = Intent(context, TaskNotificationReceiver::class.java).apply {
                action = TaskNotificationReceiver.ACTION_TASK_REMINDER
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmMgr.cancel(pi)
                pi.cancel()
            }
        }
    }
}
