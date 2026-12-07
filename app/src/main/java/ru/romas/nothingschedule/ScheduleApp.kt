package ru.romas.nothingschedule

import android.os.SystemClock
import android.widget.LinearLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

internal fun Int.composeColor() = Color(this)
internal val LocalScheduleTheme = staticCompositionLocalOf<ThemeCatalog.Theme> { error("Missing theme") }

@Composable
internal fun ScheduleApp(activity: MainActivity, state: ScreenState) {
    val r = state.request
    val theme = remember(r.theme) { ThemeCatalog.get(activity,r.theme) }
    val colorScheme = if (theme.light) lightColorScheme(
        primary=theme.accent.composeColor(), onPrimary=theme.onAccent.composeColor(),
        background=theme.app.composeColor(), onBackground=theme.text.composeColor(),
        surface=theme.bg.composeColor(), onSurface=theme.text.composeColor(),
        surfaceVariant=theme.panel.composeColor(), onSurfaceVariant=theme.muted.composeColor(),
        secondaryContainer=theme.active.composeColor(), onSecondaryContainer=theme.text.composeColor(),
        outline=theme.line.composeColor())
    else darkColorScheme(
        primary=theme.accent.composeColor(), onPrimary=theme.onAccent.composeColor(),
        background=theme.app.composeColor(), onBackground=theme.text.composeColor(),
        surface=theme.bg.composeColor(), onSurface=theme.text.composeColor(),
        surfaceVariant=theme.panel.composeColor(), onSurfaceVariant=theme.muted.composeColor(),
        secondaryContainer=theme.active.composeColor(), onSecondaryContainer=theme.text.composeColor(),
        outline=theme.line.composeColor())
    val density = LocalDensity.current
    MaterialTheme(colorScheme=colorScheme) {
        CompositionLocalProvider(LocalScheduleTheme provides theme,
            LocalDensity provides Density(density.density,density.fontScale*r.textScale)) {
            val background = if (theme.isGlass()) Modifier.background(Brush.verticalGradient(listOf(
                theme.app.composeColor(),theme.panel.composeColor(),theme.app.composeColor())))
                else Modifier.background(theme.app.composeColor())
            Column(Modifier.fillMaxSize().then(background).safeDrawingPadding()) {
                when {
                    r.welcomeUntil != 0L -> WelcomePage(activity,r.welcomeUntil)
                    r.primary == null -> {
                        Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center) {
                            ScheduleText("Расписание АКТ",40,true)
                            Spacer(Modifier.height(12.dp))
                            ScheduleText("Выберите учебную группу, чтобы увидеть свои занятия.",18,muted=true)
                            Spacer(Modifier.height(24.dp))
                            ScheduleAction("Выбрать группу",true,Modifier.fillMaxWidth(),activity::chooseInitialGroup)
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                            ScheduleText("⠿",28,true,accent=true)
                            Spacer(Modifier.width(10.dp))
                            ScheduleText(activity.getString(R.string.app_name),12,true,modifier=Modifier.weight(1f),numeric=true)
                            if (r.page == 0) IconButton(onClick={ activity.refresh(true) },modifier=Modifier.semantics { contentDescription="Обновить расписание" }) {
                                ScheduleText("↻",26,true)
                            }
                        }
                        key(r.scrollEpoch) {
                            val scroll = rememberScrollState(r.scrollOffset.coerceAtLeast(0))
                            LaunchedEffect(scroll) { snapshotFlow { scroll.value }.collect { activity.storeScroll(it) } }
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal=20.dp).padding(bottom=22.dp)) {
                                when(r.page) {
                                    0 -> ComposeSchedulePage(activity,state)
                                    1 -> ComposeWidgetsPage(activity,r)
                                    else -> ComposeSettingsPage(activity,r)
                                }
                            }
                        }
                        HorizontalDivider(color=theme.line.composeColor())
                        NavigationBar(containerColor=theme.app.composeColor(),windowInsets=WindowInsets(0,0,0,0)) {
                            val names = listOf("Расписание","Виджеты","Настройки")
                            val marks = listOf("▦","▥","≡")
                            names.forEachIndexed { index,name ->
                                NavigationBarItem(selected=r.page==index,onClick={ activity.switchPage(index) },
                                    icon={ ScheduleText(marks[index],23,true,accent=r.page==index,muted=r.page!=index) },
                                    label={ ScheduleText(name,11,r.page==index) },
                                    colors=NavigationBarItemDefaults.colors(indicatorColor=theme.active.composeColor()))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScheduleText(text: String,size: Int,bold: Boolean=false,muted: Boolean=false,accent: Boolean=false,
    numeric: Boolean=false,modifier: Modifier=Modifier,align: TextAlign?=null) {
    val theme=LocalScheduleTheme.current
    if (theme.isAleksey()) {
        Text(AlekseyTypography.annotated(text),modifier=modifier,fontSize=size.sp,textAlign=align)
        return
    }
    Text(text=text,modifier=modifier,color=when { accent -> theme.accent; muted -> theme.muted; else -> theme.text }.composeColor(),
        fontSize=size.sp,fontWeight=if (bold) FontWeight.Bold else FontWeight.Normal,
        fontFamily=when { theme.index==4 && (numeric||bold) -> FontFamily.Serif; theme.index==0 && numeric -> FontFamily.Monospace; else -> FontFamily.Default },
        textAlign=align)
}

@Composable
internal fun ScheduleAction(text: String,selected: Boolean=false,modifier: Modifier=Modifier,onClick: ()->Unit) {
    val theme=LocalScheduleTheme.current
    Surface(onClick=onClick,modifier=modifier.heightIn(min=48.dp),
        shape=RoundedCornerShape(theme.corner.dp),color=(if (selected) theme.accent else theme.chip).composeColor(),
        contentColor=(if(selected) theme.onAccent else theme.text).composeColor()) {
        Box(Modifier.padding(horizontal=8.dp,vertical=9.dp),contentAlignment=Alignment.Center) {
            if (theme.isAleksey()) ScheduleText(text,13,align=TextAlign.Center)
            else Text(text,fontSize=13.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
        }
    }
}

@Composable
internal fun ScheduleCard(modifier: Modifier=Modifier,active: Boolean=false,onClick: (() -> Unit)?=null,content: @Composable ColumnScope.()->Unit) {
    val theme=LocalScheduleTheme.current
    val shape=RoundedCornerShape(theme.corner.dp)
    val color=(if (active) theme.active else theme.panel).composeColor()
    val body: @Composable ()->Unit = {
        val brush = when {
            theme.isGlass() -> Brush.verticalGradient(listOf(color.copy(alpha=.78f),theme.bg.composeColor()))
            theme.index==4 -> Brush.linearGradient(listOf(Color(0xFF173F56),Color(0xFF10403F),Color(0xFF102933)))
            theme.isAleksey() -> Brush.linearGradient(listOf(color,theme.bg.composeColor()))
            theme.isMikhail() -> Brush.verticalGradient(listOf(color,theme.bg.composeColor()))
            else -> null
        }
        Column((if (brush!=null) Modifier.background(brush) else Modifier).padding(16.dp),content=content)
    }
    val border = if (theme.isAleksey()) BorderStroke(3.dp,theme.line.composeColor()) else null
    if (onClick==null) Surface(modifier=modifier,shape=shape,color=color,border=border,content=body)
    else Surface(onClick=onClick,modifier=modifier,shape=shape,color=color,border=border,content=body)
}

@Composable
private fun WelcomePage(activity: MainActivity,until: Long) {
    var remaining by remember(until) { mutableLongStateOf((until-SystemClock.elapsedRealtime()).coerceAtLeast(0)) }
    LaunchedEffect(until) { while (remaining>0) { delay(100); remaining=(until-SystemClock.elapsedRealtime()).coerceAtLeast(0) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.Center) {
        ScheduleCard(Modifier.fillMaxWidth()) {
            ScheduleText("⠿",34,true,accent=true)
            ScheduleText("Расписание АКТ",36,true)
            Spacer(Modifier.height(12.dp))
            ScheduleText("Сделано с любовью от канала «Ищу тебя АКТ»",20,true)
            Spacer(Modifier.height(16.dp))
            ScheduleText(ProjectWelcome.INVITATION,15,muted=true)
            ScheduleText(ProjectWelcome.CONTACT,18,accent=true,numeric=true)
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick=activity::acceptWelcome,enabled=remaining==0L,modifier=Modifier.fillMaxWidth()) {
            Text(if (remaining==0L) "Окей" else "Окей · ${(remaining+999)/1000} с")
        }
    }
}
