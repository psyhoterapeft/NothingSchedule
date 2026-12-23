package ru.romas.nothingschedule

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.os.SystemClock
import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlinx.coroutines.*
import java.time.Instant
import java.time.LocalDate
import java.time.DateTimeException
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Consumer

object ScheduleRepository {

    private const val MINUTE = 60000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(3))
    private val requests = HashMap<String, Request>()
    private class Request {
        val callbacks = ArrayList<Consumer<Boolean>>()
        var retryAt = 0L
        var failures = 0
        var success = false
        var lastManual = -10000L
    }

    fun prepareCache(context: Context) { scope.launch { RoomScheduleCache.prepare(context.applicationContext) } }
    @JvmStatic fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("nothing_schedule_cache", Context.MODE_PRIVATE)

    suspend fun refreshAll(context: Context): Boolean = suspendCancellableCoroutine { continuation ->
        refreshWidgetsAndPrimary(context) { ok -> if (continuation.isActive) continuation.resumeWith(Result.success(ok)) }
    }
    suspend fun refreshAwait(context: Context, group: StudyGroup?, date: LocalDate, today: Boolean): Boolean =
        suspendCancellableCoroutine { continuation ->
            val callback = Consumer<Boolean> { ok -> if (continuation.isActive) continuation.resumeWith(Result.success(ok)) }
            if (today) refreshToday(context,group,callback) else refresh(context,group,date,callback)
        }
    @JvmStatic fun refreshWidgetsAndPrimary(context: Context, callback: Consumer<Boolean>) {
        val groups = WidgetUpdater.groups(context)
        if (groups.isEmpty()) {
            callback.accept(false)
            return
        }
        val remaining = AtomicInteger(groups.size)
        val ok = AtomicBoolean(true)
        for (group in groups) refreshToday(context, group) { success ->
            if (!success) ok.set(false)
            if (remaining.decrementAndGet() == 0) callback.accept(ok.get())
        }
    }

    @JvmStatic fun refreshToday(context: Context, group: StudyGroup?, callback: Consumer<Boolean>) {
        val today = Schedule.now().toLocalDate()
        refresh(context, group, today) { ok ->
            if (ok && (group?.isTeacher == true || today.dayOfWeek.value >= 6)) {
                refresh(context, group, Schedule.monday(today).plusWeeks(1)) { callback.accept(true) }
            } else callback.accept(ok)
        }
    }

    @JvmStatic fun refresh(context: Context, group: StudyGroup?, date: LocalDate, callback: Consumer<Boolean>) {
        if (group == null) {
            callback.accept(false)
            return
        }
        val app = context.applicationContext
        val monday = Schedule.monday(date)
        val key = key(group, monday)
        enqueue(key, if (group.isTeacher) MINUTE else 5 * MINUTE,
            { fetch(app, group, monday, key) }, callback)
    }

    suspend fun refreshManual(context: Context, group: StudyGroup?, date: LocalDate): Boolean =
        suspendCancellableCoroutine { continuation ->
            if (group == null) {
                continuation.resumeWith(Result.success(false))
                return@suspendCancellableCoroutine
            }
            val app = context.applicationContext
            val monday = Schedule.monday(date)
            val key = key(group,monday)
            enqueue(key,5 * MINUTE,{fetch(app,group,monday,key)},Consumer { ok ->
                if(continuation.isActive) continuation.resumeWith(Result.success(ok))
            },force=true)
        }

    private fun enqueue(key: String, interval: Long, load: suspend () -> Boolean, callback: Consumer<Boolean>, force: Boolean = false) {
        synchronized(requests) {
            val request = requests.getOrPut(key) { Request() }
            if (request.callbacks.isNotEmpty()) {
                request.callbacks.add(callback)
                return
            }
            val now = SystemClock.elapsedRealtime()
            // Explicit refresh bypasses normal 5-minute throttling, but coalesces rapid taps.
            if ((!force && now < request.retryAt) || (force && now - request.lastManual < 10000)) {
                val success = request.success
                scope.launch { callback.accept(success) }
                return
            }
            if (force) request.lastManual = now
            request.callbacks.add(callback)
            scope.launch {
                val ok = try { load() } catch (error: RuntimeException) {
                    Log.e("Arcotel", "Unexpected refresh error", error)
                    false
                }
                val callbacks = synchronized(requests) {
                    val listeners = request.callbacks.toList()
                    request.callbacks.clear()
                    request.success = ok
                    request.failures = if (ok) 0 else minOf(7, request.failures + 1)
                    request.retryAt = SystemClock.elapsedRealtime() + if (ok) interval else
                        minOf(60 * MINUTE, MINUTE shl (request.failures - 1)) + ThreadLocalRandom.current().nextLong(15000)
                    listeners
                }
                for (listener in callbacks) try { listener.accept(ok) }
                catch (error: RuntimeException) { Log.e("Arcotel", "Schedule callback failed", error) }
            }
        }
    }

    @JvmStatic fun loadCatalog(context: Context, callback: Consumer<Boolean>) {
        val app = context.applicationContext
        enqueue("catalog", 60 * MINUTE, {
            try {
                val raw = ScheduleNetwork.groups().body
                if (parseCatalog(raw).isEmpty()) throw JSONException("Empty group catalog")
                prefs(app).edit().putString("catalog3", raw).apply()
                true
            } catch (error: Exception) {
                Log.w("Arcotel", "Group catalog unavailable", error)
                false
            }
        }, callback)
    }
    @JvmStatic fun checkHealth(callback: Consumer<String>) {
        scope.launch {
            val result = try {
                val health = JSONObject(ScheduleNetwork.health().body)
                "API ${health.getString("version")} · групп ${health.getInt("groups")}"
            } catch (error: Exception) { "Связь с API недоступна" }
            callback.accept(result)
        }
    }
    @JvmStatic fun catalog(context: Context): List<StudyGroup> =
        try { parseCatalog(prefs(context).getString("catalog3", "{}") ?: "{}") }
        catch (error: JSONException) { emptyList() }

    private fun parseCatalog(raw: String): List<StudyGroup> {
        val groups = JSONObject(raw).optJSONArray("groups") ?: return emptyList()
        return buildList {
            for (i in 0 until groups.length()) {
                val group = groups.getJSONObject(i)
                val id = group.getString("id")
                val name = group.getString("name")
                if (id.matches(Regex("[0-9]+")) && name.isNotEmpty()) {
                    add(StudyGroup(id, name, group.getString("programId"), group.getString("program"), ""))
                }
            }
        }
    }

    private fun key(group: StudyGroup, date: LocalDate) = "v3_${group.key()}_${Schedule.monday(date)}"
    @JvmStatic fun week(context: Context, group: StudyGroup?, date: LocalDate): Schedule.Week? {
        group ?: return null
        val key = key(group, date)
        val cached = RoomScheduleCache.read(key)
        val raw = cached?.body ?: prefs(context).getString(key, null) ?: return null
        return try { parse(JSONArray(raw), Schedule.monday(date), cached?.updatedAt ?: prefs(context).getLong("time_$key", 0)) }
        catch (error: JSONException) {
            Log.w("Arcotel", "Unreadable cached schedule", error)
            null
        }
    }
    @JvmStatic fun today(context: Context): Schedule.Day = today(context, StudyGroup.primary(context))
    @JvmStatic fun today(context: Context, group: StudyGroup?): Schedule.Day {
        val now = Schedule.now()
        val date = now.toLocalDate()
        return Schedule.Day(week(context, group, date), date, now, week(context, group, Schedule.monday(date).plusWeeks(1)))
    }

    /**
     * Widgets should stay internally consistent when today's classes are over:
     * show the next dated study day, not tomorrow's first lesson above today's list.
     */
    @JvmStatic fun widgetDay(context: Context, group: StudyGroup?): Schedule.Day {
        val current = today(context, group)
        if (current.primary() != null) return current

        val nextLesson = current.upcoming() ?: return current
        val nextDate = current.dateOf(nextLesson)
        if (!nextDate.isAfter(current.date)) return current

        val nextWeek = week(context, group, nextDate)
        val followingWeek = week(context, group, Schedule.monday(nextDate).plusWeeks(1))
        return Schedule.Day(nextWeek, nextDate, current.now, followingWeek)
    }
    fun progress(context: Context, group: StudyGroup, date: LocalDate): String =
        if (group.isTeacher) prefs(context).getString("progress_" + key(group,date),"").orEmpty() else ""

    @JvmStatic fun offline(context: Context, group: StudyGroup?, date: LocalDate): Boolean {
        val network = context.getSystemService(ConnectivityManager::class.java)
        return (network != null && network.activeNetwork == null) ||
            (group != null && (RoomScheduleCache.read(key(group,date))?.stale ?: prefs(context).getBoolean("failed_" + key(group, date), false)))
    }
    @JvmStatic fun stale(week: Schedule.Week?): Boolean =
        week != null && System.currentTimeMillis() - week.updatedAt >= 24 * 60 * MINUTE

    private suspend fun fetch(context: Context, group: StudyGroup, monday: LocalDate, key: String): Boolean {
        val store = prefs(context)
        RoomScheduleCache.prepare(context)
        return try {
            val reply = ScheduleNetwork.week(group, monday)
            val time = reply.fetchedAt?.let { Instant.parse(it).toEpochMilli() } ?: System.currentTimeMillis()
            val parsed = parse(JSONArray(reply.body), monday, time)
            val before = week(context, group, monday)
            if (group.isTeacher) store.edit().putString("progress_$key",reply.progress).apply()
            val keepTeacherCache = group.isTeacher && before != null && before.lessons.isNotEmpty() &&
                (parsed.lessons.isEmpty() || !offline(context,group,monday))
            if (reply.stale && before != null && (before.updatedAt > time || keepTeacherCache)) {
                store.edit().putBoolean("failed_$key", true).apply()
                RoomScheduleCache.failed(context,key)
                return true
            }
            val edit = store.edit().putString(key, reply.body).putLong("time_$key", time).putBoolean("failed_$key", reply.stale)
            val oldest = Schedule.now().toLocalDate().minusWeeks(53).toString()
            for (saved in store.all.keys) {
                if (saved.startsWith("v3_") && saved.length >= 10 && saved.takeLast(10) < oldest) {
                    edit.remove(saved).remove("time_$saved").remove("failed_$saved").remove("progress_$saved")
                }
            }
            edit.apply()
            RoomScheduleCache.put(context,key,reply.body,time,reply.stale,oldest)
            val primary = StudyGroup.primary(context)
            if (!reply.stale && primary != null && primary.key() == group.key() &&
                monday == Schedule.monday(Schedule.now().toLocalDate())) {
                try { ScheduleNotifications.scheduleChanged(context, before, parsed) }
                catch (error: RuntimeException) { Log.w("Arcotel", "Notification unavailable", error) }
            }
            true
        } catch (error: Exception) {
            Log.w("Arcotel", "Schedule refresh failed", error)
            store.edit().putBoolean("failed_$key", true).remove("progress_$key").apply()
            RoomScheduleCache.failed(context,key)
            false
        }
    }

    private fun parse(raw: JSONArray, monday: LocalDate, updated: Long): Schedule.Week {
        val lessons = LinkedHashMap<String, Schedule.Lesson>()
        for (i in 0 until raw.length()) {
            val row = raw.getJSONObject(i)
            val date = try { LocalDate.parse(row.getString("date")) }
                catch (error: DateTimeException) { throw JSONException("Invalid lesson date") }
            val subject = row.getString("subject")
            if (Schedule.monday(date) != monday || subject.trim().isEmpty()) throw JSONException("Unexpected lesson date or subject")
            val number = row.optInt("number", -1)
            val (start,end) = BellSchedule.resolve(date,number,row.optString("start", ""),row.optString("end", ""))
            val lesson = Schedule.Lesson(date.dayOfWeek.value, number, start, end, subject,
                row.optString("teacher", ""), row.optString("room", ""), row.optString("type", ""),
                row.optJSONArray("groups")?.let { names ->
                    val label = (0 until names.length()).joinToString(", ") { names.getString(it) }
                    if (row.isNull("subgroup")) label else label + " · подгр. " + row.getString("subgroup")
                }.orEmpty())
            lessons[lesson.signature() + "/" + row.optString("subgroup", "")] = lesson
        }
        return Schedule.Week(monday, lessons.values.toList(), updated)
    }
}
