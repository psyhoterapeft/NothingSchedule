package ru.romas.nothingschedule

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RefreshReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_REFRESH = "ru.romas.nothingschedule.ACTION_REFRESH"
        const val ACTION_TICK = "ru.romas.nothingschedule.ACTION_TICK"
        const val ACTION_NOTIFY = "ru.romas.nothingschedule.ACTION_NOTIFY"
    }
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TICK, ACTION_NOTIFY -> WidgetAlarm.render(context)
            ACTION_REFRESH -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                if (id < 0) {
                    WidgetUpdater.refresh(context, goAsync(), true)
                    return
                }
                WidgetRefreshFeedback.request(context,id)
            }
        }
    }
}
