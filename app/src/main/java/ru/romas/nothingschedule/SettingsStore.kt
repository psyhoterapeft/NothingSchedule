package ru.romas.nothingschedule

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Asynchronous DataStore persistence with a synchronous in-memory snapshot for widget receivers.
 * The old preferences are a compatibility mirror during the upgrade, including a revision
 * so a process killed before the asynchronous write cannot resurrect old settings.
 */
internal object SettingsStore {
    private val stores = HashMap<String, Store>()
    @Synchronized fun of(context: Context, name: String): Store =
        stores.getOrPut(name) { Store(context.applicationContext,name) }
    fun prepare(context: Context) {
        of(context,"appearance")
        of(context,"study_groups")
    }
    class Store(context: Context, name: String) {
        private val revisionKey = "_datastore_revision"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val lock = Any()
        private val legacy = context.getSharedPreferences(name,Context.MODE_PRIVATE)
        private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            context.preferencesDataStoreFile(name + "_v2")
        }
        private val mutable = MutableStateFlow<Map<String,Any>>(legacy.all.mapNotNull { (k,v) -> v?.let { k to it } }.toMap())
        val changes: StateFlow<Map<String,Any>> = mutable
        private val writes = Channel<Map<String,Any>>(Channel.CONFLATED)

        init {
            scope.launch {
                try {
                    val persisted = dataStore.data.first().asMap().mapKeys { it.key.name }
                    val initial = synchronized(lock) {
                        val local = mutable.value
                        if (revision(persisted) > revision(local)) {
                            writeMirror(persisted)
                            mutable.value = persisted
                        }
                        mutable.value
                    }
                    if (initial.isNotEmpty()) persist(initial)
                } catch (error: Exception) { Log.w("Arcotel","Settings migration unavailable",error) }
                for (next in writes) {
                    try { persist(next) }
                    catch (error: Exception) { Log.w("Arcotel","Settings persistence unavailable",error) }
                }
            }
        }
        private fun revision(values: Map<String,Any>) = values[revisionKey] as? Long ?: 0L
        private suspend fun persist(values: Map<String,Any>) {
            dataStore.edit { target ->
                if ((target[longPreferencesKey(revisionKey)] ?: 0L) > revision(values)) return@edit
                target.clear()
                for ((key,value) in values) when(value) {
                    is String -> target[stringPreferencesKey(key)] = value
                    is Int -> target[intPreferencesKey(key)] = value
                    is Boolean -> target[booleanPreferencesKey(key)] = value
                    is Float -> target[floatPreferencesKey(key)] = value
                    is Long -> target[longPreferencesKey(key)] = value
                }
            }
        }
        private fun writeMirror(values: Map<String,Any>) {
            val editor = legacy.edit().clear()
            for ((key,value) in values) when(value) {
                is String -> editor.putString(key,value)
                is Int -> editor.putInt(key,value)
                is Boolean -> editor.putBoolean(key,value)
                is Float -> editor.putFloat(key,value)
                is Long -> editor.putLong(key,value)
            }
            editor.apply()
        }
        fun contains(key: String) = mutable.value.containsKey(key)
        fun getBoolean(key: String,fallback: Boolean) = mutable.value[key] as? Boolean ?: fallback
        fun getInt(key: String,fallback: Int) = mutable.value[key] as? Int ?: fallback
        fun getFloat(key: String,fallback: Float) = mutable.value[key] as? Float ?: fallback
        fun getString(key: String,fallback: String?) = mutable.value[key] as? String ?: fallback
        fun edit() = Editor()
        inner class Editor {
            private val updates = LinkedHashMap<String,Any?>()
            fun putBoolean(key: String,value: Boolean) = apply { updates[key] = value }
            fun putInt(key: String,value: Int) = apply { updates[key] = value }
            fun putFloat(key: String,value: Float) = apply { updates[key] = value }
            fun putString(key: String,value: String?) = apply { updates[key] = value }
            fun remove(key: String) = apply { updates[key] = null }
            fun apply() {
                synchronized(lock) {
                    val next = mutable.value.toMutableMap()
                    for ((key,value) in updates) if (value == null) next.remove(key) else next[key] = value
                    next[revisionKey] = maxOf(System.currentTimeMillis(),revision(next)+1)
                    writeMirror(next)
                    mutable.value = next
                    writes.trySend(next)
                }
            }
        }
    }
}
