package com.screentime.feature.apps.data.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import com.screentime.core.common.Constants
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
        
        val events = usageStatsManager.queryEvents(todayStart - Constants.USAGE_EVENTS_REQUERY_OVERLAP_MS, now)
        if (events == null) return@withContext emptyList()
        
        // Track foreground sessions per package
        val sessions = mutableMapOf<String, MutableList<Session>>()
        var currentForeground: String? = null
        var lastForegroundTime = todayStart
        
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                // Previous app went to background
                if (currentForeground != null) {
                    val duration = event.timeStamp - lastForegroundTime
                    if (duration > 0) {
                        sessions.getOrPut(currentForeground) { mutableListOf() }
                            .add(Session(lastForegroundTime, event.timeStamp, duration))
                    }
                }
                currentForeground = event.packageName
                lastForegroundTime = event.timeStamp
                
            } else if (event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND) {
                if (event.packageName == currentForeground) {
                    val duration = event.timeStamp - lastForegroundTime
                    if (duration > 0) {
                        sessions.getOrPut(currentForeground) { mutableListOf() }
                            .add(Session(lastForegroundTime, event.timeStamp, duration))
                    }
                    currentForeground = null
                }
            }
        }
        
        // Add current foreground session if still active
        if (currentForeground != null) {
            val duration = now - lastForegroundTime
            if (duration > 0) {
                sessions.getOrPut(currentForeground) { mutableListOf() }
                    .add(Session(lastForegroundTime, now, duration))
            }
        }
        
        // Convert to UsageHistory
        sessions.map { (pkg, sessionList) ->
            val totalTime = sessionList.sumOf { it.duration }
            val launchCount = sessionList.size
            val lastEvent = sessionList.maxByOrNull { it.endTime }?.endTime ?: 0L
            
            UsageHistory(
                packageName = pkg,
                date = todayStart,
                totalForegroundMillis = totalTime,
                launchCount = launchCount,
                lastEventTimestamp = lastEvent
            )
        }.toList()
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
     * "agora"). Cada dia tenta primeiro o replay de eventos (mais fiel) e cai
     * para os agregados do sistema quando os eventos nao estao mais retidos.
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
            result += usageForDayInternal(dayStart, dayEnd)
        }
        result
    }

    /** Uso agregado por app para um unico dia (00:00 de [dayStart] ate [dayEnd]). */
    suspend fun getUsageForDay(dayStart: Long, dayEnd: Long): List<UsageHistory> =
        withContext(Dispatchers.IO) {
            if (dayEnd <= dayStart) emptyList() else usageForDayInternal(dayStart, dayEnd)
        }

    private fun usageForDayInternal(dayStart: Long, dayEnd: Long): List<UsageHistory> {
        val fromEvents = replayEventsForDay(dayStart, dayEnd)
        if (fromEvents.isNotEmpty()) return fromEvents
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
            }
        }

        if (!sawSessionEvent) return emptyList()
        currentPkg?.let { pkg ->
            addClippedDuration(totals, pkg, currentStart, dayEnd, dayStart, dayEnd)
        }

        return totals.mapNotNull { (pkg, total) ->
            if (total <= 0) return@mapNotNull null
            UsageHistory(
                packageName = pkg,
                date = dayStart,
                totalForegroundMillis = total,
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
        val stats = runCatching {
            usageStatsManager.queryAndAggregateUsageStats(dayStart, dayEnd)
        }.getOrNull() ?: return emptyList()
        return stats.values.mapNotNull { stat ->
            val pkg = stat.packageName ?: return@mapNotNull null
            val total = stat.totalTimeInForeground
            if (total <= 0) return@mapNotNull null
            UsageHistory(
                packageName = pkg,
                date = dayStart,
                totalForegroundMillis = total,
                launchCount = 0,
                lastEventTimestamp = stat.lastTimeUsed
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
    private data class Session(
        val startTime: Long,
        val endTime: Long,
        val duration: Long
    )
    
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