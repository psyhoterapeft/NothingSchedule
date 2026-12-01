package ru.romas.nothingschedule

import android.app.job.JobParameters
import android.app.job.JobService
import android.os.Handler
import android.os.Looper

class ScheduleJob : JobService() {
    private var active: JobParameters? = null
    override fun onStartJob(params: JobParameters): Boolean {
        active = params
        ScheduleRepository.refreshWidgetsAndPrimary(this) { ok ->
            Handler(Looper.getMainLooper()).post {
                if (active !== params) return@post
                active = null
                WidgetAlarm.render(this)
                jobFinished(params, !ok)
            }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        active = null
        return true
    }
}
