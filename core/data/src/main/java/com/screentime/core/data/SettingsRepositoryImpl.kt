package com.screentime.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.screentime.core.common.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "screen_time_settings"
)

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository {

    private object Keys {
        val THEME = intPreferencesKey("theme_mode")
        val DAILY_RESET_HOUR = intPreferencesKey("daily_reset_hour")
        val GRACE_PERIOD_MINUTES = intPreferencesKey("grace_period_minutes")
        val LIMIT_NOTIFICATIONS = booleanPreferencesKey("limit_notifications")
        val SITE_NOTIFICATIONS = booleanPreferencesKey("site_notifications")
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val FIRST_RUN_COMPLETE = booleanPreferencesKey("first_run_complete")
    }

    private val dataStore = context.settingsDataStore

    override val themeMode: Flow<Constants.ThemeMode> = dataStore.data.map { prefs ->
        when (prefs[Keys.THEME] ?: Constants.ThemeMode.SYSTEM.value) {
            Constants.ThemeMode.LIGHT.value -> Constants.ThemeMode.LIGHT
            Constants.ThemeMode.DARK.value -> Constants.ThemeMode.DARK
            else -> Constants.ThemeMode.SYSTEM
        }
    }

    override suspend fun setThemeMode(mode: Constants.ThemeMode) {
        dataStore.edit { it[Keys.THEME] = mode.value }
    }

    override val dailyResetHour: Flow<Int> = dataStore.data.map { prefs ->
        (prefs[Keys.DAILY_RESET_HOUR] ?: Constants.DEFAULT_DAILY_RESET_HOUR).coerceIn(0, 23)
    }

    override suspend fun setDailyResetHour(hour: Int) {
        dataStore.edit { it[Keys.DAILY_RESET_HOUR] = hour.coerceIn(0, 23) }
    }

    override val gracePeriodMinutes: Flow<Int> = dataStore.data.map { prefs ->
        prefs[Keys.GRACE_PERIOD_MINUTES] ?: Constants.DEFAULT_GRACE_PERIOD_MINUTES
    }

    override suspend fun setGracePeriodMinutes(minutes: Int) {
        dataStore.edit { it[Keys.GRACE_PERIOD_MINUTES] = minutes.coerceAtLeast(0) }
    }

    override val limitNotificationsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.LIMIT_NOTIFICATIONS] ?: true
    }

    override val siteNotificationsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.SITE_NOTIFICATIONS] ?: true
    }

    override suspend fun setLimitNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LIMIT_NOTIFICATIONS] = enabled }
    }

    override suspend fun setSiteNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SITE_NOTIFICATIONS] = enabled }
    }

    override val monitoringEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.MONITORING_ENABLED] ?: true
    }

    override suspend fun setMonitoringEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.MONITORING_ENABLED] = enabled }
        // Espelha em SharedPreferences para o BootReceiver (core:common) poder ler
        // de forma sincrona depois de um reinicio do aparelho.
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("monitoring_enabled", enabled)
            .apply()
    }

    override val isFirstRun: Flow<Boolean> = dataStore.data.map { prefs ->
        !(prefs[Keys.FIRST_RUN_COMPLETE] ?: false)
    }

    override suspend fun setFirstRunComplete() {
        dataStore.edit { it[Keys.FIRST_RUN_COMPLETE] = true }
    }

    override suspend fun exportData(file: File): Boolean = runCatching {
        val prefs = dataStore.data.first()
        val json = JSONObject().apply {
            put("theme_mode", prefs[Keys.THEME] ?: Constants.ThemeMode.SYSTEM.value)
            put("daily_reset_hour", prefs[Keys.DAILY_RESET_HOUR] ?: Constants.DEFAULT_DAILY_RESET_HOUR)
            put("grace_period_minutes", prefs[Keys.GRACE_PERIOD_MINUTES] ?: Constants.DEFAULT_GRACE_PERIOD_MINUTES)
            put("limit_notifications", prefs[Keys.LIMIT_NOTIFICATIONS] ?: true)
            put("site_notifications", prefs[Keys.SITE_NOTIFICATIONS] ?: true)
            put("monitoring_enabled", prefs[Keys.MONITORING_ENABLED] ?: true)
            put("first_run_complete", prefs[Keys.FIRST_RUN_COMPLETE] ?: false)
        }
        file.parentFile?.mkdirs()
        file.writeText(json.toString(2))
        true
    }.getOrDefault(false)

    override suspend fun importData(file: File): Boolean = runCatching {
        val json = JSONObject(file.readText())
        dataStore.edit { prefs ->
            if (json.has("theme_mode")) prefs[Keys.THEME] = json.getInt("theme_mode")
            if (json.has("daily_reset_hour")) prefs[Keys.DAILY_RESET_HOUR] = json.getInt("daily_reset_hour")
            if (json.has("grace_period_minutes")) prefs[Keys.GRACE_PERIOD_MINUTES] = json.getInt("grace_period_minutes")
            if (json.has("limit_notifications")) prefs[Keys.LIMIT_NOTIFICATIONS] = json.getBoolean("limit_notifications")
            if (json.has("site_notifications")) prefs[Keys.SITE_NOTIFICATIONS] = json.getBoolean("site_notifications")
            if (json.has("monitoring_enabled")) prefs[Keys.MONITORING_ENABLED] = json.getBoolean("monitoring_enabled")
            if (json.has("first_run_complete")) prefs[Keys.FIRST_RUN_COMPLETE] = json.getBoolean("first_run_complete")
        }
        true
    }.getOrDefault(false)

    override suspend fun clearAllData(): Boolean = runCatching {
        dataStore.edit { it.clear() }
        true
    }.getOrDefault(false)
}
