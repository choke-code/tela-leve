package com.screentime.feature.apps.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.Constants
import com.screentime.core.common.SleepRoutineSchedule
import com.screentime.core.common.SleepTracker
import com.screentime.core.common.SleepTrackerSnapshot
import com.screentime.core.common.formatTimeOfDay
import com.screentime.core.common.formatTimeOfDayMinutes
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.data.PinRequest
import com.screentime.core.data.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WakeSaveFeedback(
    val text: String,
    val isError: Boolean
)

data class SleepUiState(
    val routineEnabled: Boolean = false,
    val sleepTimeMinutes: Int = Constants.DEFAULT_SLEEP_TIME_MINUTES,
    val wakeTimeMinutes: Int = Constants.DEFAULT_WAKE_TIME_MINUTES,
    val wakeBlockMinutes: Int = Constants.DEFAULT_WAKE_BLOCK_MINUTES,
    val snapshot: SleepTrackerSnapshot = SleepTrackerSnapshot.EMPTY,
    val message: String? = null,
    val wakeSaveFeedback: WakeSaveFeedback? = null,
    val now: Long = System.currentTimeMillis()
)

@HiltViewModel
class SleepViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val appLockManager: AppLockManager
) : ViewModel() {

    private val pinGuard = PinGuard(appLockManager)
    val pinRequest: StateFlow<PinRequest?> = pinGuard.request

    suspend fun submitPin(pin: String): Boolean = pinGuard.verifyPin(pin)
    suspend fun submitDeviceCredential() = pinGuard.confirmWithDeviceCredential()
    fun cancelPinRequest() = pinGuard.cancel()

    private data class SleepConfig(
        val enabled: Boolean,
        val sleepTimeMinutes: Int,
        val wakeTimeMinutes: Int,
        val wakeBlockMinutes: Int
    )

    private val config = MutableStateFlow(
        SleepConfig(
            enabled = false,
            sleepTimeMinutes = Constants.DEFAULT_SLEEP_TIME_MINUTES,
            wakeTimeMinutes = Constants.DEFAULT_WAKE_TIME_MINUTES,
            wakeBlockMinutes = Constants.DEFAULT_WAKE_BLOCK_MINUTES
        )
    )
    private val snapshot = MutableStateFlow(SleepTrackerSnapshot.EMPTY)
    private val message = MutableStateFlow<String?>(null)
    private val wakeSaveFeedback = MutableStateFlow<WakeSaveFeedback?>(null)
    private val nowFlow = MutableStateFlow(System.currentTimeMillis())
    private var messageJob: Job? = null
    private var wakeFeedbackJob: Job? = null

    val uiState: StateFlow<SleepUiState> = combine(
        config,
        snapshot,
        message,
        wakeSaveFeedback,
        nowFlow
    ) { cfg, snap, msg, feedback, now ->
        SleepUiState(
            routineEnabled = cfg.enabled,
            sleepTimeMinutes = cfg.sleepTimeMinutes,
            wakeTimeMinutes = cfg.wakeTimeMinutes,
            wakeBlockMinutes = cfg.wakeBlockMinutes,
            snapshot = snap,
            message = msg,
            wakeSaveFeedback = feedback,
            now = now
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SleepUiState())

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.sleepRoutineEnabled,
                settingsRepository.sleepTimeMinutes,
                settingsRepository.wakeTimeMinutes,
                settingsRepository.wakeBlockMinutes
            ) { enabled, sleep, wake, block ->
                SleepConfig(enabled, sleep, wake, block)
            }.collect { cfg ->
                config.value = cfg
                refresh()
            }
        }
    }

    fun refresh() {
        val now = System.currentTimeMillis()
        val snap = runCatching { SleepTracker.snapshot(context, now) }
            .getOrElse { SleepTrackerSnapshot.EMPTY }
        snapshot.value = snap
        nowFlow.value = now
    }

    private fun showMessage(text: String) {
        message.value = text
        messageJob?.cancel()
        messageJob = viewModelScope.launch {
            delay(6_000)
            if (message.value == text) message.value = null
        }
    }

    fun clearMessage() {
        messageJob?.cancel()
        message.value = null
    }

    private fun showWakeFeedback(text: String, isError: Boolean) {
        wakeFeedbackJob?.cancel()
        wakeSaveFeedback.value = WakeSaveFeedback(text, isError)
        wakeFeedbackJob = viewModelScope.launch {
            delay(8_000)
            if (wakeSaveFeedback.value?.text == text) wakeSaveFeedback.value = null
        }
    }

    /**
     * Persiste o horario de acordar escolhido na calculadora, validando a
     * rotina atual e pedindo PIN/senha do celular quando a protecao esta ativa.
     */
    fun saveWakeTime(minutes: Int) {
        val normalized = ((minutes % 1440) + 1440) % 1440
        val cfg = config.value
        if (!SleepRoutineSchedule.isValidConfig(
                cfg.sleepTimeMinutes,
                normalized,
                cfg.wakeBlockMinutes
            )
        ) {
            showWakeFeedback(
                "Escolha um horário de acordar que deixe uma noite de descanso válida.",
                isError = true
            )
            return
        }
        wakeFeedbackJob?.cancel()
        wakeSaveFeedback.value = null
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Alterar horário de acordar",
                message = "Confirme para mudar o horário de acordar para " +
                    "${formatTimeOfDayMinutes(normalized)}."
            ) {
                viewModelScope.launch {
                    val saved = runCatching {
                        settingsRepository.setWakeTimeMinutes(normalized)
                    }.isSuccess
                    if (saved) {
                        showWakeFeedback(
                            "Horário de acordar salvo: ${formatTimeOfDayMinutes(normalized)}",
                            isError = false
                        )
                    } else {
                        showWakeFeedback(
                            "Não foi possível salvar o horário de acordar.",
                            isError = true
                        )
                    }
                }
            }
        }
    }

    fun startSleeping() {
        val now = System.currentTimeMillis()
        val started = SleepTracker.startManual(context, now)
        if (started) {
            showMessage("Sono iniciado às ${now.formatTimeOfDay()}. Durma bem!")
        } else {
            val active = SleepTracker.activeSession(context, now)
            showMessage(
                if (active != null) {
                    "Você já está com o sono em andamento."
                } else {
                    "A noite de hoje já foi registrada."
                }
            )
        }
        refresh()
    }

    fun restartSleeping() {
        val now = System.currentTimeMillis()
        if (SleepTracker.restartActive(context, now)) {
            showMessage("Contagem reiniciada às ${now.formatTimeOfDay()}.")
        } else {
            showMessage("Não há sono em andamento para reiniciar.")
        }
        refresh()
    }

    fun endSleeping() {
        val now = System.currentTimeMillis()
        val ended = SleepTracker.endManual(context, now)
        if (ended) {
            showMessage("Sono registrado. Em 30 min você confirma se acordou na hora certa.")
        }
        refresh()
    }

    fun confirm(onTime: Boolean) {
        val now = System.currentTimeMillis()
        val pending = SleepTracker.snapshot(context, now).pendingConfirmation
        if (pending == null) {
            showMessage("Nenhuma confirmação pendente.")
            refresh()
            return
        }
        val ok = SleepTracker.confirm(context, pending.nightKey, onTime, now)
        if (ok) {
            showMessage(
                if (onTime) {
                    "Boa! Você acordou na hora certa. +1 ponto."
                } else {
                    "Tudo bem. Amanhã é um novo dia para tentar de novo."
                }
            )
        }
        refresh()
    }
}
