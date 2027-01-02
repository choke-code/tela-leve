package com.screentime.core.common

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar

/** Fases da rotina de sono. */
enum class SleepPhase {
    /** 30 min antes de dormir: hora de desacelerar, ler um livro, se preparar para deitar. */
    WIND_DOWN,
    /** Horario de dormir ate o horario de acordar. */
    NIGHT,
    /** Ao acordar: bloqueio curto sugerindo tomar sol antes de usar o celular. */
    MORNING
}

data class SleepWindow(
    val phase: SleepPhase,
    val windowStartMillis: Long,
    val windowEndMillis: Long,
    val sleepAtMillis: Long,
    val wakeAtMillis: Long,
    val minutesUntilSleep: Int,
    val minutesUntilUnlock: Int,
    val sleepTimeMinutes: Int,
    val wakeTimeMinutes: Int
)

data class SleepRoutineConfig(
    val enabled: Boolean,
    val sleepTimeMinutes: Int,
    val wakeTimeMinutes: Int,
    val wakeBlockMinutes: Int
) {
    companion object {
        fun fromPreferences(prefs: SharedPreferences): SleepRoutineConfig {
            val sleep = normalizeMinutes(
                prefs.getInt(Constants.KEY_SLEEP_TIME_MINUTES, Constants.DEFAULT_SLEEP_TIME_MINUTES)
            )
            val wake = normalizeMinutes(
                prefs.getInt(Constants.KEY_WAKE_TIME_MINUTES, Constants.DEFAULT_WAKE_TIME_MINUTES)
            )
            val wakeBlock = prefs
                .getInt(Constants.KEY_WAKE_BLOCK_MINUTES, Constants.DEFAULT_WAKE_BLOCK_MINUTES)
                .coerceIn(5, 60)
            return SleepRoutineConfig(
                enabled = prefs.getBoolean(Constants.KEY_SLEEP_ROUTINE_ENABLED, false),
                sleepTimeMinutes = sleep,
                wakeTimeMinutes = wake,
                wakeBlockMinutes = wakeBlock
            )
        }

        private fun normalizeMinutes(minutes: Int): Int =
            ((minutes % 1440) + 1440) % 1440
    }
}

/**
 * Calculo puro da janela de bloqueio da rotina de sono.
 *
 * A janela comeca 30 min antes de dormir ([Constants.SLEEP_WIND_DOWN_MINUTES]),
 * passa pela noite e termina [SleepRoutineConfig.wakeBlockMinutes] depois de
 * acordar. Funciona tambem quando o horario de dormir e depois do de acordar
 * (atravessando a meia-noite).
 */
object SleepRoutineSchedule {

    /**
     * Valida horarios antes de salvar: dormir e acordar precisam ser
     * diferentes e a janela total (30 min antes + noite + bloqueio da manha)
     * precisa caber em menos de 24h para nao existir bloqueio permanente.
     */
    fun isValidConfig(sleepTimeMinutes: Int, wakeTimeMinutes: Int, wakeBlockMinutes: Int): Boolean {
        val sleep = sleepTimeMinutes.mod(1440)
        val wake = wakeTimeMinutes.mod(1440)
        val wakeBlock = wakeBlockMinutes.coerceIn(5, 60)
        val sleepDuration = (wake - sleep + 1440) % 1440
        if (sleepDuration == 0) return false
        return Constants.SLEEP_WIND_DOWN_MINUTES + sleepDuration + wakeBlock < 1440
    }

    /**
     * Proximo inicio da janela (30 min antes de dormir) estritamente depois
     * de [nowMillis]. Retorna null se a rotina estiver desligada ou invalida.
     */
    fun nextWindowStart(nowMillis: Long, config: SleepRoutineConfig): Long? {
        if (!config.enabled) return null
        if (!isValidConfig(
                config.sleepTimeMinutes,
                config.wakeTimeMinutes,
                config.wakeBlockMinutes
            )
        ) return null
        val lead = Constants.SLEEP_WIND_DOWN_MINUTES
        val startMinute = (config.sleepTimeMinutes.mod(1440) - lead + 1440) % 1440
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, startMinute / 60)
            set(Calendar.MINUTE, startMinute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /** Proximo horario de acordar depois de agora (hoje ou amanha). */
    fun nextWakeAt(nowMillis: Long, wakeTimeMinutes: Int): Long {
        val wake = wakeTimeMinutes.mod(1440)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, wake / 60)
            set(Calendar.MINUTE, wake % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun evaluate(nowMillis: Long, config: SleepRoutineConfig): SleepWindow? {
        if (!config.enabled) return null
        val sleep = config.sleepTimeMinutes.mod(1440)
        val wake = config.wakeTimeMinutes.mod(1440)
        val lead = Constants.SLEEP_WIND_DOWN_MINUTES
        val sleepDuration = (wake - sleep + 1440) % 1440
        // Horarios iguais ou janela maior que o dia inteiro sao ignorados para
        // nao existir risco de bloqueio permanente por engano.
        if (sleepDuration == 0) return null
        val totalMinutes = lead + sleepDuration + config.wakeBlockMinutes
        if (totalMinutes >= 1440) return null

        val startMinute = (sleep - lead + 1440) % 1440
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, startMinute / 60)
            set(Calendar.MINUTE, startMinute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis > nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        val windowStart = cal.timeInMillis
        val sleepAt = windowStart + lead * 60_000L
        val wakeAt = sleepAt + sleepDuration * 60_000L
        val windowEnd = wakeAt + config.wakeBlockMinutes * 60_000L
        if (nowMillis < windowStart || nowMillis >= windowEnd) return null

        val phase = when {
            nowMillis < sleepAt -> SleepPhase.WIND_DOWN
            nowMillis < wakeAt -> SleepPhase.NIGHT
            else -> SleepPhase.MORNING
        }
        return SleepWindow(
            phase = phase,
            windowStartMillis = windowStart,
            windowEndMillis = windowEnd,
            sleepAtMillis = sleepAt,
            wakeAtMillis = wakeAt,
            minutesUntilSleep = ceilMinutes(sleepAt - nowMillis),
            minutesUntilUnlock = ceilMinutes(windowEnd - nowMillis),
            sleepTimeMinutes = sleep,
            wakeTimeMinutes = wake
        )
    }

    /** Janela ativa no momento, respeitando o "desbloquear por hoje". */
    fun activeWindow(context: Context, nowMillis: Long): SleepWindow? {
        val prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val config = SleepRoutineConfig.fromPreferences(prefs)
        val window = evaluate(nowMillis, config) ?: return null
        if (isBypassed(prefs, window.windowStartMillis)) return null
        return window
    }

    fun isBypassed(prefs: SharedPreferences, windowStartMillis: Long): Boolean =
        prefs.getLong(Constants.KEY_SLEEP_BYPASS_WINDOW_START, -1L) == windowStartMillis

    /** Libera o restante da janela atual (a proxima noite volta a bloquear). */
    fun bypassCurrentWindow(context: Context, windowStartMillis: Long) {
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(Constants.KEY_SLEEP_BYPASS_WINDOW_START, windowStartMillis)
            .apply()
    }

    private fun ceilMinutes(millis: Long): Int =
        ((millis.coerceAtLeast(1L) + 59_999L) / 60_000L).toInt()
}
