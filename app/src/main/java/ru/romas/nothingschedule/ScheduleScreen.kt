package ru.romas.nothingschedule

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import java.time.Instant
import java.time.LocalDate

class ScheduleScreen(private val activity: MainActivity, private val ui: ScreenUi, private val content: LinearLayout) {
    private val theme = ui.theme
    fun show(tab: Int,offset: Int,weekDay: LocalDate?,refreshing: Boolean) {
        val now = Schedule.now()
        val today = now.toLocalDate()
        val monday = Schedule.monday(today).plusWeeks(offset.toLong())
        val selected = if (tab < 2) today.plusDays(tab.toLong())
            else if (weekDay != null && Schedule.monday(weekDay) == monday) weekDay else monday
        val group = activity.displayedGroup() ?: return
        val week = ScheduleRepository.week(activity,group,selected)
        val day = if (tab == 0) ScheduleRepository.today(activity,group) else Schedule.Day(week,selected,now)
        val top = group.label() + if (tab != 2) " · " + selected.format(Schedule.DATE) else ""
        content.addView(ui.label(top,theme.muted))
        if (activity.isTemporaryGroup()) content.addView(ui.action("Вернуться к своей группе",false) { activity.showGroup(null,false) })
        content.addView(ui.title(if (tab == 0) "Сегодня" else if (tab == 1) "Завтра" else "Неделя",if (theme.index == 2) 40 else 47))
        ui.gap(content,9)
        tabs(tab)
        ui.gap(content,17)
        if (tab == 2) weekPicker(monday,selected,offset,week,today)
        val offline = ScheduleRepository.offline(activity,group,selected)
        if (refreshing) message(if (day.available()) "Обновляем расписание…" else "Загружаем расписание…")
        else if (offline) message(if (day.available()) "Офлайн · показано сохранённое расписание" else "Связь с расписанием недоступна")
        if (day.available() && ScheduleRepository.stale(week)) message("Данные старше суток")
        if (!day.available()) {
            empty(if (!refreshing && offline) "Расписание недоступно" else if (refreshing) "Загрузка…" else "Нет данных на эту неделю",
                if (selected.isAfter(today)) "Расписание появится, когда его опубликует колледж."
                else "Чтобы загрузить актуальные данные, нажмите кнопку обновления.")
            return
        }
        if (tab == 0) {
            hero(day)
            ui.gap(content,12)
            summary(day)
            ui.gap(content,23)
        } else if (day.lessons.isEmpty()) {
            empty("День без занятий",Schedule.capital(selected.format(Schedule.WEEKDAY)) + ", " + selected.format(Schedule.DATE))
        }
        if (day.lessons.isEmpty()) {
            footer(week)
            return
        }
        val heading = ui.row()
        ui.grow(heading,ui.title(if (tab == 0) "Пары сегодня" else Schedule.capital(selected.format(Schedule.WEEKDAY)),23))
        heading.addView(ui.label("${day.lessons.size} ${lessonCount(day.lessons.size)}",theme.muted))
        content.addView(heading)
        ui.gap(content,10)
        val list = ui.column()
        if (theme.index == 2) list.background = theme.surface(theme.bg,13f,true)
        for ((i,lesson) in day.lessons.withIndex()) {
            val gap = if (i == 0 || day.lessons[i-1].start == lesson.start) 0 else day.breakBefore(lesson)
            if (i > 0) {
                if (theme.index == 2) ui.rule(list) else ui.gap(list,7)
            }
            if (gap > 0) {
                val rest = ui.label("Перемена · $gap мин",theme.muted)
                ui.pad(rest,15,if (theme.index == 2) 5 else 0,0,5)
                list.addView(rest)
            }
            list.addView(lessonRow(day,lesson))
        }
        content.addView(list)
        footer(week)
    }
    private fun tabs(tab: Int) {
        val row = ui.row()
        row.background = theme.surface(if (theme.index == 1) theme.bg else theme.panel,theme.corner,theme.index == 0)
        ui.pad(row,4,4,4,4)
        val names = arrayOf("Сегодня","Завтра","Неделя")
        for (i in names.indices) {
            val button = ui.action(names[i],tab == i) { activity.setDay(i) }
            button.minHeight = ui.dp(42)
            val fill = if (tab == i) (if (theme.index == 0) theme.text else theme.accent) else Color.TRANSPARENT
            if (tab == i && theme.index == 0) button.setTextColor(theme.app)
            button.background = ui.ripple(theme.surface(fill,if (theme.index == 1) 24f else theme.corner-4,false))
            ui.grow(row,button)
        }
        content.addView(row)
    }
    private fun weekPicker(monday: LocalDate,selected: LocalDate,offset: Int,week: Schedule.Week?,today: LocalDate) {
        val nav = ui.row()
        ui.icon(nav,"back","Предыдущая неделя") { activity.moveWeek(-1) }
        val range = ui.text(monday.format(Schedule.DATE) + " – " + monday.plusDays(6).format(Schedule.DATE),14,theme.text,theme.numeric)
        range.gravity = Gravity.CENTER
        ui.grow(nav,range)
        if (offset < 52) ui.icon(nav,"next","Следующая неделя") { activity.moveWeek(1) }
        else nav.addView(View(activity),LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)))
        content.addView(nav)
        ui.gap(content,8)
        val strip = ui.row()
        for (i in 0..6) {
            val date = monday.plusDays(i.toLong())
            val count = week?.on(date)?.size ?: 0
            val cell = ui.action(Schedule.SHORT_DAYS[i] + "\n" + date.dayOfMonth,selected == date) { activity.setWeekDay(date) }
            cell.minHeight = ui.dp(56)
            ui.pad(cell,0,4,0,4)
            cell.contentDescription = Schedule.capital(date.format(Schedule.WEEKDAY)) + ", " + date.format(Schedule.DATE) +
                (if (date == today) ", сегодня" else "") + (if (week == null) "" else ", $count ${lessonCount(count)}")
            if (selected != date && count == 0) cell.setTextColor(theme.muted)
            val params = LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd = ui.dp(3) }
            strip.addView(cell,params)
        }
        content.addView(strip)
        ui.gap(content,16)
    }
    private fun hero(day: Schedule.Day) {
        val card = ui.column()
        val horizontal = if (theme.index == 2) 15 else 18
        ui.pad(card,horizontal,14,horizontal,15)
        card.background = theme.hero()
        val main = day.primary()
        val upcoming = if (main == null) day.upcoming() else null
        val head = ui.row()
        val status = if (day.current.size > 1) "Идут занятия · " + day.current.size else day.status()
        val badge = ui.label(status,theme.accent)
        if (theme.index == 1 || theme.index == 4 || theme.isGlass()) {
            ui.pad(badge,10,4,10,4)
            badge.background = theme.surface(theme.active,18f,false)
        }
        head.addView(badge)
        ui.grow(head,View(activity))
        if (theme.index == 0) {
            val dots = ImageView(activity)
            val clock = day.now.format(Schedule.TIME)
            dots.setImageBitmap(ThemeCatalog.clock(clock,theme.text))
            dots.contentDescription = "Московское время $clock"
            head.addView(dots,LinearLayout.LayoutParams(ui.dp(57),ui.dp(17)))
        } else head.addView(ui.label(activity.displayedGroup()?.name.orEmpty(),theme.muted))
        card.addView(head)
        ui.gap(card,9)
        if (main == null) {
            head.removeView(badge)
            card.addView(ui.title(day.status(),24))
            if (upcoming != null) {
                val nextDate = day.dateOf(upcoming)
                ui.gap(card,5)
                card.addView(ui.text("Далее · " + Schedule.capital(nextDate.format(Schedule.WEEKDAY)) + ", " +
                    upcoming.timeRange() + "\n" + SubjectNames.display(upcoming.subject),15,theme.muted,null))
                card.setOnClickListener { detail(upcoming,nextDate,0) }
            }
        } else {
            val timeSize = if (theme.isGlass()) 38 else if (theme.index == 2 || theme.index == 3) 24 else 34
            val time = ui.text(main.timeRange(),timeSize,theme.text,theme.numeric)
            val subject = ui.title(SubjectNames.display(main.subject),if (theme.index == 2) 22 else 25)
            val timeFirst = theme.index == 0 || theme.index == 4 || theme.isGlass()
            card.addView(if (timeFirst) time else subject)
            ui.gap(card,if (theme.index == 2) 2 else 5)
            card.addView(if (timeFirst) subject else time)
            ui.gap(card,3)
            if (main.meta().isNotEmpty()) card.addView(ui.text(main.meta(),14,theme.muted,null))
            ui.gap(card,7)
            card.addView(ui.label(day.countdown(),theme.accent))
            if (day.current.isNotEmpty()) {
                ui.gap(card,4)
                val progress = ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    this.progress = day.progress()
                    progressTintList = ColorStateList.valueOf(theme.accent)
                    progressBackgroundTintList = ColorStateList.valueOf(theme.line)
                    contentDescription = "Прошло ${day.progress()}% пары"
                }
                card.addView(progress,LinearLayout.LayoutParams(-1,ui.dp(5)))
            }
            card.setOnClickListener { detail(main,day.date,day.breakBefore(main)) }
            val following = day.following()
            if (following != null && day.dateOf(following) == day.date) {
                ui.gap(card,9); ui.rule(card); ui.gap(card,6)
                card.addView(ui.text("Далее · " + following.startTime() + " · " + SubjectNames.display(following.subject,true),13,theme.muted,null))
            }
        }
        content.addView(card)
    }
    private fun summary(day: Schedule.Day) {
        val row = ui.row()
        if (theme.index == 1 || theme.isGlass()) row.background = theme.surface(theme.panel,theme.corner,false)
        ui.pad(row,12,9,12,9)
        val left = ui.column()
        val right = ui.column()
        left.addView(ui.label("Осталось",theme.muted))
        left.addView(ui.text("${day.remaining} ${lessonCount(day.remaining)}",17,theme.text,theme.numeric))
        right.addView(ui.label("Конец занятий",theme.muted))
        right.addView(ui.text(day.endTime(),17,theme.text,theme.numeric))
        ui.grow(row,left)
        val divider = View(activity).apply { setBackgroundColor(theme.line) }
        val dividerSize = LinearLayout.LayoutParams(ui.dp(1),ui.dp(30)).apply { marginEnd = ui.dp(16) }
        row.addView(divider,dividerSize)
        ui.grow(row,right)
        content.addView(row)
    }
    private fun lessonRow(day: Schedule.Day,lesson: Schedule.Lesson): View {
        val current = day.current.contains(lesson)
        val next = day.next.contains(lesson)
        val past = day.past(lesson)
        val row = ui.row()
        row.gravity = Gravity.TOP
        ui.pad(row,12,9,10,9)
        val color = if (current || next) theme.active else if (theme.index == 2) Color.TRANSPARENT else if (theme.isMikhail()) theme.panel else theme.bg
        row.background = ui.ripple(theme.surface(color,if (theme.index == 2) 0f else theme.corner-3,theme.isMikhail()))
        if (theme.index == 0 || theme.index == 2 || theme.index == 3 || theme.isMikhail()) {
            val marker = View(activity).apply { background = theme.surface(if (current || next) theme.accent else theme.line,2f,false) }
            val rail = LinearLayout.LayoutParams(ui.dp(if (current || next) 3 else 1),ui.dp(32)).apply { marginEnd = ui.dp(9) }
            row.addView(marker,rail)
        }
        val block = ui.column()
        block.addView(ui.text(lesson.startTime(),16,if (past) theme.muted else theme.text,theme.numeric))
        val end = if (lesson.end < 0) "—" else Schedule.formatTime(lesson.end)
        block.addView(ui.text(end,11,theme.muted,theme.numeric))
        if (theme.index == 1) {
            ui.pad(block,9,2,6,2)
            block.background = theme.surface(if (current || next) theme.panel else theme.chip,18f,false)
        }
        val timeParams = LinearLayout.LayoutParams(ui.dp(if (theme.index == 1) 76 else 66),-2).apply { marginEnd = ui.dp(9) }
        row.addView(block,timeParams)
        val words = ui.column()
        words.addView(ui.text(SubjectNames.display(lesson.subject),16,if (past) theme.muted else theme.text,theme.headline))
        if (lesson.meta().isNotEmpty()) words.addView(ui.text(lesson.meta(),12,theme.muted,null))
        val state = when { current -> "Сейчас"; next -> "Следующая"; past -> "Прошла"; else -> "" }
        if (state.isNotEmpty()) words.addView(ui.label(state,if (current || next) theme.accent else theme.muted))
        ui.grow(row,words)
        val arrow = ui.symbol("next",theme.muted)
        val arrowParams = LinearLayout.LayoutParams(ui.dp(19),ui.dp(30)).apply { gravity = Gravity.CENTER_VERTICAL }
        if (theme.index != 2 && theme.index != 0) row.addView(arrow,arrowParams)
        row.setOnClickListener { detail(lesson,day.date,day.breakBefore(lesson)) }
        return row
    }
    private fun detail(lesson: Schedule.Lesson,date: LocalDate,gap: Int) {
        val body = ui.column()
        ui.pad(body,22,8,22,16)
        body.addView(ui.label(Schedule.capital(date.format(Schedule.WEEKDAY)) + " · " + date.format(Schedule.DATE),theme.accent))
        body.addView(ui.title(lesson.subject,27))
        ui.gap(body,9)
        body.addView(ui.text(lesson.timeRange(),23,theme.text,theme.numeric))
        if (lesson.type.isNotEmpty()) body.addView(ui.text(lesson.type,15,theme.muted,null))
        if (lesson.room.isNotEmpty()) detailLine(body,"Кабинет",lesson.room)
        if (lesson.teacher.isNotEmpty()) detailLine(body,"Преподаватель",lesson.teacher)
        if (lesson.timed()) detailLine(body,"Продолжительность",Schedule.duration((lesson.end-lesson.start).toLong()))
        if (gap > 0) detailLine(body,"Перемена до пары",Schedule.duration(gap.toLong()))
        val scroll = ScrollView(activity).apply { setBackgroundColor(theme.app); addView(body) }
        val dialog = AlertDialog.Builder(activity,if (theme.light) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert)
            .setView(scroll).setPositiveButton("Закрыть",null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(if (theme.light) theme.accent else 0xFFE5E5E5.toInt())
    }
    private fun detailLine(body: LinearLayout,label: String,value: String) {
        ui.gap(body,10)
        body.addView(ui.label(label,theme.muted))
        body.addView(ui.text(value,16,theme.text,null))
    }
    private fun empty(title: String,detail: String) {
        val box = ui.column()
        ui.pad(box,17,15,17,17)
        box.background = theme.hero()
        box.addView(ui.title(title,24))
        box.addView(ui.text(detail,14,theme.muted,null))
        content.addView(box)
    }
    private fun message(value: String) {
        val line = ui.text(value,12,theme.accent,null)
        ui.pad(line,0,0,0,8)
        content.addView(line)
    }
    private fun footer(week: Schedule.Week?) {
        if (week == null) return
        val time = Instant.ofEpochMilli(week.updatedAt).atZone(Schedule.ZONE).format(Schedule.TIME)
        ui.gap(content,15)
        val updated = ui.label("Обновлено в $time · МСК",theme.muted)
        updated.gravity = Gravity.CENTER
        content.addView(updated)
    }
    private fun lessonCount(count: Int) = if (count == 1) "пара" else if (count in 2..4) "пары" else "пар"
}
