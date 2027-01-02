package com.screentime.core.domain.repository

import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.Goal
import com.screentime.core.domain.model.UsageHistory
import com.screentime.core.domain.model.WeeklySchedule
import kotlinx.coroutines.flow.Flow

interface AppRepository {
    // Apps
    suspend fun upsertApps(apps: List<AppInfo>)
    fun getAllApps(): Flow<List<AppInfo>>
    fun getApp(packageName: String): Flow<AppInfo?>
    fun getUserApps(): Flow<List<AppInfo>> // não-system apps
    suspend fun deleteApp(packageName: String)

    /** Re-sincroniza a lista de apps instalados com o banco (chamar na inicializacao). */
    suspend fun refreshInstalledApps()
    
    // Limits
    suspend fun upsertLimit(limit: AppLimit)
    suspend fun deleteLimit(packageName: String)
    fun getLimit(packageName: String): Flow<AppLimit?>
    fun getAllLimits(): Flow<List<AppLimit>>
    fun getEnabledLimits(): Flow<List<AppLimit>>
    
    // Weekly Schedules
    suspend fun upsertSchedule(schedule: WeeklySchedule)
    suspend fun upsertSchedules(schedules: List<WeeklySchedule>)
    suspend fun deleteSchedule(packageName: String, dayOfWeek: Int)
    suspend fun deleteAllSchedulesForApp(packageName: String)
    fun getSchedule(packageName: String, dayOfWeek: Int): Flow<WeeklySchedule?>
    fun getSchedulesForApp(packageName: String): Flow<List<WeeklySchedule>>
    fun getAllSchedules(): Flow<List<WeeklySchedule>>
    
    // Usage History
    suspend fun upsertUsageHistory(history: UsageHistory)
    suspend fun upsertUsageHistories(histories: List<UsageHistory>)
    fun getUsageHistory(packageName: String, date: Long): Flow<UsageHistory?>
    fun getUsageHistoryForDate(date: Long): Flow<List<UsageHistory>>
    fun getUsageHistorySince(startDate: Long): Flow<List<UsageHistory>>
    fun getUsageHistoryForApp(packageName: String, startDate: Long, endDate: Long): Flow<List<UsageHistory>>
    fun getTodayUsage(): Flow<List<UsageHistory>>
    fun getWeekUsage(): Flow<List<UsageHistory>>
    fun getMonthUsage(): Flow<List<UsageHistory>>
    
    // Stats
    fun getTotalScreenTimeToday(): Flow<Long>
    fun getTotalScreenTimeForDate(date: Long): Flow<Long>
    fun getTopApps(limit: Int, startDate: Long, endDate: Long): Flow<List<Pair<AppInfo, Long>>>

    // Cleanup
    suspend fun deleteOldUsageHistory(beforeDate: Long): Int

    // Metas (goals)
    suspend fun createGoal(goal: Goal): Long
    fun getAllGoals(): Flow<List<Goal>>
    suspend fun getAllGoalsOnce(): List<Goal>
    suspend fun endGoalEarly(id: Long, now: Long = System.currentTimeMillis())
    suspend fun getUsageForPackages(packages: List<String>, startDate: Long, endDate: Long): Long
    fun observeUsageForPackages(packages: List<String>, startDate: Long, endDate: Long): Flow<Long>

    /** Meta ativa que inclui o app, se houver. */
    suspend fun getActiveGoalForPackage(packageName: String, now: Long = System.currentTimeMillis()): Goal? =
        getAllGoalsOnce().firstOrNull { it.isActiveAt(now) && it.packages.contains(packageName) }

    /** Existe alguma meta ativa (usado para impedir desligar o PIN com meta em andamento). */
    suspend fun hasActiveGoal(now: Long = System.currentTimeMillis()): Boolean =
        getAllGoalsOnce().any { it.isActiveAt(now) }
}