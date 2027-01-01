package com.screentime.core.data

import com.screentime.core.common.Constants
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * Repositorio unico de configuracoes do app (DataStore).
 */
interface SettingsRepository {
    // Tema
    val themeMode: Flow<Constants.ThemeMode>
    suspend fun setThemeMode(mode: Constants.ThemeMode)

    // Reset diario
    val dailyResetHour: Flow<Int>
    suspend fun setDailyResetHour(hour: Int)

    // Periodo de tolerancia
    val gracePeriodMinutes: Flow<Int>
    suspend fun setGracePeriodMinutes(minutes: Int)

    // Notificacoes
    val limitNotificationsEnabled: Flow<Boolean>
    val siteNotificationsEnabled: Flow<Boolean>
    suspend fun setLimitNotificationsEnabled(enabled: Boolean)
    suspend fun setSiteNotificationsEnabled(enabled: Boolean)

    // Monitoramento
    val monitoringEnabled: Flow<Boolean>
    suspend fun setMonitoringEnabled(enabled: Boolean)

    // Primeiro uso (onboarding)
    val isFirstRun: Flow<Boolean>
    suspend fun setFirstRunComplete()

    // Bloqueio por PIN (protege acoes que removem ou desativam bloqueios)
    val pinLockEnabled: Flow<Boolean>
    suspend fun hasPin(): Boolean
    suspend fun setPin(pin: String): Boolean
    suspend fun verifyPin(pin: String): Boolean
    suspend fun disablePinLock()

    // Rotina de sono
    val sleepRoutineConfigured: Flow<Boolean>
    val sleepRoutineEnabled: Flow<Boolean>
    val sleepTimeMinutes: Flow<Int>
    val wakeTimeMinutes: Flow<Int>
    val wakeBlockMinutes: Flow<Int>
    suspend fun setSleepRoutineConfigured()
    suspend fun setSleepRoutineEnabled(enabled: Boolean)
    suspend fun setSleepTimeMinutes(minutes: Int)
    suspend fun setWakeTimeMinutes(minutes: Int)
    suspend fun setWakeBlockMinutes(minutes: Int)
    suspend fun setSleepRoutine(
        enabled: Boolean,
        sleepTimeMinutes: Int,
        wakeTimeMinutes: Int,
        wakeBlockMinutes: Int
    )

    // Dados
    suspend fun exportData(file: File): Boolean
    suspend fun importData(file: File): Boolean
    suspend fun clearAllData(): Boolean
}
