package com.screentime.feature.apps.ui

import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.Constants
import com.screentime.core.common.getCurrentDayOfWeek
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.domain.model.AppInfo
import com.screentime.feature.apps.repository.AppUsageWithLimit
import com.screentime.core.domain.model.UsageHistory
import com.screentime.core.domain.repository.AppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val appRepository: AppRepository
) : ViewModel() {
    
    // UI State
    private val _appsWithLimits = MutableStateFlow<List<AppUsageWithLimit>>(emptyList())
    val appsWithLimits: StateFlow<List<AppUsageWithLimit>> = _appsWithLimits
    
    private val _totalScreenTime = MutableStateFlow(0L)
    val totalScreenTime: StateFlow<Long> = _totalScreenTime
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading
    
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    
    init {
        loadHomeData()
    }
    
    fun loadHomeData() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            
            try {
                // Todos os apps com launcher (inclui apps do sistema, ex.: YouTube).
                val appsFlow = appRepository.getAllApps()
                val limitsFlow = appRepository.getAllLimits()
                val schedulesFlow = appRepository.getAllSchedules()
                val todayUsageFlow = appRepository.getTodayUsage()
                
                combine(appsFlow, limitsFlow, schedulesFlow, todayUsageFlow) { apps, limits, schedules, usage ->
                    val limitsMap = limits.associateBy { it.packageName }
                    val schedulesMap = schedules.groupBy { it.packageName }
                    val usageMap = usage.associateBy { it.packageName }
                    
                    val todaySchedule = schedulesMap.mapValues { (_, scheds) ->
                        scheds.firstOrNull { it.dayOfWeek == getCurrentDayOfWeek() }
                    }
                    
                    apps.map { app ->
                        val limit = limitsMap[app.packageName]
                        val schedule = todaySchedule[app.packageName]
                        val usage = usageMap[app.packageName] ?: UsageHistory(
                            packageName = app.packageName,
                            date = getTodayStartMillis(),
                            totalForegroundMillis = 0,
                            launchCount = 0
                        )
                        
                        AppUsageWithLimit(
                            usage = usage,
                            limit = limit,
                            todaySchedule = schedule,
                            appInfo = app
                        )
                    }
                        .sortedByDescending { it.usage.totalForegroundMillis }
                }.collect { list ->
                    _appsWithLimits.value = list
                    _totalScreenTime.value = list.sumOf { it.usage.totalForegroundMillis }
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                _error.value = "Erro ao carregar dados: ${e.message}"
                _isLoading.value = false
            }
        }
    }
    
    fun refresh() {
        loadHomeData()
    }
}