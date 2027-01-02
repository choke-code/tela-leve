package com.screentime.core.common

object Constants {
    // Preferences keys
    const val PREFS_NAME = "screen_time_prefs"
    const val KEY_THEME = "theme"
    const val KEY_FIRST_RUN = "first_run"
    const val KEY_DAILY_RESET_HOUR = "daily_reset_hour"
    const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    const val KEY_VPN_ENABLED = "vpn_enabled"
    const val KEY_AUTO_START_VPN = "auto_start_vpn"
    const val KEY_GRACE_PERIOD_MINUTES = "grace_period_minutes"
    const val KEY_HISTORY_IMPORT_DAY = "history_import_day"
    const val KEY_HISTORY_IMPORT_TODAY = "history_import_today_ms"

    // Rotina de sono (espelhado em SharedPreferences para o servico de bloqueio)
    const val KEY_SLEEP_ROUTINE_ENABLED = "sleep_routine_enabled"
    const val KEY_SLEEP_TIME_MINUTES = "sleep_time_minutes"
    const val KEY_WAKE_TIME_MINUTES = "wake_time_minutes"
    const val KEY_WAKE_BLOCK_MINUTES = "wake_block_minutes"
    const val KEY_SLEEP_BYPASS_WINDOW_START = "sleep_bypass_window_start"
    const val KEY_SLEEP_LAST_NOTIFIED_WINDOW_START = "sleep_last_notified_window_start"

    /** Bloqueio comeca 30 min antes de dormir. */
    const val SLEEP_WIND_DOWN_MINUTES = 30
    const val DEFAULT_SLEEP_TIME_MINUTES = 22 * 60 + 30 // 22:30
    const val DEFAULT_WAKE_TIME_MINUTES = 7 * 60 // 07:00
    const val DEFAULT_WAKE_BLOCK_MINUTES = 20

    /** Detecta o sono sozinho depois de 30 min com a tela apagada no horario de dormir. */
    const val SLEEP_AUTO_DETECT_MINUTES = 30

    /** Depois de 30 min do horario de acordar, pergunta se acordou na hora certa. */
    const val SLEEP_CONFIRM_DELAY_MINUTES = 30

    /** Quantos dias de historico do sistema sao importados para o banco local. */
    const val HISTORY_IMPORT_DAYS = 30
    
    // Theme
    enum class ThemeMode(val value: Int) {
        SYSTEM(0), LIGHT(1), DARK(2)
    }
    
    // Days of week (Calendar constants)
    const val DAY_SUNDAY = 1
    const val DAY_MONDAY = 2
    const val DAY_TUESDAY = 3
    const val DAY_WEDNESDAY = 4
    const val DAY_THURSDAY = 5
    const val DAY_FRIDAY = 6
    const val DAY_SATURDAY = 7
    
    val DAYS_OF_WEEK = listOf(DAY_SUNDAY, DAY_MONDAY, DAY_TUESDAY, DAY_WEDNESDAY, DAY_THURSDAY, DAY_FRIDAY, DAY_SATURDAY)
    
    val DAY_NAMES = mapOf(
        DAY_SUNDAY to "Domingo",
        DAY_MONDAY to "Segunda",
        DAY_TUESDAY to "Terça",
        DAY_WEDNESDAY to "Quarta",
        DAY_THURSDAY to "Quinta",
        DAY_FRIDAY to "Sexta",
        DAY_SATURDAY to "Sábado"
    )
    
    val DAY_NAMES_SHORT = mapOf(
        DAY_SUNDAY to "Dom",
        DAY_MONDAY to "Seg",
        DAY_TUESDAY to "Ter",
        DAY_WEDNESDAY to "Qua",
        DAY_THURSDAY to "Qui",
        DAY_FRIDAY to "Sex",
        DAY_SATURDAY to "Sáb"
    )
    
    // Default values
    const val DEFAULT_DAILY_RESET_HOUR = 0 // Meia-noite
    const val DEFAULT_GRACE_PERIOD_MINUTES = 5
    const val DEFAULT_GRACE_PERIOD_MILLIS = 5 * 60 * 1000L // 5 minutos
    
    // Usage stats
    const val USAGE_EVENTS_POLL_INTERVAL_MS = 900L
    const val USAGE_EVENTS_REQUERY_OVERLAP_MS = 15_000L
    
    // VPN
    const val DNS_SERVER_IPV4 = "8.8.8.8"
    const val DNS_SERVER_IPV6 = "2001:4860:4860::8888"
    const val DNS_PORT = 53
    
    // Broadcast actions
    const val ACTION_APP_LIMIT_REACHED = "com.screentime.app.ACTION_APP_LIMIT_REACHED"
    const val ACTION_SITE_BLOCKED = "com.screentime.app.ACTION_SITE_BLOCKED"
    const val ACTION_DAILY_RESET = "com.screentime.app.ACTION_DAILY_RESET"
    const val ACTION_VPN_STATUS_CHANGED = "com.screentime.app.ACTION_VPN_STATUS_CHANGED"
    const val ACTION_REFRESH_DOMAIN_TRIE = "com.screentime.app.ACTION_REFRESH_DOMAIN_TRIE"
    const val ACTION_APP_UNLOCKED = "com.screentime.app.ACTION_APP_UNLOCKED"
    
    // Notification channels
    const val CHANNEL_APP_LIMITS = "app_limits"
    const val CHANNEL_SITE_BLOCKS = "site_blocks"
    const val CHANNEL_SYSTEM = "system"
    
    // Intents
    const val SETTINGS_USAGE_ACCESS = "android.settings.USAGE_ACCESS_SETTINGS"
    const val SETTINGS_OVERLAY = "android.settings.action.MANAGE_OVERLAY_PERMISSION"
    const val SETTINGS_BATTERY_OPTIMIZATION = "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"
    const val SETTINGS_VPN = "android.settings.VPN_SETTINGS"
    
    // Samsung specific
    const val SAMSUNG_NEVER_SLEEPING_ACTION = "com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY"
    const val SAMSUNG_NEVER_SLEEPING_PACKAGE = "com.samsung.android.lool"
    const val SAMSUNG_NEVER_SLEEPING_TYPE = 2
}