package ru.romas.nothingschedule

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class ScreenRequest(
    val page: Int, val tab: Int, val weekOffset: Int, val weekDay: LocalDate?,
    val group: StudyGroup?, val primary: StudyGroup?, val temporary: Boolean,
    val theme: Int, val textScale: Float, val size: WidgetUpdater.Size, val previewTheme: Int,
    val refreshing: Boolean, val welcomeUntil: Long, val scrollEpoch: Int, val scrollOffset: Int,
    val revision: Int
)
data class ScheduleContent(
    val selected: LocalDate, val monday: LocalDate, val today: LocalDate,
    val day: Schedule.Day, val week: Schedule.Week?, val offline: Boolean, val stale: Boolean
)
data class ScreenState(val request: ScreenRequest, val schedule: ScheduleContent? = null)

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {
    private val mutable = MutableStateFlow<ScreenState?>(null)
    val state: StateFlow<ScreenState?> = mutable
    private var renderJob: Job? = null
    private var refreshJob: Job? = null

    fun refresh(group: StudyGroup, date: LocalDate, today: Boolean, result: (Boolean) -> Unit) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val context = getApplication<Application>()
            val ok = ScheduleRepository.refreshAwait(context,group,date,today)
            withContext(Dispatchers.IO) { WidgetAlarm.render(context) }
            result(ok)
        }
    }

    fun render(request: ScreenRequest) {
        renderJob?.cancel()
        val previous = mutable.value
        val same = previous?.request?.let {
            it.page == request.page && it.tab == request.tab && it.weekOffset == request.weekOffset &&
                it.weekDay == request.weekDay && it.group?.key() == request.group?.key()
        } == true
        mutable.value = ScreenState(request, if (same) previous?.schedule else null)
        if (request.page != 0 || request.group == null || request.welcomeUntil != 0L) return
        renderJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val context = getApplication<Application>()
                val now = Schedule.now()
                val today = now.toLocalDate()
                val monday = Schedule.monday(today).plusWeeks(request.weekOffset.toLong())
                val selected = if (request.tab < 2) today.plusDays(request.tab.toLong())
                    else request.weekDay?.takeIf { Schedule.monday(it) == monday } ?: monday
                val week = ScheduleRepository.week(context,request.group,selected)
                val day = if (request.tab == 0) ScheduleRepository.today(context,request.group)
                    else Schedule.Day(week,selected,now)
                ScheduleContent(selected,monday,today,day,week,
                    ScheduleRepository.offline(context,request.group,selected),ScheduleRepository.stale(week))
            }
            if (mutable.value?.request?.revision == request.revision) mutable.value = ScreenState(request,result)
        }
    }
}
