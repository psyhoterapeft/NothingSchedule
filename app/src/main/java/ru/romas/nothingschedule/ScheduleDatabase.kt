package ru.romas.nothingschedule

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

@Entity(tableName = "schedule_weeks")
data class CachedWeek(
    @PrimaryKey val key: String,
    val body: String,
    val updatedAt: Long,
    val stale: Boolean,
    val monday: String
)

@Dao
interface ScheduleCacheDao {
    @Query("SELECT * FROM schedule_weeks") suspend fun all(): List<CachedWeek>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun importLegacy(rows: List<CachedWeek>)
    @Upsert suspend fun upsert(row: CachedWeek)
    @Upsert suspend fun upsertAll(rows: List<CachedWeek>)
    @Query("DELETE FROM schedule_weeks WHERE monday < :oldest") suspend fun prune(oldest: String)
    @Query("UPDATE schedule_weeks SET stale = 1 WHERE key = :key") suspend fun markFailed(key: String)
}

@Database(entities = [CachedWeek::class], version = 1, exportSchema = true)
abstract class ScheduleDatabase : RoomDatabase() {
    abstract fun weeks(): ScheduleCacheDao
}

internal object RoomScheduleCache {
    private val lock = Mutex()
    private val records = ConcurrentHashMap<String,CachedWeek>()
    private var database: ScheduleDatabase? = null
    private var ready = false

    private suspend fun init(context: Context): ScheduleCacheDao {
        val db = database ?: Room.databaseBuilder(context.applicationContext,ScheduleDatabase::class.java,"schedule-cache.db").build()
            .also { database = it }
        val dao = db.weeks()
        if (!ready) {
            val store = ScheduleRepository.prefs(context)
            val old = store.all.entries.mapNotNull { (key,value) ->
                if (!key.startsWith("v3_") || key.length < 10 || value !is String) null
                else CachedWeek(key,value,store.getLong("time_$key",0),store.getBoolean("failed_$key",false),key.takeLast(10))
            }
            val existing = dao.all().associateBy { it.key }
            val newer = old.filter { row ->
                val saved = existing[row.key]
                saved == null || row.updatedAt > saved.updatedAt || row.updatedAt == saved.updatedAt && row != saved
            }
            if (newer.isNotEmpty()) dao.upsertAll(newer)
            dao.prune(Schedule.now().toLocalDate().minusWeeks(53).toString())
            records.clear()
            for (record in dao.all()) records[record.key] = record
            ready = true
        }
        return dao
    }

    suspend fun prepare(context: Context) {
        lock.withLock {
            try { init(context) } catch (error: Exception) { Log.w("Arcotel","Room cache unavailable",error) }
        }
    }

    fun read(key: String): CachedWeek? = records[key]

    suspend fun put(context: Context, key: String, body: String, time: Long, stale: Boolean, oldest: String) {
        lock.withLock {
            val record = CachedWeek(key,body,time,stale,key.takeLast(10))
            try {
                val dao = init(context)
                dao.upsert(record)
                dao.prune(oldest)
            } catch (error: Exception) { Log.w("Arcotel","Room cache write unavailable",error) }
            records[key] = record
            for ((id,value) in records) if (value.monday < oldest) records.remove(id,value)
        }
    }

    suspend fun failed(context: Context,key: String) {
        lock.withLock {
            try { init(context).markFailed(key) }
            catch (error: Exception) { Log.w("Arcotel","Room status write unavailable",error) }
            records[key]?.let { records[key] = it.copy(stale = true) }
        }
    }
}
