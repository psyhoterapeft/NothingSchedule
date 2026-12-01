package ru.romas.nothingschedule

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.BackoffPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class ScheduleSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        if (WidgetUpdater.groups(applicationContext).isEmpty())
            return Result.success()
        val ok = ScheduleRepository.refreshAll(applicationContext)
        withContext(Dispatchers.IO) { WidgetAlarm.render(applicationContext) }
        return if (ok) Result.success() else Result.retry()
    }
    companion object {
        private const val NAME = "schedule-periodic-sync"
        fun schedule(context: Context, minutes: Int) {
            val manager = WorkManager.getInstance(context)
            if (minutes == 0) {
                manager.cancelUniqueWork(NAME)
                return
            }
            val interval = minutes.toLong().coerceAtLeast(15)
            val request = PeriodicWorkRequestBuilder<ScheduleSyncWorker>(interval,TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,1,TimeUnit.MINUTES)
                .build()
            manager.enqueueUniquePeriodicWork(NAME,ExistingPeriodicWorkPolicy.UPDATE,request)
        }
    }
}
