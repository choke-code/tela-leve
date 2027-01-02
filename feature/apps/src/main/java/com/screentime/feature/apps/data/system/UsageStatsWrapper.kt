package com.screentime.feature.apps.data.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.common.getTodayEndMillis
import com.screentime.core.common.getWeekStartMillis
import com.screentime.core.common.getMonthStartMillis
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.UsageHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject

class UsageStatsWrapper @Inject constructor(
    private val context: Context
) {
    
    private val usageStatsManager = context.getSystemService(UsageStatsManager::class.java)
    
    /**
     * Get aggregated usage stats for today using queryEvents replay (more accurate than buckets)
     * Based on ReClaim technique: replay events since midnight, clip to today window
     */
    suspend fun getTodayUsageReplay(): List<UsageHistory> = withContext(Dispatchers.IO) {
        val todayStart = getTodayStartMillis()
        val now = System.currentTimeMillis()
        replayEventsForDay(todayStart, now)
    }
    
    /**
     * Get usage stats for a date range using buckets (fallback)
     */
    suspend fun getUsageStatsRange(startTime: Long, endTime: Long): List<UsageStats> = withContext(Dispatchers.IO) {
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            startTime,
            endTime
        )
        stats?.toList() ?: emptyList()
    }
    
    /**
     * Get today's usage from buckets (less accurate, but faster)
     */
    suspend fun getTodayUsageBuckets(): List<UsageHistory> = withContext(Dispatchers.IO) {
        val todayStart = getTodayStartMillis()
        val todayEnd = getTodayEndMillis()
        
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            todayStart,
            todayEnd
        ) ?: return@withContext emptyList()
        
        // Aggregate by package (buckets may have duplicates)
        val aggregated = mutableMapOf<String, MutableUsageData>()
        
        for (stat in stats) {
            val pkg = stat.packageName
            val data = aggregated.getOrPut(pkg) {
                MutableUsageData(pkg, todayStart)
            }
            data.totalTime += stat.totalTimeInForeground
            // Note: launchCount not available in bucket stats, will be 0
            if (stat.lastTimeUsed > data.lastEvent) {
                data.lastEvent = stat.lastTimeUsed
            }
        }
        
        aggregated.values.map { it.toUsageHistory() }.toList()
    }
    
    /**
     * Get usage for a specific week
     */
    suspend fun getWeekUsage(): List<UsageHistory> = withContext(Dispatchers.IO) {
        val weekStart = getWeekStartMillis()
        val weekEnd = getTodayEndMillis()
        
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_WEEKLY,
            weekStart,
            weekEnd
        ) ?: return@withContext emptyList()
        
        val aggregated = mutableMapOf<String, MutableUsageData>()
        
        for (stat in stats) {
            val pkg = stat.packageName
            val data = aggregated.getOrPut(pkg) {
                MutableUsageData(pkg, weekStart)
            }
            data.totalTime += stat.totalTimeInForeground
            // Note: launchCount not available in bucket stats, will be 0
            if (stat.lastTimeUsed > data.lastEvent) {
                data.lastEvent = stat.lastTimeUsed
            }
        }
        
        aggregated.values.map { it.toUsageHistory() }.toList()
    }
    
    /**
     * Get usage for a specific month
     */
    suspend fun getMonthUsage(): List<UsageHistory> = withContext(Dispatchers.IO) {
        val monthStart = getMonthStartMillis()
        val monthEnd = getTodayEndMillis()
        
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_MONTHLY,
            monthStart,
            monthEnd
        ) ?: return@withContext emptyList()
        
        val aggregated = mutableMapOf<String, MutableUsageData>()
        
        for (stat in stats) {
            val pkg = stat.packageName
            val data = aggregated.getOrPut(pkg) {
                MutableUsageData(pkg, monthStart)
            }
            data.totalTime += stat.totalTimeInForeground
            // Note: launchCount not available in bucket stats, will be 0
            if (stat.lastTimeUsed > data.lastEvent) {
                data.lastEvent = stat.lastTimeUsed
            }
        }
        
        aggregated.values.map { it.toUsageHistory() }.toList()
    }
    
    /**
     * Importa o historico diario de uso direto do UsageStats do sistema.
     *
     * [dayStarts] deve vir em ordem cronologica (mais antigo primeiro), com o
     * inicio de cada dia local. O ultimo dia vai ate [lastDayEnd] (normalmente
     * "agora"). Usa somente o replay de eventos: dias sem eventos retornam
     * vazio para nao sobrescrever o historico com agregados antigos/corrompidos.
     */
    suspend fun getHistoricalUsage(
        dayStarts: List<Long>,
        lastDayEnd: Long
    ): List<UsageHistory> = withContext(Dispatchers.IO) {
        if (dayStarts.isEmpty()) return@withContext emptyList()
        val result = mutableListOf<UsageHistory>()
        dayStarts.forEachIndexed { index, dayStart ->
            val dayEnd = dayStarts.getOrNull(index + 1) ?: lastDayEnd
            if (dayEnd <= dayStart) return@forEachIndexed
            result += usageForDayInternal(dayStart, dayEnd, allowBucketFallback = false)
        }
        result
    }

    /** Uso agregado por app para um unico dia (00:00 de [dayStart] ate [dayEnd]). */
    suspend fun getUsageForDay(dayStart: Long, dayEnd: Long): List<UsageHistory> =
        withContext(Dispatchers.IO) {
            if (dayEnd <= dayStart) return@withContext emptyList()
            // Fallback por bucket so e confiavel para o dia corrente.
            val allowBucketFallback = dayStart == getTodayStartMillis()
            usageForDayInternal(dayStart, dayEnd, allowBucketFallback)
        }

    private fun usageForDayInternal(
        dayStart: Long,
        dayEnd: Long,
        allowBucketFallback: Boolean
    ): List<UsageHistory> {
        val fromEvents = replayEventsForDay(dayStart, dayEnd)
        if (fromEvents.isNotEmpty() || !allowBucketFallback) return fromEvents
        return bucketedUsageForDay(dayStart, dayEnd)
    }

    private fun replayEventsForDay(dayStart: Long, dayEnd: Long): List<UsageHistory> {
        // Volta algumas horas alem da meia-noite para capturar sessoes que
        // comecaram no dia anterior e continuaram depois das 00:00.
        val queryStart = maxOf(dayStart - SESSION_LOOKBACK_MS, 0L)
        val events = runCatching { usageStatsManager.queryEvents(queryStart, dayEnd) }.getOrNull()
            ?: return emptyList()

        val totals = mutableMapOf<String, Long>()
        val launches = mutableMapOf<String, Int>()
        val lastEvents = mutableMapOf<String, Long>()
        var currentPkg: String? = null
        var currentStart = dayStart
        var sawSessionEvent = false

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    val pkg = event.packageName ?: continue
                    sawSessionEvent = true
                    val previous = currentPkg
                    if (previous != null) {
                        addClippedDuration(totals, previous, currentStart, event.timeStamp, dayStart, dayEnd)
                    }
                    currentPkg = pkg
                    currentStart = event.timeStamp
                    if (event.timeStamp in dayStart until dayEnd) {
                        launches[pkg] = (launches[pkg] ?: 0) + 1
                        lastEvents[pkg] = maxOf(lastEvents[pkg] ?: 0L, event.timeStamp)
                    }
                }

                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val pkg = event.packageName ?: continue
                    if (pkg == currentPkg) {
                        sawSessionEvent = true
                        addClippedDuration(totals, pkg, currentStart, event.timeStamp, dayStart, dayEnd)
                        currentPkg = null
                    }
                }

                // Tela apagada/bloqueada: encerra a sessao para nao contar o periodo.
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    val pkg = currentPkg
                    if (pkg != null) {
                        addClippedDuration(totals, pkg, currentStart, event.timeStamp, dayStart, dayEnd)
                        currentPkg = null
                    }
                }
            }
        }

        if (!sawSessionEvent) return emptyList()
        currentPkg?.let { pkg ->
            addClippedDuration(totals, pkg, currentStart, dayEnd, dayStart, dayEnd)
        }

        val dayDuration = (dayEnd - dayStart).coerceAtLeast(0L)
        return totals.mapNotNull { (pkg, total) ->
            // Defensivo: nenhum app pode passar da duracao total do dia.
            val clipped = total.coerceAtMost(dayDuration)
            if (clipped <= 0L) return@mapNotNull null
            UsageHistory(
                packageName = pkg,
                date = dayStart,
                totalForegroundMillis = clipped,
                launchCount = launches[pkg] ?: 0,
                lastEventTimestamp = lastEvents[pkg] ?: 0L
            )
        }
    }

    private fun addClippedDuration(
        totals: MutableMap<String, Long>,
        packageName: String,
        start: Long,
        end: Long,
        dayStart: Long,
        dayEnd: Long
    ) {
        val from = maxOf(start, dayStart)
        val to = minOf(end, dayEnd)
        if (to > from) {
            totals[packageName] = (totals[packageName] ?: 0L) + (to - from)
        }
    }

    private fun bucketedUsageForDay(dayStart: Long, dayEnd: Long): List<UsageHistory> {
        val dayDuration = dayEnd - dayStart
        if (dayDuration <= 0L) return emptyList()
        val stats = runCatching {
            usageStatsManager.queryAndAggregateUsageStats(dayStart, dayEnd)
        }.getOrNull() ?: return emptyList()
        return stats.values.mapNotNull { stat ->
            val pkg = stat.packageName ?: return@mapNotNull null
            val total = stat.totalTimeInForeground
            // Agregados antigos podem vir de outro dia ou acima da duracao do dia.
            if (total <= 0L || total > dayDuration) return@mapNotNull null
            val lastUsed = stat.lastTimeUsed
            if (lastUsed != 0L && lastUsed !in dayStart..dayEnd) return@mapNotNull null
            UsageHistory(
                packageName = pkg,
                date = dayStart,
                totalForegroundMillis = total.coerceAtMost(dayDuration),
                launchCount = 0,
                lastEventTimestamp = lastUsed
            )
        }
    }

    /**
     * Check if usage stats permission is granted
     */
    fun hasPermission(): Boolean {
        val appOps = context.getSystemService(android.app.AppOpsManager::class.java)
        val mode = appOps.checkOpNoThrow(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            context.packageName
        )
        return mode == android.app.AppOpsManager.MODE_ALLOWED
    }
    
    companion object {
        private const val SESSION_LOOKBACK_MS = 6 * 60 * 60 * 1000L
    }

    // Helper classes
    private data class MutableUsageData(
        val packageName: String,
        val date: Long,
        var totalTime: Long = 0,
        var launchCount: Int = 0,
        var lastEvent: Long = 0
    ) {
        fun toUsageHistory(): UsageHistory = UsageHistory(
            packageName = packageName,
            date = date,
            totalForegroundMillis = totalTime,
            launchCount = launchCount,
            lastEventTimestamp = lastEvent
        )
    }
}