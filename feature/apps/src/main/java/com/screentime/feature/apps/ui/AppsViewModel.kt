package com.screentime.feature.apps.ui

import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.Constants
import com.screentime.core.common.getCurrentDayOfWeek
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.data.PinRequest
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.Goal
import com.screentime.feature.apps.repository.AppUsageWithLimit
import com.screentime.core.domain.model.WeeklySchedule
import com.screentime.core.domain.repository.AppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppsViewModel @Inject constructor(
    val appRepository: AppRepository,
    appLockManager: AppLockManager
) : ViewModel() {

    private val pinGuard = PinGuard(appLockManager)
    val pinRequest: StateFlow<PinRequest?> = pinGuard.request

    suspend fun submitPin(pin: String): Boolean = pinGuard.verifyPin(pin)
    suspend fun submitDeviceCredential() = pinGuard.confirmWithDeviceCredential()
    fun cancelPinRequest() = pinGuard.cancel()

    /** Pacotes que estao em alguma meta ativa (programacao travada). */
    val activeGoalPackages: StateFlow<Set<String>> = appRepository.getAllGoals()
        .map { goals ->
            val now = System.currentTimeMillis()
            goals.filter { it.isActiveAt(now) }.flatMap { it.packages }.toSet()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    
    // UI State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery
    
    private val _filterSystemApps = MutableStateFlow(false)
    val filterSystemApps: StateFlow<Boolean> = _filterSystemApps
    
    private val _sortBy = MutableStateFlow(SortBy.USAGE_DESC)
    val sortBy: StateFlow<SortBy> = _sortBy
    
    // Combined filtered apps with limits
    private val _appsWithLimits = MutableStateFlow<List<AppUsageWithLimit>>(emptyList())
    val appsWithLimits: StateFlow<List<AppUsageWithLimit>> = _appsWithLimits
    
    // Loading states
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading
    
    // Selected app for detail
    private val _selectedApp = MutableStateFlow<AppInfo?>(null)
    val selectedApp: StateFlow<AppInfo?> = _selectedApp
    
    init {
        viewModelScope.launch {
            runCatching { appRepository.refreshInstalledApps() }
        }
        loadAppsWithLimits()
    }
    
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }
    
    fun setFilterSystemApps(filter: Boolean) {
        _filterSystemApps.value = filter
    }
    
    fun setSortBy(sort: SortBy) {
        _sortBy.value = sort
    }
    
    fun selectApp(app: AppInfo) {
        _selectedApp.value = app
    }
    
    fun clearSelection() {
        _selectedApp.value = null
    }
    
    private fun loadAppsWithLimits() {
        viewModelScope.launch {
            _isLoading.value = true
            
            // Todos os apps com launcher (inclui apps do sistema, ex.: YouTube).
            // O filtro "ocultar apps do sistema" e aplicado na tela.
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
                    val usage = usageMap[app.packageName] ?: com.screentime.core.domain.model.UsageHistory(
                        packageName = app.packageName,
                        date = com.screentime.core.common.getTodayStartMillis(),
                        totalForegroundMillis = 0,
                        launchCount = 0
                    )
                    
                    com.screentime.feature.apps.repository.AppUsageWithLimit(
                        usage = usage,
                        limit = limit,
                        todaySchedule = schedule,
                        appInfo = app
                    )
                }
                    .filter { appUsage ->
                        _searchQuery.value.isBlank() ||
                            appUsage.label.contains(_searchQuery.value, ignoreCase = true) ||
                            appUsage.usage.packageName.contains(_searchQuery.value, ignoreCase = true)
                    }
                    .sortedByDescending { it.usage.totalForegroundMillis } // default sort
            }.collect { list ->
                _appsWithLimits.value = list
                _isLoading.value = false
            }
        }
    }
    
    // Limit operations (protegidas por PIN e travadas em meta ativa)
    fun setLimit(packageName: String, dailyLimitMillis: Long) {
        if (activeGoalPackages.value.contains(packageName)) return
        viewModelScope.launch {
            val current = appRepository.getLimit(packageName).first()
            val isFirstLimit = current == null || current.dailyLimitMillis <= 0
            val apply = {
                viewModelScope.launch {
                    val limit = AppLimit(
                        packageName = packageName,
                        dailyLimitMillis = dailyLimitMillis,
                        isEnabled = dailyLimitMillis > 0
                    )
                    appRepository.upsertLimit(limit)
                }
                Unit
            }
            if (isFirstLimit) {
                apply()
            } else {
                pinGuard.runOrRequest(
                    title = "Alterar limite",
                    message = "Confirme para alterar o limite diário deste app."
                ) { apply() }
            }
        }
    }
    
    fun removeLimit(packageName: String) {
        if (activeGoalPackages.value.contains(packageName)) return
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Remover limite",
                message = "Confirme para remover o limite diário deste app."
            ) {
                viewModelScope.launch { appRepository.deleteLimit(packageName) }
            }
        }
    }
    
    fun toggleLimitEnabled(packageName: String, enabled: Boolean) {
        if (activeGoalPackages.value.contains(packageName)) return
        viewModelScope.launch {
            val limit: AppLimit? = appRepository.getLimit(packageName).first()
            if (limit == null) return@launch
            val apply = {
                viewModelScope.launch {
                    appRepository.upsertLimit(limit.copy(isEnabled = enabled))
                }
                Unit
            }
            if (enabled) {
                apply()
            } else {
                pinGuard.runOrRequest(
                    title = "Desativar limite",
                    message = "Confirme para desativar o limite diário deste app."
                ) { apply() }
            }
        }
    }
    
    // Weekly schedule operations (protegidas por PIN e travadas em meta ativa)
    fun setWeeklySchedules(packageName: String, schedules: List<WeeklySchedule>, onDone: () -> Unit = {}) {
        if (activeGoalPackages.value.contains(packageName)) return
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Alterar programação",
                message = "Confirme para alterar os limites por dia da semana."
            ) {
                viewModelScope.launch {
                    appRepository.upsertSchedules(schedules)
                    onDone()
                }
            }
        }
    }
    
    fun updateDaySchedule(
        packageName: String,
        dayOfWeek: Int,
        limitMillis: Long,
        isEnabled: Boolean,
        onDone: () -> Unit = {}
    ) {
        if (activeGoalPackages.value.contains(packageName)) return
        viewModelScope.launch {
            val label = appRepository.getApp(packageName).first()?.label ?: packageName
            pinGuard.runOrRequest(
                title = "Alterar programação",
                message = "Confirme para alterar o limite de $label nesse dia da semana."
            ) {
                viewModelScope.launch {
                    val schedule = WeeklySchedule(
                        packageName = packageName,
                        dayOfWeek = dayOfWeek,
                        limitMillis = limitMillis,
                        isEnabled = isEnabled
                    )
                    appRepository.upsertSchedule(schedule)
                    onDone()
                }
            }
        }
    }
    
    fun copyDaySchedule(packageName: String, fromDay: Int, toDay: Int) {
        if (activeGoalPackages.value.contains(packageName)) return
        viewModelScope.launch {
            val label = appRepository.getApp(packageName).first()?.label ?: packageName
            pinGuard.runOrRequest(
                title = "Alterar programação",
                message = "Confirme para copiar a programação para $label."
            ) {
                viewModelScope.launch {
                    val schedule: WeeklySchedule? = appRepository.getSchedule(packageName, fromDay).first()
                    schedule?.let { s ->
                        val copied = s.copy(dayOfWeek = toDay)
                        appRepository.upsertSchedule(copied)
                    }
                }
            }
        }
    }
    
    enum class SortBy {
        USAGE_DESC, USAGE_ASC, NAME_ASC, NAME_DESC, LIMIT_ASC, LIMIT_DESC
    }
}