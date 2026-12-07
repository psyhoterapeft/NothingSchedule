package ru.romas.nothingschedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

object WidgetAlarm {
    private const val JOB_ID = 621
    private const val MINUTE = 60000L

    @JvmStatic fun schedule(context: Context) {
        context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
        ScheduleSyncWorker.schedule(context, Preferences.interval(context))
        render(context)
    }

    @JvmStatic @Synchronized fun render(context: Context) {
        val day = ScheduleRepository.today(context)
        ScheduleNotifications.lessonStarted(context, day)
        WidgetUpdater.updateAll(context)
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarm(context, RefreshReceiver.ACTION_REFRESH, PendingIntent.FLAG_NO_CREATE)?.let {
            alarms.cancel(it)
            it.cancel()
        }
        scheduleBoundary(context, day, alarms)
        scheduleNotification(context, day, alarms)
    }

    @JvmStatic fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun alarm(context: Context, action: String, flags: Int): PendingIntent? =
        PendingIntent.getBroadcast(context, 404, Intent(context, RefreshReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or flags)

    private fun scheduleNotification(context: Context, day: Schedule.Day, alarms: AlarmManager) {
        val alarm = alarm(context, RefreshReceiver.ACTION_NOTIFY, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val next = ScheduleNotifications.nextStart(context, day.week, day.now)
        if (next == Long.MAX_VALUE) { alarms.cancel(alarm); return }
        if (canScheduleExact(context)) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm)
                return
            } catch (_: SecurityException) { /* Special access can be revoked while open. */ }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm)
    }

    private fun scheduleBoundary(context: Context, day: Schedule.Day, alarms: AlarmManager) {
        val tick = alarm(context, RefreshReceiver.ACTION_TICK, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        if (!WidgetUpdater.hasWidgets(context)) { alarms.cancel(tick); return }
        var next = day.date.plusDays(1).atStartOfDay(Schedule.ZONE).toInstant().toEpochMilli()
        val now = day.now.toInstant().toEpochMilli()
        if (day.current.isNotEmpty()) next = minOf(next, now + 5 * MINUTE)
        for (group in WidgetUpdater.groups(context)) {
            val groupDay = ScheduleRepository.today(context, group)
            if (groupDay.current.isNotEmpty()) next = minOf(next, now + 5 * MINUTE)
            for (lesson in groupDay.lessons) {
                if (!lesson.timed()) continue
                val start = Schedule.at(day.date, lesson.start).toInstant().toEpochMilli()
                if (start > now) next = minOf(next, start)
                val boundaries = lesson.phases.map { it.end }.ifEmpty { listOf(lesson.end) }
                for (boundary in boundaries) {
                    val time = Schedule.at(day.date, boundary).toInstant().toEpochMilli()
                    if (time > now) next = minOf(next, time)
                }
            }
        }
        alarms.set(AlarmManager.RTC, next, tick)
    }
}
