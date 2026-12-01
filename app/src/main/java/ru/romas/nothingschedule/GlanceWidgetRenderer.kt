package ru.romas.nothingschedule

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.layout.fillMaxSize
import kotlinx.coroutines.*

/**
 * Glance interoperability renderer. Keep the native Chronometer and the six tested
 * RemoteViews themes inside a Glance composition; their IDs and PendingIntents survive.
 * Publish the native view immediately so Android's launcher remains usable even if
 * a process is stopped before the optional asynchronous Glance composition finishes.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
internal object GlanceWidgetRenderer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val jobs = HashMap<Int,Job>()

    fun publish(context: Context, manager: AppWidgetManager, id: Int, views: RemoteViews, width: Int, height: Int) {
        val app = context.applicationContext
        synchronized(lock) {
            jobs.remove(id)?.cancel()
            manager.updateAppWidget(id,views)
            if (!Preferences.glanceEnabled(app)) return
            val job = scope.launch(start=CoroutineStart.LAZY) {
                val current = coroutineContext[Job]
                try {
                    val result = GlanceRemoteViews().compose(
                        context=app,size=DpSize(width.coerceAtLeast(1).dp,height.coerceAtLeast(1).dp)
                    ) { AndroidRemoteViews(remoteViews=views,modifier=GlanceModifier.fillMaxSize()) }
                    ensureActive()
                    synchronized(lock) {
                        if (jobs[id]===current && Preferences.glanceEnabled(app) &&
                            manager.getAppWidgetInfo(id)!=null) manager.updateAppWidget(id,result.remoteViews)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("Arcotel","Glance widget render failed; native view retained",error)
                } finally {
                    synchronized(lock) { if (jobs[id]===current) jobs.remove(id) }
                }
            }
            jobs[id]=job
            job.start()
        }
    }

    fun forget(id: Int) { synchronized(lock) { jobs.remove(id)?.cancel() } }
}
