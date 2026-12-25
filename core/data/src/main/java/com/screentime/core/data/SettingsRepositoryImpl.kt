package com.screentime.core.data

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.screentime.core.common.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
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
        val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
    }

    private companion object {
        const val PIN_MIN_LENGTH = 4
        const val PIN_MAX_LENGTH = 6
        const val PIN_ITERATIONS = 12_000
        const val PIN_KEY_BITS = 256
        const val PIN_SALT_BYTES = 16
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

    override val pinLockEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        (prefs[Keys.PIN_LOCK_ENABLED] ?: false) &&
            !prefs[Keys.PIN_HASH].isNullOrBlank() &&
            !prefs[Keys.PIN_SALT].isNullOrBlank()
    }

    override suspend fun hasPin(): Boolean {
        val prefs = dataStore.data.first()
        return !prefs[Keys.PIN_HASH].isNullOrBlank() && !prefs[Keys.PIN_SALT].isNullOrBlank()
    }

    override suspend fun setPin(pin: String): Boolean = withContext(Dispatchers.Default) {
        if (!isValidPin(pin)) return@withContext false
        runCatching {
            val salt = ByteArray(PIN_SALT_BYTES).also { SecureRandom().nextBytes(it) }
            val hash = hashPin(pin, salt)
            dataStore.edit { prefs ->
                prefs[Keys.PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
                prefs[Keys.PIN_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
                prefs[Keys.PIN_LOCK_ENABLED] = true
            }
            true
        }.getOrDefault(false)
    }

    override suspend fun verifyPin(pin: String): Boolean = withContext(Dispatchers.Default) {
        if (!isValidPin(pin)) return@withContext false
        val prefs = dataStore.data.first()
        val saltB64 = prefs[Keys.PIN_SALT] ?: return@withContext false
        val hashB64 = prefs[Keys.PIN_HASH] ?: return@withContext false
        runCatching {
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val expected = Base64.decode(hashB64, Base64.NO_WRAP)
            val actual = hashPin(pin, salt)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    override suspend fun disablePinLock() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.PIN_LOCK_ENABLED)
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
        }
    }

    private fun isValidPin(pin: String): Boolean =
        pin.length in PIN_MIN_LENGTH..PIN_MAX_LENGTH && pin.all { it.isDigit() }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PIN_ITERATIONS, PIN_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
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
