package com.screentime.core.database.repository

import com.screentime.core.common.getMonthStartMillis
import com.screentime.core.common.getTodayEndMillis
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.common.getWeekStartMillis
import com.screentime.core.database.AppDatabase
import com.screentime.core.database.dao.AppDao
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.Goal
import com.screentime.core.domain.model.UsageHistory
import com.screentime.core.domain.model.WeeklySchedule
import com.screentime.core.domain.repository.AppRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppRepositoryImpl @Inject constructor(
    private val database: AppDatabase
) : AppRepository {
    private val appDao: AppDao = database.appDao()
    
    // Apps
    override suspend fun upsertApps(apps: List<AppInfo>) = appDao.upsertApps(apps)
    
    override fun getAllApps(): Flow<List<AppInfo>> = appDao.getAllApps()
    
    override fun getApp(packageName: String): Flow<AppInfo?> = appDao.getApp(packageName)
    
    override fun getUserApps(): Flow<List<AppInfo>> = appDao.getUserApps()
    
    override suspend fun deleteApp(packageName: String) = appDao.deleteAppByPackageName(packageName)

    // Esta implementacao nao tem acesso ao PackageManager (modulo core:database);
    // a implementacao usada pelo app (feature:apps) faz a sincronizacao real.
    override suspend fun refreshInstalledApps() = Unit
    
    // Limits
    override suspend fun upsertLimit(limit: AppLimit) = appDao.upsertLimit(limit)
    
    override suspend fun deleteLimit(packageName: String) = appDao.deleteLimit(packageName)
    
    override fun getLimit(packageName: String): Flow<AppLimit?> = appDao.getLimit(packageName)
    
    override fun getAllLimits(): Flow<List<AppLimit>> = appDao.getAllLimits()
    
    override fun getEnabledLimits(): Flow<List<AppLimit>> = appDao.getEnabledLimits()
    
    // Weekly Schedules
    override suspend fun upsertSchedule(schedule: WeeklySchedule) = appDao.upsertSchedule(schedule)
    
    override suspend fun upsertSchedules(schedules: List<WeeklySchedule>) = appDao.upsertSchedules(schedules)
    
    override suspend fun deleteSchedule(packageName: String, dayOfWeek: Int) = appDao.deleteSchedule(packageName, dayOfWeek)
    
    override suspend fun deleteAllSchedulesForApp(packageName: String) = appDao.deleteAllSchedulesForApp(packageName)
    
    override fun getSchedule(packageName: String, dayOfWeek: Int): Flow<WeeklySchedule?> = appDao.getSchedule(packageName, dayOfWeek)
    
    override fun getSchedulesForApp(packageName: String): Flow<List<WeeklySchedule>> = appDao.getSchedulesForApp(packageName)
    
    override fun getAllSchedules(): Flow<List<WeeklySchedule>> = appDao.getAllSchedules()
    
    // Usage History
    override suspend fun upsertUsageHistory(history: UsageHistory) = appDao.upsertUsageHistory(history)
    
    override suspend fun upsertUsageHistories(histories: List<UsageHistory>) = appDao.upsertUsageHistories(histories)
    
    override fun getUsageHistory(packageName: String, date: Long): Flow<UsageHistory?> = appDao.getUsageHistory(packageName, date)
    
    override fun getUsageHistoryForDate(date: Long): Flow<List<UsageHistory>> = appDao.getUsageHistoryForDate(date)
    
    override fun getUsageHistorySince(startDate: Long): Flow<List<UsageHistory>> = appDao.getUsageSince(startDate)
    
    override fun getUsageHistoryForApp(packageName: String, startDate: Long, endDate: Long): Flow<List<UsageHistory>> = appDao.getUsageHistoryForApp(packageName, startDate, endDate)
    
    override fun getTodayUsage(): Flow<List<UsageHistory>> =
        appDao.getUsageHistoryForDate(getTodayStartMillis())
    
    override fun getWeekUsage(): Flow<List<UsageHistory>> {
        val weekStart = getWeekStartMillis()
        val weekEnd = getTodayEndMillis()
        return appDao.getWeekUsage(weekStart, weekEnd)
    }
    
    override fun getMonthUsage(): Flow<List<UsageHistory>> {
        val monthStart = getMonthStartMillis()
        val monthEnd = getTodayEndMillis()
        return appDao.getMonthUsage(monthStart, monthEnd)
    }
    
    // Stats
    override fun getTotalScreenTimeToday(): Flow<Long> =
        appDao.getTotalScreenTimeForDate(getTodayStartMillis())
    
    override fun getTotalScreenTimeForDate(date: Long): Flow<Long> = appDao.getTotalScreenTimeForDate(date)
    
    override fun getTopApps(limit: Int, startDate: Long, endDate: Long): Flow<List<Pair<AppInfo, Long>>> {
        return appDao.getTopAppsWithTime(startDate, endDate, limit).map { list ->
            list.map { item ->
                val appInfo = AppInfo(
                    packageName = item.packageName,
                    label = item.label,
                    iconHash = item.iconHash,
                    isSystemApp = item.isSystemApp,
                    lastUpdated = item.lastUpdated
                )
                appInfo to item.totalTime
            }
        }
    }

    // Cleanup
    override suspend fun deleteOldUsageHistory(beforeDate: Long): Int = appDao.deleteOldUsageHistory(beforeDate)

    // Metas (goals)
    override suspend fun createGoal(goal: Goal): Long = appDao.upsertGoal(goal)

    override fun getAllGoals(): Flow<List<Goal>> = appDao.getAllGoals()

    override suspend fun getAllGoalsOnce(): List<Goal> = appDao.getAllGoalsOnce()

    override suspend fun endGoalEarly(id: Long, now: Long) {
        val goal = appDao.getGoalById(id) ?: return
        if (goal.isActiveAt(now)) {
            appDao.upsertGoal(goal.copy(endedEarlyAt = now))
        }
    }

    override suspend fun getUsageForPackages(packages: List<String>, startDate: Long, endDate: Long): Long =
        if (packages.isEmpty()) 0L else appDao.getUsageSumForPackagesOnce(packages, startDate, endDate)

    override fun observeUsageForPackages(packages: List<String>, startDate: Long, endDate: Long): Flow<Long> =
        if (packages.isEmpty()) flowOf(0L) else appDao.getUsageSumForPackages(packages, startDate, endDate)
}