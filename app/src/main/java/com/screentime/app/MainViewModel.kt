package com.screentime.app

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.Constants
import com.screentime.core.common.canDrawOverlays
import com.screentime.core.common.isBatteryOptimizationIgnored
import com.screentime.core.common.isMonitorAccessibilityEnabled
import com.screentime.core.common.isUsageStatsPermissionGranted
import com.screentime.core.common.openAccessibilitySettings
import com.screentime.core.common.openBatteryOptimizationSettings
import com.screentime.core.common.openOverlaySettings
import com.screentime.core.common.openSamsungNeverSleepingSettings
import com.screentime.core.common.openUsageAccessSettings
import com.screentime.core.common.requestIgnoreBatteryOptimizations
import com.screentime.core.data.SettingsRepository
import com.screentime.core.domain.repository.AppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@HiltViewModel
class MainViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext val context: Context,
    private val settingsRepository: SettingsRepository,
    private val appRepository: AppRepository
) : ViewModel() {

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

    // Combined: all critical permissions granted?
    val allCriticalPermissionsGranted = combine(
        _usageAccessGranted, _overlayGranted, _batteryOptimized.map { !it }, _accessibilityGranted
    ) { usage, overlay, battery, accessibility -> usage && overlay && battery && accessibility }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(), false)

    // First run
    private val _isFirstRun = MutableStateFlow(true)
    val isFirstRun: StateFlow<Boolean> = _isFirstRun

    // Rotina de sono ja configurada (perguntada uma vez, depois das permissoes)
    private val _sleepRoutineConfigured = MutableStateFlow<Boolean?>(null)
    val sleepRoutineConfigured: StateFlow<Boolean?> = _sleepRoutineConfigured

    // Monitoring enabled
    private val _monitoringEnabled = MutableStateFlow(true)
    val monitoringEnabled: StateFlow<Boolean> = _monitoringEnabled

    init {
        checkPermissions()
        observeSettings()
    }

    private fun checkPermissions() {
        viewModelScope.launch {
            _usageAccessGranted.value = context.isUsageStatsPermissionGranted()
            _overlayGranted.value = context.canDrawOverlays()
            _batteryOptimized.value = !context.isBatteryOptimizationIgnored()
            _accessibilityGranted.value = context.isMonitorAccessibilityEnabled()
            // Notifications - assume granted for now, check on Android 13+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val nm = context.getSystemService(android.app.NotificationManager::class.java)
                _notificationsGranted.value = nm.areNotificationsEnabled()
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.isFirstRun.collect { firstRun ->
                _isFirstRun.value = firstRun
            }
        }
        viewModelScope.launch {
            settingsRepository.monitoringEnabled.collect { enabled ->
                _monitoringEnabled.value = enabled
            }
        }
        viewModelScope.launch {
            settingsRepository.sleepRoutineConfigured.collect { configured ->
                _sleepRoutineConfigured.value = configured
            }
        }
    }

    // Permission actions
    fun openUsageAccessSettings() = context.openUsageAccessSettings()
    fun openOverlaySettings() = context.openOverlaySettings()
    fun openAccessibilitySettings() = context.openAccessibilitySettings()
    fun openBatteryOptimizationSettings() = context.openBatteryOptimizationSettings()
    fun requestIgnoreBatteryOptimizations() = context.requestIgnoreBatteryOptimizations()
    fun openSamsungNeverSleepingSettings() = context.openSamsungNeverSleepingSettings()
    fun openNotificationSettings() = context.startActivity(
        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    // Refresh permissions (call after returning from settings)
    fun refreshPermissions() = checkPermissions()

    // First run complete (inclui a resposta da rotina de sono)
    fun completeFirstRun(
        sleepEnabled: Boolean = false,
        sleepMinutes: Int = Constants.DEFAULT_SLEEP_TIME_MINUTES,
        wakeMinutes: Int = Constants.DEFAULT_WAKE_TIME_MINUTES
    ) {
        viewModelScope.launch {
            if (sleepEnabled) {
                settingsRepository.setSleepRoutine(
                    enabled = true,
                    sleepTimeMinutes = sleepMinutes,
                    wakeTimeMinutes = wakeMinutes,
                    wakeBlockMinutes = Constants.DEFAULT_WAKE_BLOCK_MINUTES
                )
            }
            settingsRepository.setSleepRoutineConfigured()
            settingsRepository.setFirstRunComplete()
        }
    }

    /** Rotina de sono respondida por quem ja usava o app antes desta versao. */
    fun completeSleepSetup(
        sleepEnabled: Boolean,
        sleepMinutes: Int = Constants.DEFAULT_SLEEP_TIME_MINUTES,
        wakeMinutes: Int = Constants.DEFAULT_WAKE_TIME_MINUTES
    ) {
        viewModelScope.launch {
            if (sleepEnabled) {
                settingsRepository.setSleepRoutine(
                    enabled = true,
                    sleepTimeMinutes = sleepMinutes,
                    wakeTimeMinutes = wakeMinutes,
                    wakeBlockMinutes = Constants.DEFAULT_WAKE_BLOCK_MINUTES
                )
            }
            settingsRepository.setSleepRoutineConfigured()
        }
    }

    // Toggle monitoring
    fun setMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setMonitoringEnabled(enabled)
        }
    }

    // Check if app is system app
    fun isSystemApp(packageName: String): Boolean {
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }
}