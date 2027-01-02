package com.screentime.feature.apps.repository

import android.content.Context
import androidx.room.withTransaction
import com.screentime.core.common.Constants
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.database.AppDatabase
import com.screentime.core.domain.model.UsageHistory
import com.screentime.feature.apps.data.system.UsageStatsWrapper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Traz para o banco local o historico de uso dos ultimos dias que o Android
 * guarda em UsageStats. Assim a Home e as Estatisticas mostram o uso de antes
 * da instalacao/abertura do Tela Leve.
 *
 * - Dias passados: gravados uma vez por dia (o monitor so grava o dia atual).
 * - Hoje: combinado por MAX com o que o monitor ja contabilizou, para cobrir o
 *   uso anterior ao servico sem nunca dobrar a contagem.
 */
@Singleton
class UsageHistoryImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val usageStatsWrapper: UsageStatsWrapper
) {
    private val prefs by lazy {
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    suspend fun importIfNeeded() = withContext(Dispatchers.IO) {
        if (!usageStatsWrapper.hasPermission()) return@withContext

        val now = System.currentTimeMillis()
        val todayStart = getTodayStartMillis()
        val lastFullImportDay = prefs.getLong(Constants.KEY_HISTORY_IMPORT_DAY, 0L)

        if (lastFullImportDay != todayStart) {
            importPastDays(todayStart)
            prefs.edit().putLong(Constants.KEY_HISTORY_IMPORT_DAY, todayStart).apply()
        }

        val lastTodayImport = prefs.getLong(Constants.KEY_HISTORY_IMPORT_TODAY, 0L)
        if (lastTodayImport < todayStart || now - lastTodayImport >= TODAY_IMPORT_INTERVAL_MS) {
            val todayHistory = usageStatsWrapper.getUsageForDay(todayStart, now)
            mergeToday(todayStart, todayHistory, now)
            prefs.edit().putLong(Constants.KEY_HISTORY_IMPORT_TODAY, now).apply()
        }
    }

    private suspend fun importPastDays(todayStart: Long) {
        val dayStarts = buildDayStarts(Constants.HISTORY_IMPORT_DAYS)
        val dayEndByStart = dayStarts.zipWithNext().toMap()
        val pastDays = dayStarts.filter { it < todayStart }
        if (pastDays.isEmpty()) return
        val histories = usageStatsWrapper.getHistoricalUsage(pastDays, todayStart)
            .filter { history ->
                if (history.date >= todayStart) return@filter false
                val dayEnd = dayEndByStart[history.date] ?: (history.date + DAY_MS)
                val dayDuration = dayEnd - history.date
                // Descarta dias vazios ou com total impossivel (maior que o dia).
                history.totalForegroundMillis > 0L &&
                    history.totalForegroundMillis <= dayDuration
            }
        if (histories.isEmpty()) return
        database.withTransaction {
            database.appDao().upsertUsageHistories(histories)
        }
    }

    private suspend fun mergeToday(
        todayStart: Long,
        imported: List<UsageHistory>,
        now: Long
    ) {
        if (imported.isEmpty()) return
        val elapsedToday = (now - todayStart).coerceIn(0L, DAY_MS)
        val importedByPackage = imported.associateBy { it.packageName }
        database.withTransaction {
            val dao = database.appDao()
            val storedByPackage = dao.getUsageHistoryForDateOnce(todayStart)
                .associateBy { it.packageName }
            val toWrite = ArrayList<UsageHistory>()
            val packages = storedByPackage.keys + importedByPackage.keys
            for (pkg in packages) {
                val stored = storedByPackage[pkg]
                val fresh = importedByPackage[pkg]?.takeIf { candidate ->
                    // Nao aceita total vindo de bucket/replay acima do tempo decorrido.
                    candidate.totalForegroundMillis > 0L &&
                        candidate.totalForegroundMillis <= elapsedToday
                }
                val total = maxOf(
                    stored?.totalForegroundMillis ?: 0L,
                    fresh?.totalForegroundMillis ?: 0L
                )
                val launches = maxOf(stored?.launchCount ?: 0, fresh?.launchCount ?: 0)
                val freshLastEvent = fresh?.lastEventTimestamp
                    ?.takeIf { it in todayStart..now } ?: 0L
                val lastEvent = maxOf(
                    stored?.lastEventTimestamp ?: 0L,
                    freshLastEvent
                )
                if (stored != null &&
                    stored.totalForegroundMillis >= total &&
                    stored.launchCount >= launches &&
                    stored.lastEventTimestamp >= lastEvent
                ) continue
                if (total <= 0L && launches == 0) continue
                toWrite.add(
                    UsageHistory(
                        packageName = pkg,
                        date = todayStart,
                        totalForegroundMillis = total,
                        launchCount = launches,
                        lastEventTimestamp = lastEvent
                    )
                )
            }
            if (toWrite.isNotEmpty()) dao.upsertUsageHistories(toWrite)
        }
    }

    /** Inicios de dia (00:00 local), do mais antigo ate hoje, respeitando horario de verao. */
    private fun buildDayStarts(days: Int): List<Long> {
        val count = days.coerceAtLeast(1)
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val result = ArrayList<Long>(count)
        for (offset in count - 1 downTo 0) {
            val cal = Calendar.getInstance()
            cal.timeInMillis = today
            cal.add(Calendar.DAY_OF_MONTH, -offset)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            result.add(cal.timeInMillis)
        }
        return result
    }

    companion object {
        private const val TODAY_IMPORT_INTERVAL_MS = 5 * 60_000L
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
