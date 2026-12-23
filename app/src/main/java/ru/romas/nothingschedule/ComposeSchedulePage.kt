package ru.romas.nothingschedule

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate

@Composable
internal fun ComposeSchedulePage(activity: MainActivity,state: ScreenState) {
    val r=state.request
    val theme=LocalScheduleTheme.current
    val data=state.schedule
    val group=r.group ?: return
    var detail by remember(r.group.key(),r.tab,r.weekOffset,r.weekDay) { mutableStateOf<Schedule.Lesson?>(null) }
    var staffQuery by remember { mutableStateOf<String?>(null) }
    staffQuery?.let { name ->
        TeacherPicker(activity,initial=name,onDismiss={staffQuery=null}) {
            staffQuery=null
            activity.showGroup(it,false)
        }
    }
    var detailDate by remember { mutableStateOf<LocalDate?>(null) }
    var detailGap by remember { mutableIntStateOf(0) }
    fun open(lesson: Schedule.Lesson,date: LocalDate,gap: Int) { detail=lesson; detailDate=date; detailGap=gap }
    if (r.temporary) ScheduleAction("Вернуться к своему расписанию",modifier=Modifier.fillMaxWidth()) { activity.showGroup(null,false) }
    val date=data?.selected
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            ScheduleText(date?.let { Schedule.capital(it.format(Schedule.WEEKDAY)) } ?: "Расписание",29,true)
            ScheduleText(group.label(),14,muted=true)
        }
        if(date!=null) {
            Spacer(Modifier.width(10.dp))
            Surface(shape=RoundedCornerShape(18.dp),color=theme.active.composeColor()) {
                Column(Modifier.padding(horizontal=15.dp,vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    ScheduleText(date.dayOfMonth.toString(),25,true,accent=true,numeric=true)
                    ScheduleText(date.format(Schedule.DATE).substringAfter(" "),12,true)
                }
            }
        }
    }
    Surface(shape=RoundedCornerShape(28.dp),color=theme.bg.composeColor()) {
        Row(Modifier.fillMaxWidth().padding(4.dp)) {
            listOf("Сегодня","Завтра","Неделя").forEachIndexed { index,name ->
                val selected=r.tab==index
                Box(Modifier.weight(1f).background(if(selected)theme.text.composeColor() else Color.Transparent,CircleShape)
                    .selectable(selected,role=Role.Tab,onClick={activity.setDay(index)}).heightIn(min=48.dp),
                    contentAlignment=Alignment.Center) {
                    Text(name,fontSize=13.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center,
                        color=(if(selected)theme.bg else theme.muted).composeColor())
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    if (data==null) {
        ScheduleCard(Modifier.fillMaxWidth()) { ScheduleText("Загружаем расписание…",21,true) }
        return
    }
    val day=data.day
    if(r.tab==2) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            if (r.weekOffset <= (if (group.isTeacher) -52 else -51)) Spacer(Modifier.width(48.dp))
            else ScheduleAction("‹",modifier=Modifier.width(48.dp)) { activity.moveWeek(-1) }
            if (group.isTeacher) ScheduleAction(data.monday.format(Schedule.DATE) + " – " +
                data.monday.plusDays(6).format(Schedule.DATE) + " · " + data.selected.year + " ▾",
                modifier=Modifier.weight(1f)) { activity.pickTeacherDate(data.selected) }
            else ScheduleText(data.monday.format(Schedule.DATE)+" – "+data.monday.plusDays(6).format(Schedule.DATE),14,
                numeric=true,modifier=Modifier.weight(1f),align=TextAlign.Center)
            if(r.weekOffset < 52) ScheduleAction("›",modifier=Modifier.width(48.dp)) { activity.moveWeek(1) }
            else Spacer(Modifier.width(48.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            for(i in 0..6) {
                val date=data.monday.plusDays(i.toLong())
                ScheduleAction(Schedule.SHORT_DAYS[i]+"\n"+date.dayOfMonth,date==data.selected,Modifier.weight(1f).heightIn(min=56.dp)) {
                    activity.setWeekDay(date)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    val progress = ScheduleRepository.progress(activity,group,data.selected)
    val uncertain = group.isTeacher && (data.offline || (data.stale && r.weekOffset >= 0))
    val message=when {
        progress.isNotEmpty() -> progress
        uncertain -> "Данные неполные или устарели · возможны изменения"
        r.refreshing -> if(day.available()) "Обновляем расписание…" else "Загружаем расписание…"
        data.offline -> if(day.available()) "Офлайн · показано сохранённое расписание" else "Связь с расписанием недоступна"
        data.stale -> "Данные старше суток"
        else -> ""
    }
    if(message.isNotEmpty()) { ScheduleText(message,12,accent=true); Spacer(Modifier.height(8.dp)) }
    if(!day.available()) {
        ScheduleCard(Modifier.fillMaxWidth()) {
            ScheduleText(if(data.offline && !r.refreshing) "Расписание недоступно" else if(r.refreshing) "Загрузка…" else "Нет данных на эту неделю",24,true)
            ScheduleText(if(data.selected.isAfter(data.today)) "Расписание появится, когда его опубликует колледж." else
                "Чтобы загрузить актуальные данные, нажмите кнопку обновления.",14,muted=true)
        }
        return
    }
    if (progress.isNotEmpty() && day.lessons.isEmpty() && data.week?.lessons?.isEmpty() == true) {
        ScheduleCard(Modifier.fillMaxWidth()) {
            ScheduleText("Записей пока нет",20,true)
            ScheduleText("Попробуйте другую дату или обновите расписание позже.",14,muted=true)
        }
        return
    }
    if (uncertain && day.lessons.isEmpty()) {
        ScheduleCard(Modifier.fillMaxWidth()) { ScheduleText("Не все данные получены",20,true) }
        return
    }
    if(r.tab==0) {
        val main=day.primary()
        val upcoming=if(main==null)day.upcoming()else null
        ScheduleCard(Modifier.fillMaxWidth(),onClick=when {
            main!=null -> ({ open(main,day.date,day.breakBefore(main)) })
            upcoming!=null -> ({ open(upcoming,day.dateOf(upcoming),0) })
            else -> null
        }) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(theme.accent.composeColor(),CircleShape))
                Spacer(Modifier.width(8.dp))
                val label=when {
                    day.current.size>1 -> "Идут занятия · "+day.current.size
                    main==null -> "Сводка дня"
                    else -> day.status()
                }
                ScheduleText(label.uppercase(Schedule.RU),12,true,accent=true,numeric=true,modifier=Modifier.weight(1f))
                if(theme.index==0) {
                    val time=day.now.format(Schedule.TIME)
                    val bitmap=remember(time,theme.text){ ThemeCatalog.clock(time,theme.text).asImageBitmap() }
                    Image(bitmap,"Московское время $time",Modifier.width(57.dp).height(17.dp))
                } else ScheduleText(day.now.format(Schedule.TIME),15,true,numeric=true)
            }
            Spacer(Modifier.height(9.dp))
            if(main==null) {
                ScheduleText(day.status(),26,true)
                if(upcoming!=null) {
                    val nextDate=day.dateOf(upcoming)
                    Spacer(Modifier.height(5.dp))
                    ScheduleText("Далее · "+Schedule.capital(nextDate.format(Schedule.WEEKDAY))+", "+upcoming.timeRange()+"\n"+SubjectNames.display(upcoming.subject),15,muted=true)
                }
            } else {
                val shortRoom = main.room.length in 1..5 && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.25f
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        ScheduleText(main.timeRange(),15,muted=true,numeric=true)
                        Spacer(Modifier.height(6.dp))
                        ScheduleText(SubjectNames.display(main.subject),if(theme.index==2)22 else 24,true)
                        val meta = if (shortRoom) main.audience.ifEmpty { main.teacher } else main.meta()
                        if (meta.isNotEmpty()) ScheduleText(meta,14,muted=true)
                    }
                    if (shortRoom) {
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.background(theme.bg.composeColor(),RoundedCornerShape(18.dp)).padding(12.dp),
                            horizontalAlignment=Alignment.CenterHorizontally) {
                            ScheduleText(main.room,if (main.room.length>3) 22 else 30,true,numeric=true)
                            ScheduleText("КАБИНЕТ",10,muted=true,numeric=true)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if(day.current.isNotEmpty()) {
                    val progress = day.progress().coerceIn(0,100)/100f
                    if (theme.index == 0) {
                        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(7.dp)) {
                            val step = size.width / 42
                            repeat(42) { index ->
                                drawRect(if (index < progress * 42) theme.accent.composeColor() else theme.line.composeColor(),
                                    androidx.compose.ui.geometry.Offset(index * step,0f),
                                    androidx.compose.ui.geometry.Size(step * .6f,size.height))
                            }
                        }
                    } else LinearProgressIndicator(progress={progress},
                        modifier=Modifier.fillMaxWidth(),color=theme.accent.composeColor(),trackColor=theme.line.composeColor())
                    Spacer(Modifier.height(8.dp))
                }
                ScheduleText(day.countdown(),15,true,accent=true,numeric=true)
                val next=day.following()
                if(next!=null && day.dateOf(next)==day.date) {
                    Spacer(Modifier.height(9.dp))
                    HorizontalDivider(color=theme.line.composeColor())
                    Spacer(Modifier.height(6.dp))
                    ScheduleText("Далее · "+next.startTime()+" · "+SubjectNames.display(next.subject,true) +
                        (if (next.room.isEmpty()) "" else " · каб. " + next.room),13,muted=true)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if(day.lessons.isNotEmpty()) {
            Surface(shape=RoundedCornerShape(20.dp),color=theme.bg.composeColor()) {
                Column(Modifier.fillMaxWidth().padding(15.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            ScheduleText("Осталось",12,muted=true)
                            ScheduleText("${day.remaining} ${lessonCount(day.remaining)}",20,true)
                        }
                        Column(horizontalAlignment=Alignment.End,modifier=Modifier.weight(1f)) {
                            ScheduleText("Конец занятий",12,muted=true)
                            ScheduleText(day.endTime(),20,true,numeric=true)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        day.lessons.forEach { lesson ->
                            val tint=when {
                                lesson in day.current -> theme.accent
                                day.past(lesson) -> theme.text
                                else -> theme.line
                            }
                            Box(Modifier.weight(1f).height(5.dp).background(tint.composeColor(),CircleShape))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    } else if(day.lessons.isEmpty()) {
        ScheduleCard(Modifier.fillMaxWidth()) {
            ScheduleText("День без занятий",24,true)
            ScheduleText(Schedule.capital(data.selected.format(Schedule.WEEKDAY))+", "+data.selected.format(Schedule.DATE),14,muted=true)
        }
    }
    if(day.lessons.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            ScheduleText(if(r.tab==0)"Пары сегодня" else Schedule.capital(data.selected.format(Schedule.WEEKDAY)),23,true,modifier=Modifier.weight(1f))
            ScheduleText("${day.lessons.size} ${lessonCount(day.lessons.size)}",12,muted=true,numeric=true)
        }
        Spacer(Modifier.height(10.dp))
        for((i,lesson) in day.lessons.withIndex()) {
            if(i>0) Spacer(Modifier.height(7.dp))
            val gap=if(i==0||day.lessons[i-1].start==lesson.start)0 else day.breakBefore(lesson)
            if(gap>0) ScheduleText((if (gap>=90) "Окно" else "Перемена") + " · " + Schedule.duration(gap.toLong()),
                12,muted=gap<90,accent=gap>=90,numeric=true,modifier=Modifier.padding(start=84.dp,bottom=5.dp))
            val current=lesson in day.current
            val next=lesson in day.next
            val past=day.past(lesson)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),verticalAlignment=Alignment.CenterVertically) {
                val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f,1.5f)
                Column(Modifier.width((58*scale).dp)) {
                    ScheduleText(lesson.startTime(),15,true,muted=past,accent=current,numeric=true)
                    ScheduleText(if(lesson.end<0)"—"else Schedule.formatTime(lesson.end),12,muted=true,numeric=true)
                }
                Column(Modifier.width(18.dp).fillMaxHeight(),horizontalAlignment=Alignment.CenterHorizontally) {
                    val line=theme.line.composeColor()
                    Box(Modifier.weight(1f).width(2.dp).background(if(i>0)line else Color.Transparent))
                    Box(Modifier.size(if(current||next)10.dp else 7.dp).background(
                        (if(current||next)theme.accent else if(past)theme.line else theme.muted).composeColor(),CircleShape))
                    Box(Modifier.weight(1f).width(2.dp).background(if(i<day.lessons.lastIndex)line else Color.Transparent))
                }
                Spacer(Modifier.width(8.dp))
                Surface(onClick={open(lesson,day.date,day.breakBefore(lesson))},modifier=Modifier.weight(1f),
                    color=(if(current||next)theme.active else theme.bg).composeColor(),
                    shape=RoundedCornerShape(theme.corner.dp),
                    border=if(current) androidx.compose.foundation.BorderStroke(1.dp,theme.accent.composeColor()) else null) {
                    Column(Modifier.padding(horizontal=15.dp,vertical=13.dp)) {
                        if(current||next) ScheduleText(if(current)"СЕЙЧАС" else "ДАЛЕЕ",11,true,accent=true,numeric=true)
                        ScheduleText(SubjectNames.display(lesson.subject),17,true,muted=past)
                        if(lesson.meta().isNotEmpty()) ScheduleText(lesson.meta(),13,muted=true)
                    }
                }
            }
        }
    }
    data.week?.let {
        Spacer(Modifier.height(15.dp))
        val fetched=Instant.ofEpochMilli(it.updatedAt).atZone(Schedule.ZONE)
        ScheduleText((if (group.isTeacher) "Данные от "+fetched.format(Schedule.DATE)+" · " else "Обновлено в ")+fetched.format(Schedule.TIME)+" · МСК",
            11,muted=true,numeric=true,modifier=Modifier.fillMaxWidth(),align=TextAlign.Center)
    }
    detail?.let { lesson ->
        AlertDialog(onDismissRequest={detail=null},confirmButton={TextButton(onClick={detail=null}){Text("Закрыть")}},
            title={ScheduleText(lesson.subject,24,true)},text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    detailDate?.let { ScheduleText(Schedule.capital(it.format(Schedule.WEEKDAY))+" · "+it.format(Schedule.DATE),12,accent=true) }
                    ScheduleText(lesson.timeRange(),23,numeric=true)
                    for (phase in lesson.phases) {
                        ScheduleText(phase.kind.label + " · " + phase.timeRange(), 14,
                            muted = phase.kind == Schedule.PhaseKind.BREAK, numeric = true)
                    }
                    if(lesson.type.isNotEmpty()) ScheduleText(lesson.type,15,muted=true)
                    if(lesson.room.isNotEmpty()) DetailLine("Кабинет",lesson.room)
                    if (lesson.audience.isNotEmpty()) DetailLine("Группы",lesson.audience)
                    else if(lesson.teacher.isNotEmpty()) {
                        DetailLine("Преподаватель",lesson.teacher)
                        ScheduleAction("Открыть расписание") {
                            detail = null
                            staffQuery=lesson.teacher.substringBefore(" ")
                        }
                    }
                    if(lesson.timed()) DetailLine("Продолжительность",Schedule.duration((lesson.end-lesson.start).toLong()))
                    if(detailGap>0) DetailLine("Перемена до пары",Schedule.duration(detailGap.toLong()))
                }
            })
    }
}
@Composable private fun DetailLine(label:String,value:String) {
    Column { ScheduleText(label,12,muted=true); ScheduleText(value,16) }
}
private fun lessonCount(count:Int)=if(count==1)"пара"else if(count in 2..4)"пары"else"пар"
