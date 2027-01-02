package com.screentime.feature.apps.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.formatDuration
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.common.startOfDay
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.data.PinRequest
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.Goal
import com.screentime.core.domain.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

/** Um app dentro da meta, com o limite diario e o uso de hoje. */
data class GoalAppUi(
    val app: AppInfo,
    val limitMillis: Long,
    val usedTodayMillis: Long
) {
    val remainingMillis: Long
        get() = (limitMillis - usedTodayMillis).coerceAtLeast(0L)

    val progress: Float
        get() = if (limitMillis > 0) {
            (usedTodayMillis.toFloat() / limitMillis).coerceIn(0f, 1f)
        } else 0f

    val isOverLimit: Boolean
        get() = limitMillis > 0 && usedTodayMillis >= limitMillis
}

/** Estado de uma meta pronto para a UI. */
data class GoalUi(
    val goal: Goal,
    val apps: List<GoalAppUi>,
    val isActive: Boolean
) {
    val totalLimitMillis: Long
        get() = apps.sumOf { it.limitMillis }

    val totalUsedMillis: Long
        get() = apps.sumOf { it.usedTodayMillis }

    val progress: Float
        get() = if (totalLimitMillis > 0) {
            (totalUsedMillis.toFloat() / totalLimitMillis).coerceIn(0f, 1f)
        } else 0f

    val isOverLimit: Boolean
        get() = isActive && apps.any { it.isOverLimit }

    val appNames: String
        get() = apps.joinToString(", ") { it.app.label }

    val limitsSummary: String
        get() = apps.joinToString(", ") { "${it.app.label} ${it.limitMillis.formatDuration()}/dia" }
}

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

    /**
     * Apps ordenados pelo uso dos ultimos 7 dias (incluindo hoje):
     * mais usados primeiro; empate ou sem uso em ordem alfabetica estavel.
     */
    val appsByUsage: StateFlow<List<AppInfo>> = combine(
        appRepository.getAllApps(),
        appRepository.getUsageHistorySince(getSevenDayWindowStartMillis())
    ) { apps, usage ->
        val usageByPackage = usage
            .groupBy { it.packageName }
            .mapValues { (_, entries) -> entries.sumOf { it.totalForegroundMillis } }
        apps.sortedWith(
            compareByDescending<AppInfo> { usageByPackage[it.packageName] ?: 0L }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Pacotes que ja estao em alguma meta ativa (nao podem entrar em outra). */
    val activeGoalPackages: StateFlow<Set<String>> = appRepository.getAllGoals()
        .map { goals ->
            val now = System.currentTimeMillis()
            goals.filter { it.isActiveAt(now) }.flatMap { it.packages }.toSet()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Todas as metas com o uso de HOJE de cada app. */
    val goalUis: StateFlow<List<GoalUi>> =
        combine(
            appRepository.getAllGoals(),
            appRepository.getAllApps(),
            appRepository.getUsageHistoryForDate(getTodayStartMillis())
        ) { goals, apps, usage ->
            Triple(goals, apps, usage)
        }
            .map { (goals, apps, usage) ->
                val now = System.currentTimeMillis()
                val appsMap = apps.associateBy { it.packageName }
                val usedByPackage = usage.associate { it.packageName to it.totalForegroundMillis }
                goals.map { goal ->
                    val goalApps = goal.limits.map { (pkg, limit) ->
                        val app = appsMap[pkg]
                            ?: AppInfo(packageName = pkg, label = pkg, isSystemApp = false)
                        GoalAppUi(
                            app = app,
                            limitMillis = limit,
                            usedTodayMillis = usedByPackage[pkg] ?: 0L
                        )
                    }.sortedByDescending { it.limitMillis }
                    GoalUi(
                        goal = goal,
                        apps = goalApps,
                        isActive = goal.isActiveAt(now)
                    )
                }.sortedWith(
                    compareByDescending<GoalUi> { it.isActive }
                        .thenByDescending { it.goal.createdAt }
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Salva o PIN (usado quando o usuario cria o PIN na tela de Metas). */
    fun savePin(pin: String) {
        viewModelScope.launch { appLockManager.setPin(pin) }
    }

    /**
     * Cria a meta com um limite DIARIO para cada app.
     * [limitsMillis] mapeia pacote -> limite diario em millis.
     */
    fun createGoal(
        limitsMillis: Map<String, Long>,
        durationDays: Int,
        onDone: () -> Unit = {}
    ) {
        if (limitsMillis.isEmpty() || limitsMillis.values.any { it <= 0 }) return
        if (durationDays !in Goal.DURATION_OPTIONS) return
        viewModelScope.launch {
            if (!appLockManager.isLockEnabled()) return@launch
            val now = System.currentTimeMillis()
            // Um app nao pode ficar em duas metas ativas ao mesmo tempo.
            val alreadyInGoal = appRepository.getAllGoalsOnce()
                .filter { it.isActiveAt(now) }
                .flatMap { it.packages }
                .toSet()
            val allowed = limitsMillis.filterKeys { it !in alreadyInGoal }
            if (allowed.isEmpty()) return@launch
            appRepository.createGoal(
                Goal(
                    appLimits = Goal.encodeLimits(allowed),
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
                message = "Confirme para encerrar a meta de ${goal.durationLabel} antes do prazo. O limite diário dela será removido."
            ) {
                viewModelScope.launch { appRepository.endGoalEarly(goal.id) }
            }
        }
    }

    /** Uso de hoje (pacote -> millis) dos apps selecionados. */
    suspend fun currentTodayUsage(packages: List<String>): Map<String, Long> {
        if (packages.isEmpty()) return emptyMap()
        val today = appRepository.getUsageHistoryForDate(getTodayStartMillis()).first()
        return today
            .filter { it.packageName in packages }
            .associate { it.packageName to it.totalForegroundMillis }
    }

    /** Inicio da janela de 7 dias: meia-noite de hoje menos 6 dias (hoje + 6 anteriores). */
    private fun getSevenDayWindowStartMillis(): Long =
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -6)
            startOfDay()
        }.timeInMillis
}
