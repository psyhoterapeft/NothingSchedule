package ru.romas.nothingschedule

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

class WidgetConfigActivity : ComponentActivity() {
    private var id = 0
    private var selected by mutableIntStateOf(-1)
    private var group by mutableStateOf<StudyGroup?>(null)
    private var details by mutableStateOf(true)
    private lateinit var size: WidgetUpdater.Size
    private lateinit var ui: ScreenUi

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED)
        val resolved = WidgetUpdater.Size.fromProvider(AppWidgetManager.getInstance(this).getAppWidgetInfo(id))
        if (resolved == null) { finish(); return }
        size = resolved
        selected = state?.getInt("theme") ?: Preferences.widgetTheme(this,id)
        details = state?.getBoolean("details",true) ?: Preferences.showWidgetDetails(this,id)
        group = StudyGroup.widgetOverride(this,id)
        if (state != null && state.getBoolean("groupChanged")) {
            group = state.getString("groupId")?.let { StudyGroup(it,state.getString("groupName",it),state.getString("programId",""),
                state.getString("program",""),state.getString("subgroup","")) }
        }
        ui = ScreenUi(this,Preferences.theme(this))
        WindowCompat.setDecorFitsSystemWindows(window,false)
        WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars = ui.theme.light
            isAppearanceLightNavigationBars = ui.theme.light
        }
        if(Build.VERSION.SDK_INT<35) {
            window.statusBarColor=AndroidColor.TRANSPARENT
            window.navigationBarColor=AndroidColor.TRANSPARENT
        }
        setContent { ConfigPage() }
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putInt("theme",selected)
        state.putBoolean("details",details)
        state.putBoolean("groupChanged",true)
        group?.let {
            state.putString("groupId",it.id)
            state.putString("groupName",it.name)
            state.putString("programId",it.programId)
            state.putString("program",it.program)
            state.putString("subgroup",it.subgroup)
        }
    }

    @Composable private fun ConfigPage() {
        val theme=ui.theme
        val colors=if(theme.light) lightColorScheme(primary=theme.accent.composeColor(),onPrimary=theme.onAccent.composeColor(),
            surface=theme.bg.composeColor(),onSurface=theme.text.composeColor(),background=theme.app.composeColor())
        else darkColorScheme(primary=theme.accent.composeColor(),onPrimary=theme.onAccent.composeColor(),
            surface=theme.bg.composeColor(),onSurface=theme.text.composeColor(),background=theme.app.composeColor())
        val density=LocalDensity.current
        MaterialTheme(colorScheme=colors) {
            CompositionLocalProvider(LocalScheduleTheme provides theme,
                LocalDensity provides Density(density.density,density.fontScale*Preferences.textScale(this))) {
                Column(Modifier.fillMaxSize().background(theme.app.composeColor()).safeDrawingPadding()
                    .verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    ScheduleText("Виджет "+size.label,36,true)
                    ComposeWidgetPreview(size,if(selected<0)theme.index else ThemeCatalog.normalize(selected))
                    Spacer(Modifier.height(6.dp))
                    var picking by remember { mutableStateOf(false) }
                    ScheduleText(group?.label() ?: "Основное расписание",17,true)
                    ScheduleAction("Выбрать преподавателя",modifier=Modifier.fillMaxWidth()) { picking=true }
                    if (picking) TeacherPicker(this@WidgetConfigActivity,onDismiss={picking=false}) {
                        group=it
                        picking=false
                    }
                    ScheduleAction("Выбрать группу",modifier=Modifier.fillMaxWidth()) {
                        GroupPicker.show(this@WidgetConfigActivity,ui){group=it}
                    }
                    if(group!=null) ScheduleAction("Использовать основное расписание",modifier=Modifier.fillMaxWidth()){group=null}
                    ScheduleAction(if(selected<0)"Тема · Как в приложении"else"Тема · "+ThemeCatalog.NAMES[ThemeCatalog.normalize(selected)],
                        modifier=Modifier.fillMaxWidth()) {
                        ConfigurationScreen.chooseWidgetTheme(this@WidgetConfigActivity,ui,selected){selected=it}
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        ScheduleText(if(size==WidgetUpdater.Size.COMPACT)"Показывать детали пары"else"Показывать детали и следующую пару",
                            15,modifier=Modifier.weight(1f))
                        Switch(checked=details,onCheckedChange={details=it})
                    }
                    ScheduleAction("Сохранить",true,Modifier.fillMaxWidth(),::save)
                    ScheduleAction("Отмена",modifier=Modifier.fillMaxWidth(),onClick=::finish)
                }
            }
        }
    }
    private fun save() {
        Preferences.setWidgetTheme(this,id,selected)
        val manager=AppWidgetManager.getInstance(this)
        StudyGroup.setWidget(this,id,group)
        Preferences.setWidgetDetails(this,id,details)
        WidgetUpdater.update(this,manager,id,size)
        WidgetAlarm.schedule(this)
        ScheduleRepository.refresh(this,StudyGroup.widget(this,id),Schedule.now().toLocalDate()) { WidgetAlarm.render(applicationContext) }
        setResult(RESULT_OK,Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id))
        finish()
    }
}
