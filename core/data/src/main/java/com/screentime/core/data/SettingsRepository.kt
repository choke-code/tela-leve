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

    // Dados
    suspend fun exportData(file: File): Boolean
    suspend fun importData(file: File): Boolean
    suspend fun clearAllData(): Boolean
}
