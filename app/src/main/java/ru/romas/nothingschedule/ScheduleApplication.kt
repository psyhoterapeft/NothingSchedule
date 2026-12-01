package ru.romas.nothingschedule

import android.app.Application

class ScheduleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.prepare(this)
        ScheduleRepository.prepareCache(this)
    }
}
