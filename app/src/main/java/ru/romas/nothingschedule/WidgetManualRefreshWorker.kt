package ru.romas.nothingschedule

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

internal object WidgetRefreshFeedback {
    enum class Phase(val glyph: String, val label: String, val description: String) {
        LOADING("…","Обновляем…","Обновление расписания"),
        SUCCESS("✓","Проверено","Расписание проверено"),
        FAILURE("!","Нет связи","Не удалось обновить расписание")
    }
    private data class State(val phase: Phase,val until: Long)
    private val states = ConcurrentHashMap<Int,State>()
    private val handler = Handler(Looper.getMainLooper())

    fun phase(id: Int): Phase? {
        val state = states[id] ?: return null
        if (SystemClock.elapsedRealtime() >= state.until) {
            states.remove(id,state)
            return null
        }
        return state.phase
    }

    @Synchronized fun request(context: Context,id: Int) {
        val app = context.applicationContext
        if (phase(id) != null) return
        if (WidgetUpdater.Size.fromProvider(AppWidgetManager.getInstance(app).getAppWidgetInfo(id)) == null) return
        set(app,id,Phase.LOADING,35000)
        try {
            val work = OneTimeWorkRequestBuilder<WidgetManualRefreshWorker>()
                .setInputData(workDataOf("widget_id" to id))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(app).enqueueUniqueWork("widget-manual-refresh-$id",ExistingWorkPolicy.KEEP,work)
        } catch (error: Exception) {
            Log.w("WidgetRefresh","Unable to enqueue widget refresh",error)
            finish(app,id,false)
        }
    }

    fun started(context: Context,id: Int) = set(context,id,Phase.LOADING,35000)
    fun finish(context: Context,id: Int,ok: Boolean) = set(context,id,if(ok) Phase.SUCCESS else Phase.FAILURE,5000)
    private fun set(context: Context,id: Int,phase: Phase,duration: Long) {
        val app = context.applicationContext
        val state = State(phase,SystemClock.elapsedRealtime()+duration)
        states[id]=state
        redraw(app,id)
        handler.postDelayed({
            if (states.remove(id,state)) redraw(app,id)
        },duration)
    }
    private fun redraw(context: Context,id: Int) {
        val manager=AppWidgetManager.getInstance(context)
        val size=WidgetUpdater.Size.fromProvider(manager.getAppWidgetInfo(id)) ?: return
        WidgetUpdater.update(context,manager,id,size)
    }
    fun forget(id: Int) { states.remove(id) }
}

class WidgetManualRefreshWorker(context: Context,params: WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        val id=inputData.getInt("widget_id",-1)
        val app=applicationContext
        if (WidgetUpdater.Size.fromProvider(AppWidgetManager.getInstance(app).getAppWidgetInfo(id)) == null) return Result.success()
        WidgetRefreshFeedback.started(app,id)
        Log.i("WidgetRefresh","Manual check started, widget=$id")
        val start=SystemClock.elapsedRealtime()
        var ok=false
        try {
            val group=StudyGroup.widget(app,id)
            val date=ScheduleRepository.widgetDay(app,group).date
            ok=withTimeoutOrNull(25000) {
                ScheduleRepository.refreshManual(app,group,date)
            } == true && !ScheduleRepository.offline(app,group,date)
            delay((750-(SystemClock.elapsedRealtime()-start)).coerceAtLeast(0))
            WidgetAlarm.render(app)
        } finally {
            WidgetRefreshFeedback.finish(app,id,ok)
            Log.i("WidgetRefresh","Manual check finished, widget=$id success=$ok")
        }
        return if(ok) Result.success() else Result.failure()
    }
}
