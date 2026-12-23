package ru.romas.nothingschedule

import androidx.compose.foundation.clickable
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
    ScheduleText(group.label() + if (r.tab!=2 && data!=null) " · "+data.selected.format(Schedule.DATE) else "",12,muted=true,numeric=true)
    if (r.temporary) ScheduleAction("Вернуться к своему расписанию",modifier=Modifier.fillMaxWidth()) { activity.showGroup(null,false) }
    ScheduleText(listOf("Сегодня","Завтра","Неделя")[r.tab.coerceIn(0,2)],36,true)
    Spacer(Modifier.height(9.dp))
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        listOf("Сегодня","Завтра","Неделя").forEachIndexed { index,name ->
            ScheduleAction(name,r.tab==index,Modifier.weight(1f)) { activity.setDay(index) }
        }
    }
    Spacer(Modifier.height(17.dp))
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
                ScheduleText(if(day.current.size>1) "Идут занятия · "+day.current.size else day.status(),12,accent=true,numeric=true,modifier=Modifier.weight(1f))
                if(theme.index==0) {
                    val time=day.now.format(Schedule.TIME)
                    val bitmap=remember(time,theme.text){ ThemeCatalog.clock(time,theme.text).asImageBitmap() }
                    Image(bitmap,"Московское время $time",Modifier.width(57.dp).height(17.dp))
                } else ScheduleText(group.name,12,muted=true)
            }
            Spacer(Modifier.height(9.dp))
            if(main==null) {
                ScheduleText(day.status(),24,true)
                if(upcoming!=null) {
                    val nextDate=day.dateOf(upcoming)
                    Spacer(Modifier.height(5.dp))
                    ScheduleText("Далее · "+Schedule.capital(nextDate.format(Schedule.WEEKDAY))+", "+upcoming.timeRange()+"\n"+SubjectNames.display(upcoming.subject),15,muted=true)
                }
            } else {
                val shortRoom = main.room.length in 1..5 && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.25f
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        ScheduleText(main.timeRange(),17,true,numeric=true)
                        Spacer(Modifier.height(6.dp))
                        ScheduleText(SubjectNames.display(main.subject),if(theme.index==2)22 else 24,true)
                        val meta = if (shortRoom) main.audience.ifEmpty { main.teacher } else main.meta()
                        if (meta.isNotEmpty()) ScheduleText(meta,14,muted=true)
                    }
                    if (shortRoom) {
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment=Alignment.End) {
                            ScheduleText(main.room,if (main.room.length>3) 24 else 32,true,numeric=true)
                            ScheduleText("КАБИНЕТ",11,muted=true,numeric=true)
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
        Row(Modifier.fillMaxWidth().padding(10.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                ScheduleText("Осталось",12,muted=true,numeric=true)
                ScheduleText("${day.remaining} ${lessonCount(day.remaining)}",17,numeric=true)
            }
            Column(Modifier.weight(1f)) {
                ScheduleText("Конец занятий",12,muted=true,numeric=true)
                ScheduleText(day.endTime(),17,numeric=true)
            }
        }
        Spacer(Modifier.height(16.dp))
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
                12,muted=gap<90,accent=gap>=90,numeric=true,modifier=Modifier.padding(start=14.dp,bottom=5.dp))
            val current=lesson in day.current
            val next=lesson in day.next
            val past=day.past(lesson)
            Surface(onClick={open(lesson,day.date,day.breakBefore(lesson))},modifier=Modifier.fillMaxWidth(),
                color=(if(current||next)theme.active else if(theme.isMikhail())theme.panel else theme.bg).composeColor(),shape=RoundedCornerShape((theme.corner-3).coerceAtLeast(0f).dp),
                border=if(theme.isMikhail() || theme.isAleksey()) androidx.compose.foundation.BorderStroke(1.dp,theme.line.composeColor()) else null) {
                Row(Modifier.padding(12.dp),verticalAlignment=Alignment.Top) {
                    if(theme.isMikhail() && (current||next)) {
                        Box(Modifier.padding(end=8.dp).width(3.dp).height(32.dp),contentAlignment=Alignment.Center) {
                            Surface(Modifier.fillMaxSize(),shape=RoundedCornerShape(2.dp),color=theme.accent.composeColor()) {}
                        }
                    }
                    Column(Modifier.width(if(theme.isMikhail())64.dp else 76.dp)) {
                        ScheduleText(lesson.startTime(),16,muted=past,numeric=true)
                        ScheduleText(if(lesson.end<0)"—"else Schedule.formatTime(lesson.end),11,muted=true,numeric=true)
                    }
                    if(theme.isMikhail()) {
                        VerticalDivider(Modifier.height(32.dp).padding(end=9.dp),color=theme.line.composeColor())
                    }
                    Column(Modifier.weight(1f)) {
                        ScheduleText(SubjectNames.display(lesson.subject),16,true,muted=past)
                        if(lesson.meta().isNotEmpty()) ScheduleText(lesson.meta(),12,muted=true)
                        val status=when {current->"Сейчас";next->"Следующая";past->"Прошла";else->""}
                        if(status.isNotEmpty()) ScheduleText(status,11,muted=past,accent=current||next,numeric=true)
                    }
                    ScheduleText("›",21,muted=true)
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
