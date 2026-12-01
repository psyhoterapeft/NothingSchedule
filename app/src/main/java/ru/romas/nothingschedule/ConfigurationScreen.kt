package ru.romas.nothingschedule

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import java.util.function.IntConsumer

object ConfigurationScreen {
    @JvmStatic fun settings(activity: MainActivity,ui: ScreenUi,body: LinearLayout) {
        body.addView(ui.title("Настройки",41))
        ui.gap(body,19)
        val primary = StudyGroup.primary(activity) ?: return
        section(ui,body,"Учебная группа")
        body.addView(ui.title(primary.label(),20))
        if (primary.program.isNotEmpty()) body.addView(ui.text(primary.program,14,ui.theme.muted,null))
        body.addView(ui.action("Сменить группу",false) { GroupPicker.show(activity,ui) { activity.showGroup(it,true) } })
        ui.gap(body,6)
        body.addView(ui.action("Сменить подгруппу",false) { GroupPicker.subgroup(activity,ui,primary) { activity.showGroup(it,true) } })
        ui.gap(body,6)
        body.addView(ui.action("Посмотреть другую группу",false) { GroupPicker.show(activity,ui) { activity.showGroup(it,false) } })
        ui.gap(body,20)
        section(ui,body,"Оформление")
        for (i in ThemeCatalog.NAMES.indices) {
            body.addView(themeChoice(ui,i,Preferences.theme(activity) == i) { activity.selectAppTheme(i) })
            ui.gap(body,7)
        }
        ui.gap(body,16)
        section(ui,body,"Размер текста")
        val textSizes = ui.row()
        val scale = Preferences.textScale(activity)
        option(ui,textSizes,"Обычный",scale == 1f) { activity.setTextScale(1f) }
        option(ui,textSizes,"Крупнее",scale == 1.12f) { activity.setTextScale(1.12f) }
        option(ui,textSizes,"Большой",scale == 1.24f) { activity.setTextScale(1.24f) }
        body.addView(textSizes)
        ui.gap(body,18)
        section(ui,body,"Автообновление")
        val networkOptions = ui.row()
        val interval = Preferences.interval(activity)
        option(ui,networkOptions,"15 мин",interval == 15) { activity.setInterval(15) }
        option(ui,networkOptions,"30 мин",interval == 30) { activity.setInterval(30) }
        option(ui,networkOptions,"1 час",interval == 60) { activity.setInterval(60) }
        option(ui,networkOptions,"Выкл.",interval == 0) { activity.setInterval(0) }
        body.addView(networkOptions)
        ui.gap(body,8)
        body.addView(ui.text("Android выбирает точное время фоновой синхронизации. При открытии расписание можно обновить вручную.",13,ui.theme.muted,null))
        ui.gap(body,21)
        section(ui,body,"О приложении")
        body.addView(ui.text("Расписание АКТ · " + version(activity) + "\nНезависимый студенческий проект",14,ui.theme.muted,null))
        body.addView(ui.action("Официальное расписание колледжа",false) { openSource(activity) })
        ui.gap(body,6)
        body.addView(ui.action("Поделиться отчётом об ошибке",false) { reportIssue(activity,primary) })
        ui.gap(body,6)
        body.addView(ui.action("Проверить API",false) {
            ScheduleRepository.checkHealth { message ->
                activity.runOnUiThread { Toast.makeText(activity,message,Toast.LENGTH_LONG).show() }
            }
        })
        ui.gap(body,18)
        section(ui,body,"Уведомления")
        toggle(activity,ui,body,"Начало занятий",ScheduleNotifications.START)
        toggle(activity,ui,body,"Изменения расписания",ScheduleNotifications.CHANGE)
        if (Build.VERSION.SDK_INT >= 31 && Preferences.notification(activity,ScheduleNotifications.START) && !WidgetAlarm.canScheduleExact(activity)) {
            body.addView(ui.text("Android может задержать напоминание. Для уведомлений к началу пары разрешите точные сигналы.",13,ui.theme.muted,null))
            body.addView(ui.action("Разрешить точное время",false) {
                activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:" + activity.packageName)))
            })
        }
        if (!ScheduleNotifications.permitted(activity) && (Preferences.notification(activity,ScheduleNotifications.START) ||
                Preferences.notification(activity,ScheduleNotifications.CHANGE))) {
            body.addView(ui.action("Открыть разрешения уведомлений",false) {
                activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,activity.packageName))
            })
        }
        ui.gap(body,22)
        section(ui,body,"Связь с автором")
        body.addView(ui.text(ProjectWelcome.INVITATION,14,ui.theme.muted,null))
        ui.gap(body,8)
        body.addView(ui.action("Написать " + ProjectWelcome.CONTACT + " в Telegram",true) { ProjectWelcome.openTelegram(activity) })
    }

    @JvmStatic fun widgets(activity: MainActivity,ui: ScreenUi,body: LinearLayout,selected: WidgetUpdater.Size,index: Int) {
        body.addView(ui.title("Виджеты",41))
        ui.gap(body,5)
        body.addView(ui.text("Расписание на рабочем столе",15,ui.theme.muted,null))
        ui.gap(body,18)
        val sizes = ui.row()
        for (size in WidgetUpdater.Size.entries) option(ui,sizes,size.label,selected == size) { activity.setSize(size) }
        body.addView(sizes)
        ui.gap(body,12)
        displayPreview(ui,body,selected,index)
        ui.gap(body,12)
        body.addView(ui.action(if (index < 0) "Тема · Как в приложении" else "Тема · " + ThemeCatalog.NAMES[ThemeCatalog.normalize(index)],
            false,activity::selectPreviewTheme))
        ui.gap(body,7)
        body.addView(ui.action("Добавить на рабочий стол",true,activity::pinWidget))
        val manager = AppWidgetManager.getInstance(activity)
        var heading = false
        for (size in WidgetUpdater.Size.entries) {
            val ids = manager.getAppWidgetIds(size.component(activity))
            for ((position,id) in ids.withIndex()) {
                if (!heading) {
                    ui.gap(body,22)
                    section(ui,body,"Установленные виджеты")
                    heading = true
                }
                val theme = Preferences.widgetTheme(activity,id)
                var label = size.label + (if (ids.size > 1) " · " + (position+1) else "") + "   " +
                    (if (theme < 0) "Как в приложении" else ThemeCatalog.NAMES[ThemeCatalog.normalize(theme)])
                StudyGroup.widget(activity,id)?.let { label += "\n" + it.label() }
                body.addView(ui.action(label + "  ›",false) { activity.openWidget(id) })
                ui.gap(body,7)
            }
        }
    }

    @JvmStatic fun displayPreview(ui: ScreenUi,body: LinearLayout,size: WidgetUpdater.Size,index: Int) {
        val selected = if (index < 0) Preferences.theme(ui.context) else index
        val panel = FrameLayout(ui.context)
        panel.background = ui.theme.surface(ui.theme.panel,ui.theme.corner,ui.theme.index != 1)
        ui.pad(panel,10,12,10,12)
        val preview = WidgetUpdater.preview(ui.context,size,selected).apply(ui.context,panel)
        val width = minOf(size.width,maxOf(108,ui.context.resources.configuration.screenWidthDp-66))
        panel.addView(preview,FrameLayout.LayoutParams(ui.dp(width),ui.dp(size.height),Gravity.CENTER))
        body.addView(panel,LinearLayout.LayoutParams(-1,-2))
        ui.gap(body,5)
        val caption = ui.label(size.title + " · Пример",ui.theme.muted)
        caption.gravity = Gravity.CENTER
        body.addView(caption)
    }

    @JvmStatic fun chooseWidgetTheme(activity: Activity,ui: ScreenUi,selected: Int,changed: IntConsumer) =
        chooseWidgetTheme(activity,ui,selected,"Оформление виджета",changed)

    @JvmStatic fun chooseWidgetTheme(activity: Activity,ui: ScreenUi,selected: Int,title: String,changed: IntConsumer) {
        val choices = ui.column()
        ui.pad(choices,15,5,15,10)
        choices.setBackgroundColor(ui.theme.app)
        val scroll = ScrollView(activity)
        scroll.addView(choices)
        val dialog = AlertDialog.Builder(activity,if (ui.theme.light) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title).setView(scroll).setNegativeButton("Отмена",null).create()
        choices.addView(ui.action("Как в приложении",selected < 0) { dialog.dismiss(); changed.accept(-1) })
        ui.gap(choices,6)
        for (i in ThemeCatalog.NAMES.indices) {
            choices.addView(themeChoice(ui,i,selected == i) { dialog.dismiss(); changed.accept(i) })
            ui.gap(choices,6)
        }
        dialog.show()
    }

    private fun themeChoice(ui: ScreenUi,index: Int,selected: Boolean,click: Runnable): View {
        val sample = ThemeCatalog.get(ui.context,index)
        val row = ui.row()
        row.minimumHeight = ui.dp(63)
        ui.pad(row,8,6,9,6)
        row.isSelected = selected
        row.background = ui.ripple(ui.theme.surface(if (selected) ui.theme.active else ui.theme.bg,ui.theme.corner-4,selected))
        val thumb = ui.column()
        thumb.gravity = Gravity.CENTER
        thumb.background = sample.hero()
        row.addView(thumb,LinearLayout.LayoutParams(ui.dp(78),ui.dp(47)))
        if (index == 0) {
            val image = ImageView(ui.context)
            image.setImageBitmap(ThemeCatalog.clock("08:30",sample.text))
            image.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            thumb.addView(image,LinearLayout.LayoutParams(ui.dp(39),ui.dp(12)))
        } else {
            val time = ui.text("08:30",if (index == 1 || index == 4) 17 else 14,sample.text,sample.numeric)
            if (index == 1) {
                ui.pad(time,6,0,6,0)
                time.background = sample.surface(sample.active,12f,false)
            }
            thumb.addView(time)
        }
        val accent = View(ui.context).apply { background = sample.surface(sample.accent,3f,false) }
        val line = LinearLayout.LayoutParams(ui.dp(if (index == 0) 13 else 26),ui.dp(3)).apply { topMargin = ui.dp(3) }
        thumb.addView(accent,line)
        thumb.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val labels = ui.column()
        ui.pad(labels,11,0,5,0)
        labels.addView(ui.text(ThemeCatalog.NAMES[index],15,ui.theme.text,ui.theme.headline))
        labels.addView(ui.text(ThemeCatalog.DESCRIPTIONS[index],11,ui.theme.muted,null))
        ui.grow(row,labels)
        if (selected) row.addView(ui.text("✓",18,ui.theme.accent,null))
        row.setOnClickListener { click.run() }
        return row
    }

    private fun version(activity: Activity): String =
        try { activity.packageManager.getPackageInfo(activity.packageName,0).versionName.orEmpty() }
        catch (_: PackageManager.NameNotFoundException) { "" }
    internal fun openSource(activity: Activity) {
        activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(
            "https://arcotel.ru/studentam/raspisanie-i-grafiki/raspisanie-zanyatiy-studentov-ochnoy-i-vecherney-form-obucheniya")))
    }
    internal fun reportIssue(activity: Activity,group: StudyGroup) {
        val ui = ScreenUi(activity,Preferences.theme(activity))
        val description = EditText(activity).apply { hint = "Что произошло?" }
        AlertDialog.Builder(activity,if (ui.theme.light) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Сообщить об ошибке").setView(description)
            .setNegativeButton("Отмена",null).setPositiveButton("Поделиться") { _,_ ->
                val report = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                    "Ошибка в «Расписании АКТ» " + version(activity) + "\nГруппа: " + group.label() +
                    "\nДата: " + Schedule.now().toLocalDate() + "\nОписание: " + description.text)
                activity.startActivity(Intent.createChooser(report,"Кому отправить отчёт"))
            }.show()
    }
    private fun section(ui: ScreenUi,body: LinearLayout,name: String) {
        body.addView(ui.title(name,22))
        ui.gap(body,8)
    }
    private fun option(ui: ScreenUi,row: LinearLayout,name: String,selected: Boolean,click: Runnable) {
        val params = LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd = ui.dp(4) }
        row.addView(ui.action(name,selected,click),params)
    }
    private fun toggle(activity: MainActivity,ui: ScreenUi,body: LinearLayout,label: String,key: String) {
        val view = Switch(activity).apply {
            text = label
            setTextColor(ui.theme.text)
            isChecked = Preferences.notification(activity,key)
            minHeight = ui.dp(49)
            ui.pad(this,8,5,8,5)
            thumbTintList = ColorStateList.valueOf(ui.theme.accent)
            trackTintList = ColorStateList.valueOf(ui.theme.line)
            setOnCheckedChangeListener { _,_ -> activity.toggleNotification(key) }
        }
        body.addView(view)
    }
}
