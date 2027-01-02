package com.screentime.feature.settings.ui

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.Constants
import com.screentime.core.common.SelfBatteryUsage
import com.screentime.core.common.SleepRoutineSchedule
import com.screentime.core.common.canDrawOverlays
import com.screentime.core.common.formatTimeOfDayMinutes
import com.screentime.core.common.isBatteryOptimizationIgnored
import com.screentime.core.common.isMonitorAccessibilityEnabled
import com.screentime.core.common.isUsageStatsPermissionGranted
import com.screentime.core.common.openAccessibilitySettings
import com.screentime.core.common.openBatteryOptimizationSettings
import com.screentime.core.common.openOverlaySettings
import com.screentime.core.common.openSamsungNeverSleepingSettings
import com.screentime.core.common.openUsageAccessSettings
import com.screentime.core.common.openVpnSettings
import com.screentime.core.common.requestIgnoreBatteryOptimizations
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.data.PinRequest
import com.screentime.core.data.SettingsRepository
import com.screentime.core.domain.repository.AppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val appLockManager: AppLockManager,
    private val appRepository: AppRepository
) : ViewModel() {

    private val pinGuard = PinGuard(appLockManager)
    val pinRequest: StateFlow<PinRequest?> = pinGuard.request

    private val _pinLockEnabled = MutableStateFlow(false)
    val pinLockEnabled: StateFlow<Boolean> = _pinLockEnabled

    private val _showPinSetup = MutableStateFlow(false)
    val showPinSetup: StateFlow<Boolean> = _showPinSetup

    val deviceSecure: Boolean get() = appLockManager.isDeviceSecure()

    suspend fun submitPin(pin: String): Boolean = pinGuard.verifyPin(pin)
    suspend fun submitDeviceCredential() = pinGuard.confirmWithDeviceCredential()
    fun cancelPinRequest() = pinGuard.cancel()

    // Permission states
    private val _usageAccessGranted = MutableStateFlow(false)
    private val _overlayGranted = MutableStateFlow(false)
    private val _batteryOptimized = MutableStateFlow(true)
    private val _notificationsGranted = MutableStateFlow(true)
    private val _accessibilityGranted = MutableStateFlow(false)
    
    val usageAccessGranted: StateFlow<Boolean> = _usageAccessGranted
    val overlayGranted: StateFlow<Boolean> = _overlayGranted
    val batteryOptimized: StateFlow<Boolean> = _batteryOptimized
    val notificationsGranted: StateFlow<Boolean> = _notificationsGranted
    val accessibilityGranted: StateFlow<Boolean> = _accessibilityGranted
    
    // Settings
    private val _monitoringEnabled = MutableStateFlow(true)
    val monitoringEnabled: StateFlow<Boolean> = _monitoringEnabled
    
    private val _dailyResetHour = MutableStateFlow(Constants.DEFAULT_DAILY_RESET_HOUR)
    val dailyResetHour: StateFlow<Int> = _dailyResetHour
    
    private val _gracePeriodMinutes = MutableStateFlow(Constants.DEFAULT_GRACE_PERIOD_MINUTES)
    val gracePeriodMinutes: StateFlow<Int> = _gracePeriodMinutes
    
    private val _limitNotificationsEnabled = MutableStateFlow(true)
    val limitNotificationsEnabled: StateFlow<Boolean> = _limitNotificationsEnabled
    
    private val _siteNotificationsEnabled = MutableStateFlow(true)
    val siteNotificationsEnabled: StateFlow<Boolean> = _siteNotificationsEnabled
    
    private val _themeMode = MutableStateFlow(Constants.ThemeMode.SYSTEM)
    val themeMode: StateFlow<Constants.ThemeMode> = _themeMode

    // Rotina de sono
    private val _sleepRoutineEnabled = MutableStateFlow(false)
    val sleepRoutineEnabled: StateFlow<Boolean> = _sleepRoutineEnabled

    private val _sleepTimeMinutes = MutableStateFlow(Constants.DEFAULT_SLEEP_TIME_MINUTES)
    val sleepTimeMinutes: StateFlow<Int> = _sleepTimeMinutes

    private val _wakeTimeMinutes = MutableStateFlow(Constants.DEFAULT_WAKE_TIME_MINUTES)
    val wakeTimeMinutes: StateFlow<Int> = _wakeTimeMinutes

    private val _wakeBlockMinutes = MutableStateFlow(Constants.DEFAULT_WAKE_BLOCK_MINUTES)
    val wakeBlockMinutes: StateFlow<Int> = _wakeBlockMinutes

    /** Erro/sucesso da rotina de sono exibidos junto da secao, nao no fim da lista. */
    private val _sleepError = MutableStateFlow<String?>(null)
    val sleepError: StateFlow<String?> = _sleepError

    private val _sleepMessage = MutableStateFlow<String?>(null)
    val sleepMessage: StateFlow<String?> = _sleepMessage
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    /** Consumo do proprio app em bateria (estimado pelo tempo de CPU). */
    private val _selfUsage = MutableStateFlow(SelfBatteryUsage.Report.EMPTY)
    val selfUsage: StateFlow<SelfBatteryUsage.Report> = _selfUsage
    
    private val _exportImportError = MutableStateFlow<String?>(null)
    val exportImportError: StateFlow<String?> = _exportImportError
    
    private val _exportImportSuccess = MutableStateFlow<String?>(null)
    val exportImportSuccess: StateFlow<String?> = _exportImportSuccess
    
    init {
        loadSettings()
        observePermissionChanges()
    }
    
    private fun loadSettings() {
        viewModelScope.launch {
            _isLoading.value = true
            launch { settingsRepository.monitoringEnabled.collect { _monitoringEnabled.value = it } }
            launch { settingsRepository.dailyResetHour.collect { _dailyResetHour.value = it } }
            launch { settingsRepository.gracePeriodMinutes.collect { _gracePeriodMinutes.value = it } }
            launch { settingsRepository.limitNotificationsEnabled.collect { _limitNotificationsEnabled.value = it } }
            launch { settingsRepository.siteNotificationsEnabled.collect { _siteNotificationsEnabled.value = it } }
            launch { settingsRepository.themeMode.collect { _themeMode.value = it } }
            launch { settingsRepository.pinLockEnabled.collect { _pinLockEnabled.value = it } }
            launch { settingsRepository.sleepRoutineEnabled.collect { _sleepRoutineEnabled.value = it } }
            launch { settingsRepository.sleepTimeMinutes.collect { _sleepTimeMinutes.value = it } }
            launch { settingsRepository.wakeTimeMinutes.collect { _wakeTimeMinutes.value = it } }
            launch { settingsRepository.wakeBlockMinutes.collect { _wakeBlockMinutes.value = it } }
            _isLoading.value = false
        }
    }
    
    private fun observePermissionChanges() {
        viewModelScope.launch {
            while (true) {
                refreshPermissions()
                kotlinx.coroutines.delay(5000)
            }
        }
    }
    
    fun refreshPermissions() {
        _usageAccessGranted.value = context.isUsageStatsPermissionGranted()
        _overlayGranted.value = context.canDrawOverlays()
        _batteryOptimized.value = !context.isBatteryOptimizationIgnored()
        _accessibilityGranted.value = context.isMonitorAccessibilityEnabled()
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val nm = context.getSystemService(android.app.NotificationManager::class.java)
            _notificationsGranted.value = nm.areNotificationsEnabled()
        }

        refreshSelfUsage()
    }

    /**
     * Fecha a amostra em andamento (tempo de CPU desde a ultima leitura) e
     * publica os totais de 24h, 7 e 30 dias. O relogio de CPU e do processo,
     * entao esta tela tambem conta o proprio tempo de uso da interface.
     */
    private fun refreshSelfUsage() {
        runCatching {
            SelfBatteryUsage.record(context)
            _selfUsage.value = SelfBatteryUsage.report(context)
        }
    }
    
    // Permission actions
    fun openUsageAccessSettings() = context.openUsageAccessSettings()
    fun openOverlaySettings() = context.openOverlaySettings()
    fun openAccessibilitySettings() = context.openAccessibilitySettings()
    fun openBatteryOptimizationSettings() = context.openBatteryOptimizationSettings()
    fun requestIgnoreBatteryOptimizations() = context.requestIgnoreBatteryOptimizations()
    fun openSamsungNeverSleepingSettings() = context.openSamsungNeverSleepingSettings()
    fun openVpnSettings() = context.openVpnSettings()
    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        context.startActivity(intent)
    }
    
    // Settings actions
    fun setMonitoringEnabled(enabled: Boolean) {
        // O servico de acessibilidade observa a preferencia monitoring_enabled
        // (via SharedPreferences) e liga/desliga o loop sozinho.
        if (enabled) {
            viewModelScope.launch { settingsRepository.setMonitoringEnabled(true) }
        } else {
            viewModelScope.launch {
                pinGuard.runOrRequest(
                    title = "Pausar monitoramento",
                    message = "Confirme para pausar o monitoramento. Apps e sites deixam de ser bloqueados."
                ) {
                    viewModelScope.launch { settingsRepository.setMonitoringEnabled(false) }
                }
            }
        }
    }
    
    fun setDailyResetHour(hour: Int) {
        viewModelScope.launch {
            settingsRepository.setDailyResetHour(hour)
        }
    }
    
    fun setGracePeriodMinutes(minutes: Int) {
        viewModelScope.launch {
            settingsRepository.setGracePeriodMinutes(minutes)
        }
    }
    
    fun setLimitNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLimitNotificationsEnabled(enabled)
        }
    }
    
    fun setSiteNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSiteNotificationsEnabled(enabled)
        }
    }
    
    fun setThemeMode(mode: Constants.ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    // Rotina de sono
    private fun sleepTimesError(sleep: Int, wake: Int, wakeBlock: Int): String? =
        if (!SleepRoutineSchedule.isValidConfig(sleep, wake, wakeBlock)) {
            "Escolha horários de dormir e acordar que deixem uma noite de descanso válida."
        } else null

    private fun setSleepError(message: String) {
        _sleepError.value = message
        _sleepMessage.value = null
    }

    private fun setSleepSuccess(message: String) {
        _sleepError.value = null
        _sleepMessage.value = message
    }

    fun clearSleepMessages() {
        _sleepError.value = null
        _sleepMessage.value = null
    }

    fun setSleepRoutineEnabled(enabled: Boolean) {
        if (enabled) {
            val error = sleepTimesError(
                _sleepTimeMinutes.value,
                _wakeTimeMinutes.value,
                _wakeBlockMinutes.value
            )
            if (error != null) {
                setSleepError(error)
                return
            }
            _sleepError.value = null
            viewModelScope.launch {
                runCatching { settingsRepository.setSleepRoutineEnabled(true) }
                    .onSuccess { setSleepSuccess("Rotina de sono ativada.") }
                    .onFailure { setSleepError("Não foi possível ativar a rotina de sono.") }
            }
        } else {
            viewModelScope.launch {
                pinGuard.runOrRequest(
                    title = "Desativar rotina de sono",
                    message = "Confirme para desligar o bloqueio antes de dormir e ao acordar."
                ) {
                    viewModelScope.launch {
                        runCatching { settingsRepository.setSleepRoutineEnabled(false) }
                            .onSuccess { setSleepSuccess("Rotina de sono desativada.") }
                            .onFailure { setSleepError("Não foi possível desativar a rotina de sono.") }
                    }
                }
            }
        }
    }

    fun setSleepTimeMinutes(minutes: Int) {
        val error = sleepTimesError(minutes, _wakeTimeMinutes.value, _wakeBlockMinutes.value)
        if (error != null) {
            setSleepError(error)
            return
        }
        _sleepError.value = null
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Alterar horário de dormir",
                message = "Confirme para mudar o horário em que o celular começa a desacelerar."
            ) {
                viewModelScope.launch {
                    runCatching { settingsRepository.setSleepTimeMinutes(minutes) }
                        .onSuccess {
                            setSleepSuccess(
                                "Horário de dormir salvo: ${formatTimeOfDayMinutes(minutes)}."
                            )
                        }
                        .onFailure { setSleepError("Não foi possível salvar o horário de dormir.") }
                }
            }
        }
    }

    fun setWakeTimeMinutes(minutes: Int) {
        val error = sleepTimesError(_sleepTimeMinutes.value, minutes, _wakeBlockMinutes.value)
        if (error != null) {
            setSleepError(error)
            return
        }
        _sleepError.value = null
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Alterar horário de acordar",
                message = "Confirme para mudar o horário em que o celular sugere tomar sol."
            ) {
                viewModelScope.launch {
                    runCatching { settingsRepository.setWakeTimeMinutes(minutes) }
                        .onSuccess {
                            setSleepSuccess(
                                "Horário de acordar salvo: ${formatTimeOfDayMinutes(minutes)}."
                            )
                        }
                        .onFailure { setSleepError("Não foi possível salvar o horário de acordar.") }
                }
            }
        }
    }

    fun setWakeBlockMinutes(minutes: Int) {
        val error = sleepTimesError(_sleepTimeMinutes.value, _wakeTimeMinutes.value, minutes)
        if (error != null) {
            setSleepError(error)
            return
        }
        _sleepError.value = null
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Alterar tempo de sol",
                message = "Confirme para mudar por quanto tempo o celular fica bloqueado depois de acordar."
            ) {
                viewModelScope.launch {
                    runCatching { settingsRepository.setWakeBlockMinutes(minutes) }
                        .onSuccess { setSleepSuccess("Tempo de sol salvo: $minutes min.") }
                        .onFailure { setSleepError("Não foi possível salvar o tempo de sol.") }
                }
            }
        }
    }
    
    // Data management - Export/Import
    fun exportData(file: File) {
        viewModelScope.launch {
            _exportImportError.value = null
            _exportImportSuccess.value = null
            val success = settingsRepository.exportData(file)
            if (success) {
                _exportImportSuccess.value = "Configurações exportadas para ${file.name}"
            } else {
                _exportImportError.value = "Falha ao exportar configurações"
            }
        }
    }
    
    fun importData(file: File) {
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Importar configurações",
                message = "Confirme para importar o arquivo e substituir suas preferências."
            ) { applyImportData(file) }
        }
    }

    private fun applyImportData(file: File) {
        viewModelScope.launch {
            _exportImportError.value = null
            _exportImportSuccess.value = null
            val success = settingsRepository.importData(file)
            if (success) {
                _exportImportSuccess.value = "Configurações importadas com sucesso"
                loadSettings() // Reload to update UI
            } else {
                _exportImportError.value = "Falha ao importar: arquivo inválido ou corrompido"
            }
        }
    }
    
    fun clearAllData() {
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Limpar todos os dados",
                message = "Confirme para apagar histórico, limites, sites bloqueados e ajustes."
            ) {
                viewModelScope.launch {
                    settingsRepository.clearAllData()
                    _pinLockEnabled.value = false
                    _exportImportSuccess.value = "Todos os dados foram limpos"
                }
            }
        }
    }

    // Protecao por PIN
    fun requestSetOrChangePin(requireCurrent: Boolean) {
        if (!requireCurrent) {
            _showPinSetup.value = true
            return
        }
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Alterar PIN",
                message = "Confirme seu PIN atual para definir um novo."
            ) { _showPinSetup.value = true }
        }
    }

    fun dismissPinSetup() {
        _showPinSetup.value = false
    }

    fun savePin(pin: String) {
        viewModelScope.launch {
            _exportImportError.value = null
            _exportImportSuccess.value = null
            val ok = appLockManager.setPin(pin)
            _showPinSetup.value = false
            if (ok) {
                _pinLockEnabled.value = true
                _exportImportSuccess.value = "PIN ativado. Remover sites e desligar bloqueios agora pede PIN."
            } else {
                _exportImportError.value = "Não foi possível salvar o PIN. Use de 4 a 6 dígitos."
            }
        }
    }

    fun disablePinLock() {
        viewModelScope.launch {
            if (appRepository.hasActiveGoal()) {
                _exportImportError.value = "Existe uma meta ativa. Encerre a meta em Metas antes de desativar o PIN."
                _exportImportSuccess.value = null
                return@launch
            }
            pinGuard.runOrRequest(
                title = "Desativar proteção",
                message = "Confirme para desativar o PIN. Remover sites e desligar bloqueios voltam a ficar livres."
            ) {
                viewModelScope.launch {
                    if (appRepository.hasActiveGoal()) {
                        _exportImportError.value = "Existe uma meta ativa. Encerre a meta em Metas antes de desativar o PIN."
                        return@launch
                    }
                    appLockManager.disableLock()
                    _pinLockEnabled.value = false
                    _exportImportSuccess.value = "Proteção com PIN desativada"
                }
            }
        }
    }

    fun clearMessages() {
        _exportImportError.value = null
        _exportImportSuccess.value = null
    }
    
    // Version info
    val versionName: String
        get() = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        } catch (e: Exception) {
            "1.0.0"
        }
    
    val versionCode: Int
        get() = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionCode
        } catch (e: Exception) {
            1
        }
}