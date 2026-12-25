package com.screentime.feature.apps.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.getTodayEndMillis
import com.screentime.core.common.getWeekStartMillis
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.data.PinRequest
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.Goal
import com.screentime.core.domain.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Estado de uma meta pronto para a UI (com apps resolvidos e uso da semana). */
data class GoalUi(
    val goal: Goal,
    val apps: List<AppInfo>,
    val weeklyUsedMillis: Long,
    val isActive: Boolean
) {
    val remainingMillis: Long
        get() = (goal.weeklyLimitMillis - weeklyUsedMillis).coerceAtLeast(0L)

    val progress: Float
        get() = if (goal.weeklyLimitMillis > 0) {
            (weeklyUsedMillis.toFloat() / goal.weeklyLimitMillis).coerceIn(0f, 1f)
        } else 0f

    val isOverLimit: Boolean
        get() = isActive && weeklyUsedMillis >= goal.weeklyLimitMillis

    val appNames: String
        get() = apps.joinToString(", ") { it.label }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val appLockManager: AppLockManager
) : ViewModel() {

    private val pinGuard = PinGuard(appLockManager)
    val pinRequest: StateFlow<PinRequest?> = pinGuard.request

    suspend fun submitPin(pin: String): Boolean = pinGuard.verifyPin(pin)
    suspend fun submitDeviceCredential() = pinGuard.confirmWithDeviceCredential()
    fun cancelPinRequest() = pinGuard.cancel()

    /** Protecao por PIN ativa (necessaria para criar metas). */
    val pinLockEnabled: StateFlow<Boolean> = appLockManager.lockEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val allApps: StateFlow<List<AppInfo>> = appRepository.getAllApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Pacotes que ja estao em alguma meta ativa (nao podem entrar em outra). */
    val activeGoalPackages: StateFlow<Set<String>> = appRepository.getAllGoals()
        .map { goals ->
            val now = System.currentTimeMillis()
            goals.filter { it.isActiveAt(now) }.flatMap { it.packages }.toSet()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /**
     * Todas as metas com o uso semanal somado dos seus apps. Metas ativas
     * observam o uso da semana atual; concluidas ficam com uso 0.
     */
    val goalUis: StateFlow<List<GoalUi>> =
        combine(appRepository.getAllGoals(), appRepository.getAllApps()) { goals, apps ->
            goals to apps
        }
            .flatMapLatest { (goals, apps) -> buildGoalUis(goals, apps) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun buildGoalUis(goals: List<Goal>, apps: List<AppInfo>): Flow<List<GoalUi>> {
        val appsMap = apps.associateBy { it.packageName }
        val now = System.currentTimeMillis()
        val active = goals.filter { it.isActiveAt(now) }
        val toUi: (Goal, Long) -> GoalUi = { goal, used ->
            GoalUi(
                goal = goal,
                apps = goal.packages.map { pkg ->
                    appsMap[pkg] ?: AppInfo(packageName = pkg, label = pkg, isSystemApp = false)
                },
                weeklyUsedMillis = used,
                isActive = active.any { it.id == goal.id }
            )
        }
        if (active.isEmpty()) {
            val ordered = goals.map { toUi(it, 0L) }
                .sortedByDescending { it.goal.createdAt }
            return flowOf(ordered)
        }
        val weekStart = getWeekStartMillis()
        val weekEnd = getTodayEndMillis()
        val usageFlows = active.map { goal ->
            appRepository.observeWeeklyUsageForPackages(goal.packages, weekStart, weekEnd)
        }
        return combine(usageFlows) { usages: Array<Long> ->
            val usageById = active.mapIndexed { index, goal -> goal.id to usages[index] }.toMap()
            goals.map { toUi(it, usageById[it.id] ?: 0L) }
                .sortedWith(
                    compareByDescending<GoalUi> { it.isActive }
                        .thenByDescending { it.goal.createdAt }
                )
        }
    }

    /** Salva o PIN (usado quando o usuario cria o PIN na tela de Metas). */
    fun savePin(pin: String) {
        viewModelScope.launch { appLockManager.setPin(pin) }
    }

    fun createGoal(
        packages: List<String>,
        weeklyLimitMillis: Long,
        durationDays: Int,
        onDone: () -> Unit = {}
    ) {
        if (packages.isEmpty() || weeklyLimitMillis <= 0) return
        if (durationDays !in Goal.DURATION_OPTIONS) return
        viewModelScope.launch {
            if (!appLockManager.isLockEnabled()) return@launch
            val now = System.currentTimeMillis()
            // Um app nao pode ficar em duas metas ativas ao mesmo tempo.
            val alreadyInGoal = appRepository.getAllGoalsOnce()
                .filter { it.isActiveAt(now) }
                .flatMap { it.packages }
                .toSet()
            val allowed = packages.filterNot { it in alreadyInGoal }
            if (allowed.isEmpty()) return@launch
            appRepository.createGoal(
                Goal(
                    packageNames = allowed.joinToString(","),
                    weeklyLimitMillis = weeklyLimitMillis,
                    durationDays = durationDays,
                    startAt = now,
                    endAt = now + durationDays * Goal.DAY_MS,
                    createdAt = now
                )
            )
            onDone()
        }
    }

    /** Encerrar antes do prazo exige PIN (ou senha do celular). */
    fun requestEndGoalEarly(goal: Goal) {
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Encerrar meta",
                message = "Confirme para encerrar a meta de ${goal.durationLabel} antes do prazo. O limite semanal dela será removido."
            ) {
                viewModelScope.launch { appRepository.endGoalEarly(goal.id) }
            }
        }
    }

    /** Uso somado dos apps selecionados na semana atual. */
    suspend fun currentWeekUsage(packages: List<String>): Long =
        if (packages.isEmpty()) 0L
        else appRepository.getWeeklyUsageForPackages(packages, getWeekStartMillis(), getTodayEndMillis())
}
