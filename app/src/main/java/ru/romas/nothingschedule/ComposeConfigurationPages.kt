package ru.romas.nothingschedule

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun ComposeSettingsPage(activity: MainActivity,r: ScreenRequest) {
    val theme=LocalScheduleTheme.current
    val ui=remember(r.theme) { ScreenUi(activity,r.theme) }
    val primary=r.primary ?: return
    ScheduleText("Настройки",41,true)
    Spacer(Modifier.height(19.dp))
    var chooser by remember { mutableStateOf("") }
    if (chooser.isNotEmpty()) {
        val mode = chooser
        if (mode == "role") {
            RoleSetup(activity) { chooser = "" }
        } else {
            TeacherPicker(activity, onDismiss = { chooser = "" }) {
                chooser = ""
                activity.showGroup(it,mode == "save")
            }
        }
        return
    }
    Section(if (primary.isTeacher) "Преподаватель" else "Учебная группа")
    ScheduleText(primary.label(),20,true)
    if(primary.program.isNotEmpty()) ScheduleText(primary.program,14,muted=true)
    FullAction("Сменить роль") { chooser = "role" }
    if (primary.isTeacher) FullAction("Выбрать преподавателя") { chooser = "save" }
    else FullAction("Сменить группу"){GroupPicker.show(activity,ui){activity.showGroup(it,true)}}
    if (!primary.isTeacher) FullAction("Сменить подгруппу"){GroupPicker.subgroup(activity,ui,primary){activity.showGroup(it,true)}}
    FullAction("Расписание преподавателя") { chooser = "browse" }
    FullAction("Посмотреть другую группу"){GroupPicker.show(activity,ui){activity.showGroup(it,false)}}
    Spacer(Modifier.height(20.dp))
    Section("Оформление")
    for(i in ThemeCatalog.NAMES.indices) {
        ComposeThemeChoice(i,r.theme==i){activity.selectAppTheme(i)}
        Spacer(Modifier.height(7.dp))
    }
    Spacer(Modifier.height(16.dp))
    Section("Размер текста")
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        listOf("Обычный" to 1f,"Крупнее" to 1.12f,"Большой" to 1.24f).forEach { (name,value) ->
            ScheduleAction(name,r.textScale==value,Modifier.weight(1f)){activity.setTextScale(value)}
        }
    }
    Spacer(Modifier.height(18.dp))
    Section("Автообновление")
    val interval=Preferences.interval(activity)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        listOf("15 мин" to 15,"30 мин" to 30,"1 час" to 60,"Выкл." to 0).forEach { (name,value) ->
            ScheduleAction(name,interval==value,Modifier.weight(1f)){activity.setInterval(value)}
        }
    }
    Spacer(Modifier.height(8.dp))
    ScheduleText("Android выбирает точное время фоновой синхронизации. При открытии расписание можно обновить вручную.",13,muted=true)
    Spacer(Modifier.height(21.dp))
    Section("О приложении")
    val version=remember { runCatching { activity.packageManager.getPackageInfo(activity.packageName,0).versionName }.getOrNull().orEmpty() }
    ScheduleText("Расписание АКТ · $version\nНезависимый студенческий проект",14,muted=true)
    FullAction("Официальное расписание колледжа"){ConfigurationScreen.openSource(activity)}
    FullAction("Поделиться отчётом об ошибке"){ConfigurationScreen.reportIssue(activity,primary)}
    FullAction("Проверить API"){
        ScheduleRepository.checkHealth { message -> activity.runOnUiThread {
            if(!activity.isFinishing && !activity.isDestroyed) Toast.makeText(activity,message,Toast.LENGTH_LONG).show()
        } }
    }
    Spacer(Modifier.height(18.dp))
    Section("Уведомления")
    for((label,key) in listOf("Начало занятий" to ScheduleNotifications.START,"Изменения расписания" to ScheduleNotifications.CHANGE)) {
        Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
            ScheduleText(label,16,modifier=Modifier.weight(1f))
            Switch(checked=Preferences.notification(activity,key),onCheckedChange={activity.toggleNotification(key)})
        }
    }
    if(Build.VERSION.SDK_INT>=31 && Preferences.notification(activity,ScheduleNotifications.START) && !WidgetAlarm.canScheduleExact(activity)) {
        ScheduleText("Android может задержать напоминание. Для уведомлений к началу пары разрешите точные сигналы.",13,muted=true)
        FullAction("Разрешить точное время"){
            activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+activity.packageName)))
        }
    }
    if(!ScheduleNotifications.permitted(activity) && (Preferences.notification(activity,ScheduleNotifications.START) || Preferences.notification(activity,ScheduleNotifications.CHANGE))) {
        FullAction("Открыть разрешения уведомлений"){
            activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,activity.packageName))
        }
    }
    Spacer(Modifier.height(22.dp))
    Section("Связь с автором")
    ScheduleText(ProjectWelcome.INVITATION,14,muted=true)
    Spacer(Modifier.height(8.dp))
    ScheduleAction("Написать "+ProjectWelcome.CONTACT+" в Telegram",true,Modifier.fillMaxWidth()){ProjectWelcome.openTelegram(activity)}
}

@Composable
internal fun ComposeWidgetsPage(activity: MainActivity,r: ScreenRequest) {
    ScheduleText("Виджеты",41,true)
    ScheduleText("Расписание на рабочем столе",15,muted=true)
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        for(size in WidgetUpdater.Size.entries) ScheduleAction(size.label,r.size==size,Modifier.weight(1f)){activity.setSize(size)}
    }
    Spacer(Modifier.height(12.dp))
    ComposeWidgetPreview(r.size,if(r.previewTheme<0)r.theme else ThemeCatalog.normalize(r.previewTheme))
    Spacer(Modifier.height(12.dp))
    FullAction(if(r.previewTheme<0)"Тема · Как в приложении"else"Тема · "+ThemeCatalog.NAMES[ThemeCatalog.normalize(r.previewTheme)],activity::selectPreviewTheme)
    Spacer(Modifier.height(7.dp))
    ScheduleAction("Добавить на рабочий стол",true,Modifier.fillMaxWidth(),activity::pinWidget)
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            ScheduleText("Glance · экспериментально",15,true)
            ScheduleText("Новый рендерер. При проблемах отключите его, чтобы вернуть обычные виджеты.",12,muted=true)
        }
        Switch(checked=Preferences.glanceEnabled(activity),onCheckedChange=activity::setGlanceRenderer)
    }
    val manager=AppWidgetManager.getInstance(activity)
    val installed=remember(r.revision) {
        WidgetUpdater.Size.entries.flatMap { size -> manager.getAppWidgetIds(size.component(activity)).mapIndexed { index,id -> Triple(size,index,id) } }
    }
    if(installed.isNotEmpty()) {
        Spacer(Modifier.height(22.dp))
        Section("Установленные виджеты")
        for((size,index,id) in installed) {
            val theme=Preferences.widgetTheme(activity,id)
            val group=StudyGroup.widget(activity,id)
            val count=installed.count{it.first==size}
            val label=size.label+(if(count>1)" · "+(index+1)else"")+"   "+
                (if(theme<0)"Как в приложении"else ThemeCatalog.NAMES[ThemeCatalog.normalize(theme)])+
                (group?.let{"\n"+it.label()}.orEmpty())+"  ›"
            FullAction(label){activity.openWidget(id)}
        }
    }
}

@Composable
internal fun ComposeWidgetPreview(size: WidgetUpdater.Size,index: Int) {
    val theme=LocalScheduleTheme.current
    val context=LocalContext.current
    val density=LocalDensity.current
    val screenWidth=androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val width=minOf(size.width,maxOf(108,screenWidth-66))
    Surface(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(theme.corner.dp),color=theme.panel.composeColor()) {
        Box(Modifier.fillMaxWidth().padding(10.dp),contentAlignment=Alignment.Center) {
            key(size,index) {
                AndroidView(factory={ ctx ->
                    FrameLayout(ctx).apply {
                        val preview=WidgetUpdater.preview(ctx,size,index).apply(ctx,this)
                        addView(preview,FrameLayout.LayoutParams(-1,-1,Gravity.CENTER))
                    }
                },modifier=Modifier.width(width.dp).height(size.height.dp))
            }
        }
    }
    Spacer(Modifier.height(5.dp))
    ScheduleText(size.title+" · Пример",11,muted=true,numeric=true,modifier=Modifier.fillMaxWidth(),align=TextAlign.Center)
}

@Composable
internal fun ComposeThemeChoice(index:Int,selected:Boolean,onClick:()->Unit) {
    val theme=LocalScheduleTheme.current
    val context=LocalContext.current
    val sample=remember(index){ThemeCatalog.get(context,index)}
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth().heightIn(min=63.dp),
        shape=RoundedCornerShape((theme.corner-4).dp),color=(if(selected)theme.active else theme.bg).composeColor()) {
        Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Surface(modifier=Modifier.width(78.dp).height(47.dp),shape=RoundedCornerShape(sample.corner.dp),color=sample.panel.composeColor()) {
                Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                    if(index==0) {
                        val bitmap=remember(sample.text){ThemeCatalog.clock("08:30",sample.text).asImageBitmap()}
                        Image(bitmap,null,Modifier.width(39.dp).height(12.dp))
                    } else if (sample.isAleksey()) Text(AlekseyTypography.annotated("08:30"))
                    else Text("08:30",color=sample.text.composeColor())
                    Spacer(Modifier.height(3.dp))
                    Surface(Modifier.width(if(index==0)13.dp else 26.dp).height(3.dp),shape=RoundedCornerShape(2.dp),color=sample.accent.composeColor()){}
                }
            }
            Column(Modifier.weight(1f).padding(start=11.dp,end=5.dp)) {
                ScheduleText(ThemeCatalog.NAMES[index],15,true)
                ScheduleText(ThemeCatalog.DESCRIPTIONS[index],11,muted=true)
            }
            if(selected) ScheduleText("✓",18,accent=true)
        }
    }
}

@Composable private fun Section(name:String) { ScheduleText(name,22,true); Spacer(Modifier.height(8.dp)) }
@Composable private fun FullAction(name:String,onClick:()->Unit) {
    ScheduleAction(name,modifier=Modifier.fillMaxWidth(),onClick=onClick)
    Spacer(Modifier.height(6.dp))
}
