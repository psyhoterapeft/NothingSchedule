package ru.romas.nothingschedule

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate

object WidgetUpdater {
    enum class Size(
        @JvmField val key: String, @JvmField val label: String, @JvmField val title: String,
        @JvmField val provider: Class<*>, @JvmField val width: Int, @JvmField val height: Int
    ) {
        COMPACT("compact", "2×2", "Ближайшая пара", CompactWidgetProvider::class.java, 136,132),
        WIDE("wide", "4×2", "Текущая и следующая", WideWidgetProvider::class.java,290,134),
        FULL("full", "4×4", "Расписание дня", FullWidgetProvider::class.java,290,266);
        fun component(context: Context) = ComponentName(context, provider)
        companion object {
            @JvmStatic fun fromProvider(info: AppWidgetProviderInfo?): Size? =
                info?.let { value -> entries.firstOrNull { it.provider.name == value.provider.className } }
        }
    }

    @JvmStatic fun hasWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return Size.entries.any { manager.getAppWidgetIds(it.component(context)).isNotEmpty() }
    }
    @JvmStatic fun refresh(context: Context, pending: BroadcastReceiver.PendingResult?, force: Boolean) {
        val app = context.applicationContext
        ScheduleRepository.refreshWidgetsAndPrimary(app) {
            try { WidgetAlarm.render(app) } finally { pending?.finish() }
        }
    }
    @JvmStatic fun groups(context: Context): List<StudyGroup> {
        val groups = LinkedHashMap<String, StudyGroup>()
        StudyGroup.primary(context)?.let { groups[it.key()] = it }
        val manager = AppWidgetManager.getInstance(context)
        for (size in Size.entries) for (id in manager.getAppWidgetIds(size.component(context))) {
            StudyGroup.widget(context,id)?.let { groups[it.key()] = it }
        }
        return groups.values.toList()
    }
    @JvmStatic fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (size in Size.entries) for (id in manager.getAppWidgetIds(size.component(context))) update(context,manager,id,size)
    }
    @JvmStatic fun update(context: Context, manager: AppWidgetManager, id: Int, size: Size) {
        val group = StudyGroup.widget(context,id)
        val day = ScheduleRepository.widgetDay(context,group)
        val options = manager.getAppWidgetOptions(id)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,size.height)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,size.width)
        val index = Preferences.widgetTheme(context,id).let { if (it < 0) Preferences.theme(context) else it }
        val theme = ThemeCatalog.get(context,index)
        val showDetails = Preferences.showWidgetDetails(context,id)
        val views = build(context,size,theme,day,false,width,height,group,showDetails)
        if (!showDetails) {
            views.setViewVisibility(R.id.widget_meta,View.GONE)
            if (size != Size.COMPACT) views.setViewVisibility(R.id.widget_following,View.GONE)
        }
        val open = Intent(context,MainActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context,id,open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        val refresh = Intent(context,RefreshReceiver::class.java).setAction(RefreshReceiver.ACTION_REFRESH).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
        views.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(context,id,refresh,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        // Reuse existing status line and icon: no extra height in compact widgets.
        setLabel(theme,views,R.id.widget_refresh,"↻")
        views.setContentDescription(R.id.widget_refresh,"Обновить расписание")
        WidgetRefreshFeedback.phase(id)?.let { phase ->
            setLabel(theme,views,R.id.widget_refresh,phase.glyph)
            views.setContentDescription(R.id.widget_refresh,phase.description)
            setLabel(theme,views,R.id.widget_status,phase.label)
        }
        GlanceWidgetRenderer.publish(context,manager,id,views,width,height)
    }
    @JvmStatic fun preview(context: Context,size: Size,theme: Int): RemoteViews {
        val date = LocalDate.of(2026,12,1)
        val sample = date.atTime(11,25).atZone(Schedule.ZONE)
        val lessons = listOf(
            Schedule.Lesson(2,1,"08:30","10:05","Информатика","Беляева А.В.","401",""),
            Schedule.Lesson(2,2,"10:25","12:00","Математика","Лобанова Л.В.","414",""),
            Schedule.Lesson(2,3,"12:40","14:15","Биология","Москвичева Ю.А.","226",""),
            Schedule.Lesson(2,4,"14:25","16:00","Русский язык","Новикова Е.Н.","230",""))
        val day = Schedule.Day(Schedule.Week(Schedule.monday(date),lessons,sample.toInstant().toEpochMilli()),date,sample)
        return build(context,size,theme,day,true,size.width,size.height)
    }
    @JvmStatic fun build(context: Context,size: Size,index: Int,day: Schedule.Day,preview: Boolean,width: Int,height: Int): RemoteViews =
        build(context,size,ThemeCatalog.get(context,index),day,preview,width,height,null)
    private fun build(context: Context,size: Size,theme: ThemeCatalog.Theme,day: Schedule.Day,preview: Boolean,width: Int,height: Int,group: StudyGroup?,showDetails: Boolean = true): RemoteViews {
        val views = RemoteViews(context.packageName,theme.res("layout",size.key))
        val compact = size == Size.COMPACT
        val tight = height < 123 || compact && width < 122 || !preview && context.resources.configuration.fontScale > 1.18f
        val offline = !preview && ScheduleRepository.offline(context,group,day.date)
        val stale = !preview && ScheduleRepository.stale(day.week)
        val primary = day.primary()
        val upcoming = if (primary == null) day.upcoming() else null
        val originalSubject = primary?.subject ?: upcoming?.subject
        var subject = originalSubject?.let { SubjectNames.display(it, compact || tight) } ?: day.status()
        val groupName = if (group != null) group.name + if (group.subgroup.isEmpty()) "" else "/" + group.subgroup
            else if (preview) "Пример" else ""
        var status = day.status()
        val nextStudyDay = day.date.isAfter(day.now.toLocalDate())
        when {
            nextStudyDay && primary != null ->
                status = "Далее · " + Schedule.SHORT_DAYS[day.date.dayOfWeek.value - 1]
            primary == null && upcoming != null -> status = (if (day.finished()) "Пары окончены" else "Без занятий") + " · далее"
            primary == null && day.available() -> status = groupName
            !day.available() -> {
                status = if (group == null && !preview) "Выберите группу" else if (offline) "Связь недоступна" else "Загрузка…"
                subject = if (offline) "Нет расписания" else "Расписание"
            }
            day.current.size > 1 -> status = "Идут пары · " + day.current.size
        }
        if (compact && (offline || stale) && day.available()) {
            status = (if (offline) "Офлайн" else "Кэш") + " · " +
                if (primary == null) groupName else if (day.current.isEmpty()) "Далее" else "Идёт"
        }
        if (group?.isTeacher == true && (offline || stale)) {
            status = "Данные неполные"
            if (primary == null) subject = "Проверьте расписание"
        } else if (size != Size.FULL && groupName.isNotEmpty() && !status.contains(groupName)) status = "$groupName · $status"
        setLabel(theme,views,R.id.widget_status,if (theme.index == 0) status.uppercase(Schedule.RU) else status)
        setLabel(theme,views,R.id.widget_subject,subject)
        views.setContentDescription(R.id.widget_subject, originalSubject ?: subject)
        applySizing(context,views,size,width,height,theme,subject)
        val display = primary ?: upcoming
        text(theme,views,R.id.widget_time,display?.timeRange().orEmpty())
        val compactRoom = compact && showDetails && display != null && display.room.length in 1..5
        text(theme,views,R.id.widget_meta,display?.meta().orEmpty())
        if (compactRoom && !tight) {
            views.setTextViewTextSize(R.id.widget_meta,TypedValue.COMPLEX_UNIT_SP,13f)
            views.setTextColor(R.id.widget_meta,theme.text)
        }
        if (size == Size.FULL) {
            setLabel(theme,views,R.id.widget_date,Schedule.capital(day.date.format(Schedule.WEEKDAY)) + " · " + day.date.format(Schedule.DATE) +
                if (groupName.isEmpty()) "" else " · $groupName")
        }
        val remaining = day.targetMillis() - day.now.toInstant().toEpochMilli()
        val live = primary != null && !preview && remaining > 0
        views.setViewVisibility(R.id.widget_timer,if (live) View.VISIBLE else View.GONE)
        views.setChronometerCountDown(R.id.widget_timer,true)
        val timerFormat = if (day.current.isNotEmpty()) "До конца %s" else if (compact && (tight || remaining >= 3600000)) "Через %s" else "До начала %s"
        views.setChronometer(R.id.widget_timer,SystemClock.elapsedRealtime() + if (live) remaining else 0L,timerFormat,live)
        val label = if (upcoming != null) "Далее · " + Schedule.SHORT_DAYS[upcoming.day - 1] else day.countdown()
        text(theme,views,R.id.widget_countdown,if (live) "" else label)
        views.setViewVisibility(R.id.widget_progress,if (day.current.isEmpty()) View.GONE else View.VISIBLE)
        views.setProgressBar(R.id.widget_progress,100,day.progress(),false)
        if (!compact) {
            val following = if (primary == null || !showDetails) null else day.following()
            val followingText = if (following == null) "" else "Далее  " +
                (if (day.dateOf(following) == day.date) "" else Schedule.SHORT_DAYS[following.day - 1] + " ") +
                following.startTime() + (if (following.room.isEmpty()) "" else " · каб. " + following.room) +
                " · " + SubjectNames.display(following.subject, true)
            val updatedText = if (group?.isTeacher == true && (offline || stale)) "Возможны изменения" else if (offline) (if (day.available()) "Офлайн · из кэша" else "") else if (stale) "Данные старше суток" else ""
            text(theme,views,R.id.widget_following,followingText)
            if (size == Size.WIDE && followingText.isNotEmpty() && updatedText.isNotEmpty()) {
                // Keep the 4×2 layout to one bottom line; move freshness into the status line.
                val freshness = if (offline) "офлайн" else "кэш"
                val compactStatus = if (group?.isTeacher == true) status else "$status · $freshness"
                setLabel(theme,views,R.id.widget_status,if (theme.index == 0) compactStatus.uppercase(Schedule.RU) else compactStatus)
                text(theme,views,R.id.widget_updated,"")
            } else {
                text(theme,views,R.id.widget_updated,updatedText)
            }
        }
        if (size == Size.FULL) bindRows(context,views,theme,day,width,height)
        return views
    }
    // One responsive typography policy shared by all widget themes.
    private fun applySizing(context: Context, views: RemoteViews, size: Size, width: Int, height: Int, theme: ThemeCatalog.Theme, subject: String) {
        val compact = size == Size.COMPACT
        val wide = size == Size.WIDE
        val full = size == Size.FULL
        val font = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val effectiveHeight = height / font
        val effectiveWidth = width / font
        val baseScale = if (compact) minOf(effectiveHeight / 132f, effectiveWidth / 136f).coerceIn(0.76f,1.42f)
            else if (full) minOf(effectiveHeight / 266f, effectiveWidth / 290f).coerceIn(0.76f,1.32f)
            else minOf(effectiveHeight / 134f,effectiveWidth / 290f).coerceIn(0.73f,1.50f)
        // The 4×2 widget has less vertical room; keep its typography and padding slightly tighter.
        val scale = (baseScale * if (wide) 0.92f else 1f).coerceIn(0.70f,1.38f)
        fun textSize(id: Int, base: Float) = views.setTextViewTextSize(id,TypedValue.COMPLEX_UNIT_SP,base * scale)
        val pad = if (compact) (7f * scale).coerceIn(5f,11f) else (10f * scale).coerceIn(7f,15f)
        val px = (pad * context.resources.displayMetrics.density).toInt()
        views.setViewPadding(R.id.widget_root,px,px,px,px)
        textSize(R.id.widget_status,if (compact) 11f else 12f)
        textSize(R.id.widget_refresh,18f)
        val subjectBase = if (compact) 17f else if (full) 22f else if (theme.index == 1) 26f else 25f
        val longSubject = if (subject.length > (if (compact) 20 else 30)) 0.88f else 1f
        textSize(R.id.widget_subject,subjectBase * longSubject)
        textSize(R.id.widget_meta,if (compact) 11f else 13f)
        textSize(R.id.widget_timer,if (compact) 11f else 13f)
        textSize(R.id.widget_countdown,if (compact) 11f else 13f)
        textSize(R.id.widget_updated,if (wide) maxOf(8.5f,10f * scale) else 10f)
        if (!compact) textSize(R.id.widget_following,13f)
        if (full) textSize(R.id.widget_date,12f)
        // The range uses TextView's autosize, so all digits stay visible at narrow widths.
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val timeHeight = (if (compact) 25f else if (full) 31f else 34f) * scale * font
            views.setViewLayoutHeight(R.id.widget_time,timeHeight,TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_refresh,(22f * scale * font).coerceAtLeast(18f),TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    private fun bindRows(context: Context,views: RemoteViews,theme: ThemeCatalog.Theme,day: Schedule.Day,width: Int,height: Int) {
        views.removeAllViews(R.id.widget_rows)
        val font = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val rowScale = minOf(height / (266f * font),width / (290f * font)).coerceIn(0.76f,1.32f)
        val header = (if (day.primary() == null) 103f else 122f) * rowScale * font
        val detailed = height / font >= 265 && width / font >= 260 && day.lessons.size * 36f * rowScale * font <= height - header
        val rowHeight = maxOf(23f,(if (detailed) 32f else 24f) * rowScale * font)
        val available = maxOf(1,((height-header)/rowHeight).toInt())
        val overflow = day.lessons.size > available
        val count = minOf(day.lessons.size,if (overflow) available - 1 else available)
        for (lesson in day.lessons.take(count)) {
            val row = RemoteViews(context.packageName,theme.res("layout","widget_row"))
            setLabel(theme,row,R.id.widget_row_time,lesson.timeRange())
            val right = if (detailed) "" else listOf(lesson.audience,lesson.room)
                .filter { it.isNotEmpty() }.joinToString(" · ")
            setLabel(theme,row,R.id.widget_row_subject,SubjectNames.display(lesson.subject,true) +
                if (right.isEmpty()) "" else " · $right")
            row.setContentDescription(R.id.widget_row_subject,lesson.subject)
            row.setTextViewTextSize(R.id.widget_row_time,TypedValue.COMPLEX_UNIT_SP,11f * rowScale)
            row.setTextViewTextSize(R.id.widget_row_subject,TypedValue.COMPLEX_UNIT_SP,14f * rowScale)
            row.setTextViewTextSize(R.id.widget_row_meta,TypedValue.COMPLEX_UNIT_SP,10f * rowScale)
            if (detailed) text(theme,row,R.id.widget_row_meta,lesson.meta())
            val selected = day.current.contains(lesson) || day.current.isEmpty() && day.next.contains(lesson)
            if (selected) row.setInt(R.id.widget_row,"setBackgroundResource",theme.res("drawable","selected"))
            if (day.past(lesson)) row.setTextColor(R.id.widget_row_subject,theme.muted)
            views.addView(R.id.widget_rows,row)
        }
        if (overflow) {
            val row = RemoteViews(context.packageName,theme.res("layout","widget_row"))
            text(theme,row,R.id.widget_row_time,"")
            setLabel(theme,row,R.id.widget_row_subject,"Ещё в приложении · " + (day.lessons.size - count))
            views.addView(R.id.widget_rows,row)
        }
    }
    private fun setLabel(theme: ThemeCatalog.Theme,views: RemoteViews,id: Int,value: String) {
        views.setTextViewText(id,if (theme.isAleksey()) AlekseyTypography.styled(value) else value)
    }
    private fun text(theme: ThemeCatalog.Theme,views: RemoteViews,id: Int,value: String) {
        setLabel(theme,views,id,value)
        views.setViewVisibility(id,if (value.isEmpty()) View.GONE else View.VISIBLE)
    }
}
