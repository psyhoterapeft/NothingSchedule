package ru.romas.nothingschedule

import android.app.Instrumentation
import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.layout.fillMaxSize
import androidx.room.Room
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

object ModernStackSmoke {
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @JvmStatic fun check(context: Context, instrumentation: Instrumentation) = runBlocking {
        withTimeout(60_000L) {
            val database=Room.inMemoryDatabaseBuilder(context,ScheduleDatabase::class.java).build()
            try {
                val dao=database.weeks()
                val row=CachedWeek("test","[]",123L,false,"2026-11-30")
                dao.upsert(row)
                check(dao.all().single()==row)
                dao.markFailed("test")
                check(dao.all().single().stale)
                dao.prune("2026-12-01")
                check(dao.all().isEmpty())
            } finally { database.close() }

            val file=File(context.cacheDir,"smoke-"+UUID.randomUUID()+".preferences_pb")
            val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
            try {
                val store=PreferenceDataStoreFactory.create(scope=scope) { file }
                val key=stringPreferencesKey("group")
                store.edit { it[key]="test" }
                check(store.data.first()[key]=="test")
            } finally { scope.coroutineContext[Job]?.cancelAndJoin(); file.delete() }

            for (size in WidgetUpdater.Size.entries) {
                val native=WidgetUpdater.preview(context,size,0)
                val remote=GlanceRemoteViews().compose(context,DpSize(size.width.dp,size.height.dp)) {
                    AndroidRemoteViews(remoteViews=native,modifier=GlanceModifier.fillMaxSize())
                }.remoteViews
                val error=AtomicReference<Throwable?>()
                instrumentation.runOnMainSync {
                    try {
                        val host=FrameLayout(context)
                        val view=remote.apply(context,host)
                        check(view.findViewById<TextView>(R.id.widget_time)?.text?.isNotEmpty()==true) {
                            "Glance failed to preserve native widget contents: "+size.label
                        }
                    } catch (failure: Throwable) { error.set(failure) }
                }
                error.get()?.let { throw it }
            }
        }
    }
}
