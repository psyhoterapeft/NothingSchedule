package ru.romas.nothingschedule

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PinResultReceiver : BroadcastReceiver() {
    companion object { const val THEME = "theme" }
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(context)
        WidgetUpdater.Size.fromProvider(manager.getAppWidgetInfo(id)) ?: return
        Preferences.setWidgetTheme(context, id, intent.getIntExtra(THEME, -1))
        WidgetAlarm.schedule(context)
    }
}
