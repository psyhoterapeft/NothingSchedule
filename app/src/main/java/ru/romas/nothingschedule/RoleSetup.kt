package ru.romas.nothingschedule

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun RoleSetup(activity: MainActivity, cancel: (() -> Unit)? = null) {
    var search by rememberSaveable { mutableStateOf(false) }
    val student = StudyGroup.saved(activity,false)
    val teacher = StudyGroup.saved(activity,true)
    val container = if (cancel == null) Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)
        else Modifier.fillMaxWidth()
    Column(container, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(18.dp))
        ScheduleText("АКТ  /  РАСПИСАНИЕ",13,accent=true,numeric=true)
        ScheduleText("Кто вы?",36,true)
        ScheduleText("Роль можно изменить в настройках.",15,muted=true)
        ScheduleCard(Modifier.fillMaxWidth(),onClick={
            cancel?.invoke()
            if (student != null) activity.showGroup(student,true) else activity.chooseInitialGroup()
        }) {
            ScheduleText("Ученик",23,true)
            ScheduleText(student?.label() ?: "Выбрать группу и подгруппу",14,muted=true)
        }
        ScheduleCard(Modifier.fillMaxWidth(),onClick={
            if (teacher == null) search=true else {
                cancel?.invoke()
                activity.showGroup(teacher,true)
            }
        }) {
            ScheduleText("Преподаватель",23,true)
            ScheduleText(teacher?.name ?: "Найти себя по фамилии",14,muted=true)
        }
        if (cancel != null) ScheduleAction("Отмена",onClick=cancel)
    }
    if (search) TeacherPicker(activity,onDismiss={search=false}) {
        search=false
        cancel?.invoke()
        activity.showGroup(it,true)
    }
}

private fun searchKey(name: String) = name.lowercase().filterNot { it.isWhitespace() || it == '.' }

@Composable
internal fun TeacherPicker(activity: android.content.Context, initial: String = "", onDismiss: () -> Unit,
                           select: (StudyGroup) -> Unit) {
    var query by rememberSaveable { mutableStateOf(initial) }
    var attempt by remember { mutableIntStateOf(0) }
    var teachers by remember { mutableStateOf(emptyList<StudyGroup>()) }
    var note by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    val store = remember { SettingsStore.of(activity,"teacher_catalog") }
    LaunchedEffect(attempt) {
        loading=true
        val monday=Schedule.monday(Schedule.now().toLocalDate())
        val choices=linkedMapOf<String,StudyGroup>()
        var partial=false
        for (week in listOf(monday,monday.plusWeeks(1))) {
            val result=withContext(Dispatchers.IO) {
                try {
                    val response=ScheduleNetwork.teachers(week)
                    val json=JSONObject(response.body)
                    json.getJSONArray("teachers")
                    if (!response.stale || !store.contains(week.toString()))
                        store.edit().putString(week.toString(),response.body).apply()
                    json to response.stale
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { JSONObject(store.getString(week.toString(),"{}") ?: "{}") to true }
            }
            partial = partial || result.second
            val list=result.first.optJSONArray("teachers")
            if (list != null) for (i in 0 until list.length()) {
                val row=list.optJSONObject(i) ?: continue
                val id=row.optString("id")
                val name=row.optString("name")
                if (id.isNotBlank() && name.isNotBlank())
                    choices[id]=StudyGroup("teacher:"+id,name,"teacher","","")
            }
            teachers=choices.values.sortedBy { it.name }
        }
        note=if (partial) "Список может быть неполным. Проверьте соединение и обновите." else ""
        loading=false
    }
    val filtered=teachers.filter { searchKey(it.name).contains(searchKey(query)) }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Преподаватель")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query,{query=it},label={Text("Фамилия")},singleLine=true)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (note.isNotEmpty()) Text(note)
            if (!loading && filtered.isEmpty()) Text("Совпадений нет")
            LazyColumn(Modifier.heightIn(max=300.dp)) {
                items(filtered,key={it.id}) { profile ->
                    TextButton(onClick={select(profile)},modifier=Modifier.fillMaxWidth()) { Text(profile.name) }
                }
            }
        }
    },confirmButton={TextButton(enabled=!loading,onClick={attempt++}) {Text("Обновить")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Назад")}})
}
