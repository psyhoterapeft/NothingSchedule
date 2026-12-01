package ru.romas.nothingschedule

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.ZonedDateTime

object ScheduleNotifications {
    const val START = "lesson_starts"
    const val CHANGE = "schedule_changes"
    private const val GRACE_MINUTES = 12

    @JvmStatic fun permitted(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    @JvmStatic fun enabled(context: Context, key: String) = Preferences.notification(context, key) && permitted(context)
    @JvmStatic fun scheduleChanged(context: Context, before: Schedule.Week?, after: Schedule.Week) {
        if (!enabled(context, CHANGE) || before == null || before.monday != after.monday || after.sameAs(before)) return
        post(context, CHANGE, 21, "Расписание изменилось", "Откройте приложение, чтобы посмотреть изменения своей группы.")
    }
    @JvmStatic fun lessonStarted(context: Context, day: Schedule.Day) {
        if (!enabled(context, START)) return
        val now = day.now.hour * 60 + day.now.minute
        val slot = day.current.filter { now - it.start < GRACE_MINUTES }.maxOfOrNull { it.start } ?: return
        if (slot < 0) return
        val group = StudyGroup.primary(context) ?: return
        val key = "${group.key()}/${day.date}/$slot"
        if (key == ScheduleRepository.prefs(context).getString("last_start", "")) return
        val subjects = day.current.filter { it.start == slot }.joinToString(" / ") { it.subject }
        ScheduleRepository.prefs(context).edit().putString("last_start", key).apply()
        post(context, START, 22, "Началась пара · ${Schedule.formatTime(slot)}", subjects)
    }
    @JvmStatic fun nextStart(context: Context, week: Schedule.Week?, now: ZonedDateTime): Long {
        if (week == null || !enabled(context, START)) return Long.MAX_VALUE
        val current = now.toInstant().toEpochMilli()
        for (lesson in week.lessons) {
            if (!lesson.timed()) continue
            val date = week.monday.plusDays(lesson.day - 1L)
            val start = Schedule.at(date, lesson.start).toInstant().toEpochMilli()
            if (start > current) return start
        }
        val next = ScheduleRepository.week(context, StudyGroup.primary(context), Schedule.monday(now.toLocalDate()).plusWeeks(1))
        val lesson = next?.lessons?.firstOrNull { it.timed() }
        return if (next != null && lesson != null) Schedule.at(next.monday.plusDays(lesson.day - 1L), lesson.start).toInstant().toEpochMilli()
            else Long.MAX_VALUE
    }
    private fun post(context: Context, channel: String, id: Int, title: String, body: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel,
            if (channel == START) "Начало занятий" else "Изменения расписания", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(id, Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_schedule_notification).setContentTitle(title).setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body)).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).build())
    }
}
