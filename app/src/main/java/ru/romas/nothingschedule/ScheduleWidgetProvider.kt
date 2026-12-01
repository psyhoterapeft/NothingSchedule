package ru.romas.nothingschedule

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

abstract class ScheduleWidgetProvider : AppWidgetProvider() {
    internal abstract fun size(): WidgetUpdater.Size
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetAlarm.schedule(context)
        if (ScheduleRepository.today(context).week == null) WidgetUpdater.refresh(context, goAsync(), false)
    }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        WidgetUpdater.update(context, manager, id, size())
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        for (id in ids) {
            GlanceWidgetRenderer.forget(id)
            WidgetRefreshFeedback.forget(id)
            Preferences.forgetWidget(context, id)
            StudyGroup.setWidget(context, id, null)
        }
        WidgetAlarm.render(context)
    }
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        for (i in 0 until minOf(oldIds.size, newIds.size)) {
            if (oldIds[i] == newIds[i]) continue
            Preferences.setWidgetTheme(context, newIds[i], Preferences.widgetTheme(context, oldIds[i]))
            Preferences.setWidgetDetails(context, newIds[i], Preferences.showWidgetDetails(context, oldIds[i]))
            StudyGroup.setWidget(context, newIds[i], StudyGroup.widgetOverride(context, oldIds[i]))
            StudyGroup.setWidget(context, oldIds[i], null)
            Preferences.forgetWidget(context, oldIds[i])
        }
    }
}
