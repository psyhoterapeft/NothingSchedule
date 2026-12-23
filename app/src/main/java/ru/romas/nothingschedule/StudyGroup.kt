package ru.romas.nothingschedule

import android.content.Context
import android.content.SharedPreferences

class StudyGroup(
    @JvmField val id: String, @JvmField val name: String, @JvmField val programId: String,
    @JvmField val program: String, @JvmField val subgroup: String
) {
    val isTeacher get() = id.startsWith("teacher:")
    fun withSubgroup(value: String) = StudyGroup(id, name, programId, program, value)
    fun key() = "${id}_$subgroup"
    fun label() = name + if (subgroup.isEmpty()) "" else " · подгруппа $subgroup"

    companion object {
        private val LEGACY = StudyGroup("56999", "ИСС-62", "", "", "")
        private fun prefs(context: Context): SettingsStore.Store = SettingsStore.of(context,"study_groups")

        @JvmStatic @Synchronized fun primary(context: Context): StudyGroup? {
            val store = prefs(context)
            if (!store.contains("initialized")) {
                store.edit().putBoolean("initialized", true).apply()
                if (context.getSharedPreferences("nothing_schedule_cache", Context.MODE_PRIVATE).all.isNotEmpty() ||
                    context.getSharedPreferences("appearance", Context.MODE_PRIVATE).all.isNotEmpty()) {
                    set(context, "primary", LEGACY)
                }
            }
            val group = read(context, "primary")
            if (group != null && group.program.isEmpty()) {
                ScheduleRepository.catalog(context).firstOrNull { it.id == group.id }?.let { return it.withSubgroup(group.subgroup) }
            }
            return group
        }
        @JvmStatic fun widgetOverride(context: Context, id: Int): StudyGroup? = read(context, "widget_$id")
        @JvmStatic fun widget(context: Context, id: Int): StudyGroup? = widgetOverride(context, id) ?: primary(context)
        @JvmStatic fun setWidget(context: Context, id: Int, group: StudyGroup?) = set(context, "widget_$id", group)
        fun roleChosen(context: Context) = prefs(context).getBoolean("role_v4", false)
        fun saved(context: Context, teacher: Boolean): StudyGroup? =
            primary(context)?.takeIf { it.isTeacher == teacher } ?:
                read(context, if (teacher) "last_teacher" else "last_student")

        @JvmStatic fun select(context: Context, group: StudyGroup?) {
            primary(context)?.let { set(context, if (it.isTeacher) "last_teacher" else "last_student", it) }
            set(context, "primary", group)
            prefs(context).edit().putBoolean("role_v4", group != null).apply()
        }

        private fun read(context: Context, key: String): StudyGroup? {
            val store = prefs(context)
            val id = store.getString(key, null) ?: return null
            return StudyGroup(id, store.getString(key + "_name", id) ?: id,
                store.getString(key + "_program_id", "").orEmpty(), store.getString(key + "_program", "").orEmpty(),
                store.getString(key + "_subgroup", "").orEmpty())
        }
        private fun set(context: Context, key: String, group: StudyGroup?) {
            val edit = prefs(context).edit()
            if (group == null) edit.remove(key).remove(key + "_name").remove(key + "_program_id").remove(key + "_program").remove(key + "_subgroup")
            else edit.putString(key, group.id).putString(key + "_name", group.name)
                .putString(key + "_program_id", group.programId).putString(key + "_program", group.program).putString(key + "_subgroup", group.subgroup)
            edit.apply()
        }
    }
}
