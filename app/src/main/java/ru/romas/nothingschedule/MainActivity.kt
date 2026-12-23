package ru.romas.nothingschedule

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Consumer

class MainActivity : ComponentActivity() {
    companion object {
        private val PAGES = arrayOf("Расписание","Виджеты","Настройки")
        private val ICONS = arrayOf("calendar","widgets","settings")
        private val PIN_REQUEST = AtomicInteger(1000)
    }
    private val model by lazy { ViewModelProvider(this)[ScheduleViewModel::class.java] }
    private var composeAttached = false
    private var renderRevision = 0
    private var scrollEpoch = 0
    private var currentScroll = 0
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        WidgetAlarm.schedule(this)
        draw(false,true)
    }
    private val timer = Handler(Looper.getMainLooper())
    private lateinit var ui: ScreenUi
    private var scroll: ScrollView? = null
    private lateinit var content: LinearLayout
    private var page = 0
    private var dayTab = 0
    private var previewTheme = -1
    private var weekOffset = 0
    private var temporaryGroup: StudyGroup? = null
    private var refreshSequence = 0
    private var welcomeUntil = 0L
    private var welcomeButton: TextView? = null
    private val updateWelcomeButton = Runnable { updateWelcomeButton() }
    private var weekDay: LocalDate? = null
    private var pageOffset = 0
    private var refreshing = false
    private var firstResume = true
    private var size = WidgetUpdater.Size.COMPACT
    private val tick = object: Runnable {
        override fun run() {
            if (page == 0) {
                val group = displayedGroup()
                val monday = Schedule.monday(Schedule.now().toLocalDate()).plusWeeks(weekOffset.toLong())
                if (dayTab == 2 && !refreshing && group?.isTeacher == true && weekOffset >= 0 &&
                    ScheduleRepository.offline(this@MainActivity,group,monday)) refresh(false)
                else draw(false,true)
            }
            timer.postDelayed(this,60000L-Math.floorMod(System.currentTimeMillis(),60000L))
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        onBackPressedDispatcher.addCallback(this, object: OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (welcomeUntil != 0L) return
                when {
                    temporaryGroup != null && page == 0 -> showGroup(null,false)
                    page != 0 -> switchPage(0)
                    dayTab != 0 -> setDay(0)
                    else -> { isEnabled=false; onBackPressedDispatcher.onBackPressed(); isEnabled=true }
                }
            }
        })
        val now = SystemClock.elapsedRealtime()
        if (!Preferences.welcomeAccepted(this)) {
            val saved = state?.getLong("welcomeUntil",now) ?: (now + ProjectWelcome.DURATION_MS)
            welcomeUntil = if (saved > 0 && saved-now <= ProjectWelcome.DURATION_MS) saved else now+ProjectWelcome.DURATION_MS
        }
        if (state != null) {
            page = state.getInt("page")
            dayTab = state.getInt("dayTab")
            weekOffset = state.getInt("weekOffset")
            val date = state.getLong("weekDay",Long.MIN_VALUE)
            if (date != Long.MIN_VALUE) weekDay = LocalDate.ofEpochDay(date)
            size = WidgetUpdater.Size.entries.getOrElse(state.getInt("size")) { WidgetUpdater.Size.COMPACT }
            previewTheme = state.getInt("previewTheme",-1)
            pageOffset = state.getInt("pageOffset")
        }
        StudyGroup.primary(this)
        if (state == null) readWidgetGroup(intent)
        else temporaryGroup = state.getString("temporaryGroupId")?.let { StudyGroup(it,state.getString("temporaryGroupName",it),state.getString("temporaryProgramId",""),state.getString("temporaryProgram",""),state.getString("temporarySubgroup","")) }
        ScheduleRepository.loadCatalog(this) { ok ->
            if (ok) runOnUiThread {
                if (page == 2 && !isDestroyed && !isFinishing) draw(false,true)
            }
        }
        draw(false,false)
        WidgetAlarm.schedule(this)
    }

    private fun readWidgetGroup(intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        temporaryGroup = StudyGroup.widgetOverride(this,id)
        page = 0
        dayTab = 0
        weekOffset = 0
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readWidgetGroup(intent)
        refresh(false)
    }

    override fun onResume() {
        super.onResume()
        if (!firstResume) WidgetAlarm.schedule(this)
        if (firstResume) {
            firstResume = false
            refresh(false)
        } else draw(false,true)
        timer.postDelayed(tick,60000L-Math.floorMod(System.currentTimeMillis(),60000L))
    }

    override fun onPause() {
        timer.removeCallbacks(tick)
        super.onPause()
    }
    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putLong("welcomeUntil",welcomeUntil)
        state.putInt("page",page)
        state.putInt("dayTab",dayTab)
        state.putInt("weekOffset",weekOffset)
        weekDay?.let { state.putLong("weekDay",it.toEpochDay()) }
        state.putInt("size",size.ordinal)
        state.putInt("previewTheme",previewTheme)
        state.putInt("pageOffset",currentScroll)
        temporaryGroup?.let {
            state.putString("temporaryGroupId",it.id)
            state.putString("temporaryGroupName",it.name)
            state.putString("temporaryProgramId",it.programId)
            state.putString("temporaryProgram",it.program)
            state.putString("temporarySubgroup",it.subgroup)
        }
    }
    override fun onDestroy() {
        timer.removeCallbacks(updateWelcomeButton)
        super.onDestroy()
    }
    private fun updateWelcomeButton() {
        val button = welcomeButton ?: return
        val remaining = welcomeUntil-SystemClock.elapsedRealtime()
        val ready = remaining <= 0
        button.isEnabled = ready
        button.alpha = if (ready) 1f else 0.65f
        button.text = if (ready) "Окей" else "Окей · " + ((remaining+999)/1000) + " с"
        if (!ready) timer.postDelayed(updateWelcomeButton,(remaining-1)%1000+1)
    }
    fun acceptWelcome() {
        if (SystemClock.elapsedRealtime() < welcomeUntil) return
        Preferences.acceptWelcome(this)
        welcomeUntil = 0
        welcomeButton = null
        draw(false,false)
    }
    fun switchPage(value: Int) {
        if (page == value) return
        page = value
        draw(true,false)
    }

    private fun draw(animate: Boolean, keepScroll: Boolean) {
        val position = if (keepScroll) currentScroll else pageOffset
        pageOffset = 0
        if (!keepScroll) scrollEpoch++
        ui = ScreenUi(this, Preferences.theme(this))
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false)
        androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
            isAppearanceLightStatusBars = ui.theme.light
            isAppearanceLightNavigationBars = ui.theme.light
        }
        if (Build.VERSION.SDK_INT < 35) {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }
        model.render(ScreenRequest(page,dayTab,weekOffset,weekDay,displayedGroup(),StudyGroup.primary(this),
            isTemporaryGroup(),Preferences.theme(this),Preferences.textScale(this),size,previewTheme,refreshing,
            welcomeUntil,scrollEpoch,position,++renderRevision))
        if (!composeAttached) {
            composeAttached = true
            setContent {
                val state by model.state.collectAsStateWithLifecycle()
                state?.let { ScheduleApp(this,it) }
            }
        }
    }

    fun storeScroll(value: Int) { currentScroll = value }
    fun chooseInitialGroup() {
        GroupPicker.show(this,ui) { group ->
            ConfigurationScreen.chooseWidgetTheme(this,ui,-1,"Оформление приложения") { theme ->
                if (theme >= 0) Preferences.setTheme(this,theme)
                showGroup(group,true)
            }
        }
    }

    fun setDay(day: Int) {
        if (day == dayTab) return
        dayTab = day
        if (day == 2) {
            weekOffset = 0
            weekDay = Schedule.now().toLocalDate()
        }
        draw(true,false)
        refresh(false)
    }
    fun moveWeek(change: Int) {
        val updated = (weekOffset+change).coerceIn(if (displayedGroup()?.isTeacher == true) -52 else -51,52)
        if (updated == weekOffset) return
        weekOffset = updated
        val today = Schedule.now().toLocalDate()
        weekDay = if (updated == 0) today else Schedule.monday(today).plusWeeks(updated.toLong())
        refresh(false)
    }
    fun pickTeacherDate(selected: LocalDate) {
        val today = Schedule.now().toLocalDate()
        val first = Schedule.monday(today)
        val picker = android.app.DatePickerDialog(this,{ _,year,month,day ->
            val date = LocalDate.of(year,month+1,day)
            weekOffset = java.time.temporal.ChronoUnit.WEEKS.between(first,Schedule.monday(date)).toInt()
                .coerceIn(-52,52)
            weekDay = date
            draw(true,false)
            refresh(false)
        },selected.year,selected.monthValue-1,selected.dayOfMonth)
        val zone = java.time.ZoneId.systemDefault()
        picker.datePicker.minDate = first.minusWeeks(52).atStartOfDay(zone).toInstant().toEpochMilli()
        picker.datePicker.maxDate = first.plusWeeks(52).plusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        picker.show()
    }
    fun setWeekDay(date: LocalDate) {
        if (date == weekDay) return
        weekDay = date
        draw(true,false)
    }
    fun displayedGroup(): StudyGroup? = temporaryGroup ?: StudyGroup.primary(this)
    fun isTemporaryGroup() = temporaryGroup != null
    fun showGroup(group: StudyGroup?,save: Boolean) {
        if (save) {
            StudyGroup.select(this,group)
            temporaryGroup = null
            WidgetAlarm.render(this)
        } else temporaryGroup = group
        page = 0
        dayTab = 0
        weekOffset = 0
        weekDay = null
        refresh(false)
    }
    fun refresh(user: Boolean) {
        val group = displayedGroup() ?: return
        var date = Schedule.now().toLocalDate()
        if (dayTab == 1) date = date.plusDays(1)
        if (dayTab == 2) date = Schedule.monday(date).plusWeeks(weekOffset.toLong())
        val sequence = ++refreshSequence
        refreshing = true
        if (page == 0) draw(false,!user)
        model.refresh(group,date,dayTab==0) { ok ->
            if (isDestroyed || isFinishing || sequence != refreshSequence) return@refresh
            refreshing = false
            if (page == 0) draw(false,true)
            if (user && !ok) Toast.makeText(this,"Не удалось обновить расписание",Toast.LENGTH_SHORT).show()
        }
    }
    fun selectAppTheme(choice: Int) {
        Preferences.setTheme(this,choice)
        WidgetAlarm.render(this)
        draw(true,true)
    }
    fun setSize(newSize: WidgetUpdater.Size) {
        size = newSize
        draw(false,true)
    }
    fun selectPreviewTheme() {
        ConfigurationScreen.chooseWidgetTheme(this,ui,previewTheme) { choice ->
            previewTheme = choice
            draw(false,true)
        }
    }
    fun openWidget(id: Int) {
        startActivity(Intent(this,WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id))
    }
    fun pinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        if (!manager.isRequestPinAppWidgetSupported) { showPinHelp(); return }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
        val result = Intent(this,PinResultReceiver::class.java).putExtra(PinResultReceiver.THEME,previewTheme)
        val callback = PendingIntent.getBroadcast(this,PIN_REQUEST.incrementAndGet(),result,flags)
        val preview = Bundle()
        val theme = if (previewTheme < 0) Preferences.theme(this) else previewTheme
        preview.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW,WidgetUpdater.preview(this,size,theme))
        if (!manager.requestPinAppWidget(size.component(this),preview,callback)) showPinHelp()
    }
    private fun showPinHelp() {
        AlertDialog.Builder(this,if (ui.theme.light) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Добавление виджета")
            .setMessage("Удерживайте свободное место на рабочем столе. Откройте виджеты и выберите «Расписание АКТ».")
            .setPositiveButton("Понятно",null).show()
    }
    fun setTextScale(scale: Float) {
        Preferences.setTextScale(this,scale)
        draw(false,true)
    }
    fun setGlanceRenderer(enabled: Boolean) {
        Preferences.setGlanceEnabled(this,enabled)
        WidgetAlarm.render(this)
        draw(false,true)
    }
    fun setInterval(minutes: Int) {
        Preferences.setInterval(this,minutes)
        WidgetAlarm.schedule(this)
        draw(false,true)
    }
    fun toggleNotification(key: String) {
        val enabled = !Preferences.notification(this,key)
        Preferences.setNotification(this,key,enabled)
        if (enabled && Build.VERSION.SDK_INT >= 33 && !ScheduleNotifications.permitted(this) &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (enabled && !ScheduleNotifications.permitted(this)) {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
        }
        WidgetAlarm.schedule(this)
        draw(false,true)
    }
}
