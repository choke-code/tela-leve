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