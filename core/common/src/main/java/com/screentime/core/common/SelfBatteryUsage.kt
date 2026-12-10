package com.screentime.core.common

import android.content.Context
import android.os.Process

/**
 * Quanto o proprio Tela Leve gastou de bateria.
 *
 * O Android nao entrega a apps comuns o consumo por app: `batterystats` exige a
 * permissao DUMP e `BatteryStatsManager` e API de sistema. O que da para medir
 * com honestidade e o tempo de CPU do processo do app
 * ([Process.getElapsedCpuTime]), que cobre o monitor e a VPN porque os dois
 * rodam no mesmo processo. Esse tempo e acumulado em baldes de 1 hora e
 * convertido em energia com um fator medio (core ARM ativo, ~0,8 W a 3,85 V).
 *
 * Tudo o que a tela mostra vem daqui -- inclusive o aviso de que e estimativa.
 */
object SelfBatteryUsage {

    private const val PREFS = "tela_leve_self_usage"
    private const val KEY_LAST_CPU = "last_cpu_ms"
    private const val KEY_LAST_PRUNE = "last_prune_hour"
    private const val KEY_PREFIX = "h"

    private const val HOUR_MS = 60L * 60L * 1000L
    private const val KEEP_HOURS = 35L * 24L

    /** So grava quando o processo acumulou CPU suficiente (evita escrita a cada poll). */
    private const val MIN_DELTA_MS = 10_000L

    /** Capacidade de referencia usada para chegar no percentual (nao ha API publica). */
    const val REFERENCE_CAPACITY_MAH = 5_000f

    /** Energia media por segundo de CPU do app (ordem de grandeza, nao medicao do aparelho). */
    private const val MAH_PER_CPU_SECOND = 0.0578f

    data class Period(val cpuMillis: Long) {
        val estimatedMah: Float
            get() = cpuMillis / 1000f * MAH_PER_CPU_SECOND

        val percent: Float
            get() = estimatedMah / REFERENCE_CAPACITY_MAH * 100f
    }

    data class Report(
        val last24h: Period,
        val last7d: Period,
        val last30d: Period,
        /** Existe algum dado gravado? (falso em instalacao nova, antes do primeiro uso) */
        val hasData: Boolean
    ) {
        companion object {
            val EMPTY = Report(Period(0), Period(0), Period(0), hasData = false)
        }
    }

    /**
     * Le o relogio de CPU do processo e soma a diferenca ao balde da hora atual.
     * Pode ser chamado com frequencia: grava no maximo a cada 10s de CPU e so
     * faz uma leitura simples de SharedPreferences.
     */
    @Synchronized
    fun record(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val total = Process.getElapsedCpuTime()
        val last = prefs.getLong(KEY_LAST_CPU, -1L)

        if (last < 0L) {
            // Primeira amostra: so guarda a referencia.
            prefs.edit().putLong(KEY_LAST_CPU, total).apply()
            return
        }
        if (total < last) {
            // O processo reiniciou e o contador voltou para perto de zero.
            prefs.edit().putLong(KEY_LAST_CPU, total).apply()
            return
        }

        val delta = total - last
        if (delta < MIN_DELTA_MS) return

        val hour = System.currentTimeMillis() / HOUR_MS
        val key = KEY_PREFIX + hour
        val editor = prefs.edit()
            .putLong(key, prefs.getLong(key, 0L) + delta)
            .putLong(KEY_LAST_CPU, total)

        val lastPrune = prefs.getLong(KEY_LAST_PRUNE, 0L)
        if (hour - lastPrune >= 24L) {
            prefs.all.keys.forEach { stored ->
                if (stored.startsWith(KEY_PREFIX)) {
                    val storedHour = stored.removePrefix(KEY_PREFIX).toLongOrNull()
                    if (storedHour != null && storedHour < hour - KEEP_HOURS) {
                        editor.remove(stored)
                    }
                }
            }
            editor.putLong(KEY_LAST_PRUNE, hour)
        }
        editor.apply()
    }

    /** Soma os baldes em janelas moveis de 24h, 7 dias e 30 dias. */
    @Synchronized
    fun report(context: Context): Report {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val entries = prefs.all.entries
            .mapNotNull { (stored, value) ->
                if (!stored.startsWith(KEY_PREFIX)) return@mapNotNull null
                val hour = stored.removePrefix(KEY_PREFIX).toLongOrNull() ?: return@mapNotNull null
                val cpu = (value as? Long) ?: return@mapNotNull null
                hour to cpu
            }

        if (entries.isEmpty()) return Report.EMPTY

        val currentHour = System.currentTimeMillis() / HOUR_MS
        fun sum(hours: Long): Long = entries
            .filter { it.first > currentHour - hours }
            .sumOf { it.second }

        val day = sum(24L)
        val week = sum(24L * 7L)
        val month = sum(24L * 30L)

        return Report(
            last24h = Period(day),
            last7d = Period(week),
            last30d = Period(month),
            hasData = entries.any { it.second > 0L }
        )
    }
}
