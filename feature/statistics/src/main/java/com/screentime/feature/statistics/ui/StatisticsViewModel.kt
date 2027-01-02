package com.screentime.feature.statistics.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.Constants
import com.screentime.core.common.getMonthStartMillis
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.common.getWeekStartMillis
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.UsageHistory
import com.screentime.core.domain.repository.AppRepository
import com.screentime.core.domain.repository.SiteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val siteRepository: SiteRepository
) : ViewModel() {

    enum class TimeRange { TODAY, WEEK, MONTH }

    private val _selectedRange = MutableStateFlow(TimeRange.TODAY)
    val selectedRange: StateFlow<TimeRange> = _selectedRange

    private val _totalScreenTime = MutableStateFlow(0L)
    val totalScreenTime: StateFlow<Long> = _totalScreenTime

    private val _averageDaily = MutableStateFlow(0L)
    val averageDaily: StateFlow<Long> = _averageDaily

    private val _mostUsedApp = MutableStateFlow<Pair<AppInfo, Long>?>(null)
    val mostUsedApp: StateFlow<Pair<AppInfo, Long>?> = _mostUsedApp

    private val _topApps = MutableStateFlow<List<Pair<AppInfo, Long>>>(emptyList())
    val topApps: StateFlow<List<Pair<AppInfo, Long>>> = _topApps

    private val _dailyUsage = MutableStateFlow<List<DailyUsage>>(emptyList())
    val dailyUsage: StateFlow<List<DailyUsage>> = _dailyUsage

    private val _weekdayComparison = MutableStateFlow<List<WeekdayUsage>>(emptyList())
    val weekdayComparison: StateFlow<List<WeekdayUsage>> = _weekdayComparison

    private val _blockedSitesCount = MutableStateFlow(0)
    val blockedSitesCount: StateFlow<Int> = _blockedSitesCount

    private val _blockedAttempts = MutableStateFlow(0)
    val blockedAttempts: StateFlow<Int> = _blockedAttempts

    private val _recentAttempts = MutableStateFlow<List<SiteAccessAttempt>>(emptyList())
    val recentAttempts: StateFlow<List<SiteAccessAttempt>> = _recentAttempts

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private var statisticsJob: kotlinx.coroutines.Job? = null

    init {
        loadStatistics()
    }

    fun setTimeRange(range: TimeRange) {
        if (_selectedRange.value == range) return
        _selectedRange.value = range
        loadStatistics()
    }

    private fun loadStatistics() {
        statisticsJob?.cancel()
        statisticsJob = viewModelScope.launch {
            _isLoading.value = true

            val range = _selectedRange.value
            val startDate = when (range) {
                TimeRange.TODAY -> getTodayStartMillis()
                TimeRange.WEEK -> getWeekStartMillis()
                TimeRange.MONTH -> getMonthStartMillis()
            }
            val endDate = System.currentTimeMillis()

            val topAppsFlow = appRepository.getTopApps(10, startDate, endDate)
            val rawUsageFlow = when (range) {
                TimeRange.TODAY -> appRepository.getTodayUsage()
                TimeRange.WEEK -> appRepository.getWeekUsage()
                TimeRange.MONTH -> appRepository.getMonthUsage()
            }
            // Totais e graficos consideram so apps listados no app (mesma base
            // da Home). Launcher, System UI e servicos de sistema ficam de fora
            // para nao inflar o tempo de tela com a tela inicial.
            val usageFlow = combine(appRepository.getAllApps(), rawUsageFlow) { apps, usage ->
                val installed = apps.mapTo(HashSet()) { it.packageName }
                usage.filter { it.packageName in installed }
            }
            val attemptsFlow = siteRepository.getAllAttempts(startDate, endDate)
            val blockedAttemptsFlow = siteRepository.getBlockedAttempts(startDate, endDate)
            val blockedSitesFlow = siteRepository.getEnabledSites()

            combine(
                topAppsFlow,
                usageFlow,
                attemptsFlow,
                blockedAttemptsFlow,
                blockedSitesFlow
            ) { topApps, usage, attempts, blockedAttempts, sites ->
                val totalsByDay = usage
                    .groupBy { it.date }
                    .mapValues { entry -> entry.value.sumOf { it.totalForegroundMillis } }

                val daily = buildDailyUsage(range, startDate, totalsByDay)
                val totalTime = totalsByDay.values.sum()
                val average = if (daily.isEmpty()) 0L else totalTime / daily.size
                val weekday = buildWeekdayUsage(daily)

                StatisticsData(
                    totalScreenTime = totalTime,
                    averageDaily = average,
                    mostUsedApp = topApps.firstOrNull(),
                    topApps = topApps,
                    dailyUsage = daily,
                    weekdayComparison = weekday,
                    blockedSitesCount = sites.size,
                    blockedAttempts = blockedAttempts.size,
                    recentAttempts = attempts.take(20)
                )
            }.collect { data ->
                _totalScreenTime.value = data.totalScreenTime
                _averageDaily.value = data.averageDaily
                _mostUsedApp.value = data.mostUsedApp
                _topApps.value = data.topApps
                _dailyUsage.value = data.dailyUsage
                _weekdayComparison.value = data.weekdayComparison
                _blockedSitesCount.value = data.blockedSitesCount
                _blockedAttempts.value = data.blockedAttempts
                _recentAttempts.value = data.recentAttempts
                _isLoading.value = false
            }
        }
    }

    /** Uma entrada por dia do periodo (dia sem uso entra com 0). */
    private fun buildDailyUsage(
        range: TimeRange,
        startDate: Long,
        totalsByDay: Map<Long, Long>
    ): List<DailyUsage> {
        val today = getTodayStartMillis()
        val cal = Calendar.getInstance()
        var current = startDate
        val days = mutableListOf<DailyUsage>()

        while (current <= today) {
            days.add(DailyUsage(current, totalsByDay[current] ?: 0L))
            cal.timeInMillis = current
            cal.add(Calendar.DAY_OF_MONTH, 1)
            current = cal.timeInMillis
        }

        if (days.isEmpty()) {
            days.add(DailyUsage(today, totalsByDay[today] ?: 0L))
        }
        return days
    }

    /** Media por dia da semana no periodo (0 quando o dia nao apareceu). */
    private fun buildWeekdayUsage(daily: List<DailyUsage>): List<WeekdayUsage> {
        val totals = mutableMapOf<Int, Long>()
        val counts = mutableMapOf<Int, Int>()
        val cal = Calendar.getInstance()

        daily.forEach { day ->
            cal.timeInMillis = day.date
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            totals[dow] = (totals[dow] ?: 0L) + day.totalMillis
            counts[dow] = (counts[dow] ?: 0) + 1
        }

        return Constants.DAYS_OF_WEEK.map { day ->
            val count = counts[day] ?: 0
            val average = if (count > 0) (totals[day] ?: 0L) / count else 0L
            WeekdayUsage(day, Constants.DAY_NAMES[day] ?: "", average)
        }
    }

    data class StatisticsData(
        val totalScreenTime: Long,
        val averageDaily: Long,
        val mostUsedApp: Pair<AppInfo, Long>?,
        val topApps: List<Pair<AppInfo, Long>>,
        val dailyUsage: List<DailyUsage>,
        val weekdayComparison: List<WeekdayUsage>,
        val blockedSitesCount: Int,
        val blockedAttempts: Int,
        val recentAttempts: List<SiteAccessAttempt>
    )

    data class DailyUsage(val date: Long, val totalMillis: Long)

    data class WeekdayUsage(val dayOfWeek: Int, val dayName: String, val totalMillis: Long)
}
