package com.screentime.feature.apps.repository

import com.screentime.core.common.getMonthStartMillis
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.common.getWeekStartMillis
import com.screentime.core.database.AppDatabase
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.Goal
import com.screentime.core.domain.model.UsageHistory
import com.screentime.core.domain.model.WeeklySchedule
import com.screentime.core.domain.repository.AppRepository
import com.screentime.feature.apps.data.PackageManagerWrapper
import com.screentime.feature.apps.data.system.UsageStatsWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppsRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val packageManagerWrapper: PackageManagerWrapper,
    private val usageStatsWrapper: UsageStatsWrapper
) : AppRepository {
    
    private val appDao = database.appDao()
    
    // Apps
    override suspend fun upsertApps(apps: List<AppInfo>) = appDao.upsertApps(apps)
    
    override fun getAllApps(): Flow<List<AppInfo>> = appDao.getAllApps()
    
    override fun getApp(packageName: String): Flow<AppInfo?> = appDao.getApp(packageName)
    
    override fun getUserApps(): Flow<List<AppInfo>> = appDao.getUserApps()
    
    override suspend fun deleteApp(packageName: String) = appDao.deleteAppByPackageName(packageName)

    override suspend fun refreshInstalledApps() = syncInstalledApps()
    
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
    
    override fun getUsageHistoryForApp(packageName: String, startDate: Long, endDate: Long): Flow<List<UsageHistory>> = 
        appDao.getUsageHistoryForApp(packageName, startDate, endDate)
    
    override fun getTodayUsage(): Flow<List<UsageHistory>> =
        appDao.getUsageHistoryForDate(getTodayStartMillis())
    
    override fun getWeekUsage(): Flow<List<UsageHistory>> =
        appDao.getWeekUsage(getWeekStartMillis(), getTodayStartMillis() + 24L * 60L * 60L * 1000L)

    override fun getMonthUsage(): Flow<List<UsageHistory>> =
        appDao.getMonthUsage(getMonthStartMillis(), getTodayStartMillis() + 24L * 60L * 60L * 1000L)
    
    // Stats
    override fun getTotalScreenTimeToday(): Flow<Long> =
        appDao.getTotalScreenTimeForDate(getTodayStartMillis())
    
    override fun getTotalScreenTimeForDate(date: Long): Flow<Long> = appDao.getTotalScreenTimeForDate(date)
    
    override fun getTopApps(limit: Int, startDate: Long, endDate: Long): Flow<List<Pair<AppInfo, Long>>> =
        appDao.getTopAppsWithTime(startDate, endDate, limit).map { list ->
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
    
    // --- Feature-specific methods ---
    
    /**
     * Sync installed apps with database (called on app start, periodically)
     */
    suspend fun syncInstalledApps() {
        val installedApps = packageManagerWrapper.getLauncherApps()
        appDao.upsertApps(installedApps)
    }
    
    /**
     * Get today's usage with replay (accurate) - combines with stored limits
     */
    suspend fun getTodayUsageWithLimits(): List<AppUsageWithLimit> = withContext(Dispatchers.IO) {
        val usageList = usageStatsWrapper.getTodayUsageReplay()
        val limitsMap = appDao.getAllLimits().first().associateBy { it.packageName }
        val schedulesMap = appDao.getAllSchedules().first().groupBy { it.packageName }
        
        usageList.map { usage ->
            val limit = limitsMap[usage.packageName]
            val schedules = schedulesMap[usage.packageName] ?: emptyList()
            val todaySchedule = schedules.firstOrNull { it.dayOfWeek == Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) }
            
            AppUsageWithLimit(
                usage = usage,
                limit = limit,
                todaySchedule = todaySchedule
            )
        }
    }
    
    /**
     * Get app usage for a specific date with limit info
     */
    suspend fun getUsageForDateWithLimits(date: Long): List<AppUsageWithLimit> = withContext(Dispatchers.IO) {
        val usageList = appDao.getUsageHistoryForDate(date).first()
        val limitsMap = appDao.getAllLimits().first().associateBy { it.packageName }
        val schedulesMap = appDao.getAllSchedules().first().groupBy { it.packageName }
        
        val cal = Calendar.getInstance()
        cal.timeInMillis = date
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        
        usageList.map { usage ->
            val limit = limitsMap[usage.packageName]
            val schedules = schedulesMap[usage.packageName] ?: emptyList()
            val daySchedule = schedules.firstOrNull { it.dayOfWeek == dayOfWeek }
            
            AppUsageWithLimit(
                usage = usage,
                limit = limit,
                todaySchedule = daySchedule
            )
        }
    }
}

/**
 * Combined data class for UI - usage + limit info
 */
data class AppUsageWithLimit(
    val usage: UsageHistory,
    val limit: AppLimit?,
    val todaySchedule: WeeklySchedule?,
    val appInfo: AppInfo? = null
) {
    /** Nome legivel do app (fallback para o package name). */
    val label: String
        get() = appInfo?.label ?: usage.packageName

    val isSystemApp: Boolean
        get() = appInfo?.isSystemApp ?: false

    val effectiveLimitMillis: Long
        get() = todaySchedule?.limitMillis?.takeIf { it > 0 } ?: limit?.dailyLimitMillis ?: 0L
    
    val hasLimit: Boolean
        get() = effectiveLimitMillis > 0 && (todaySchedule?.isEnabled == true || limit?.isEnabled == true)
    
    val isOverLimit: Boolean
        get() = hasLimit && usage.totalForegroundMillis >= effectiveLimitMillis
    
    val remainingMillis: Long
        get() = if (hasLimit) maxOf(0, effectiveLimitMillis - usage.totalForegroundMillis) else 0L
    
    val progress: Float
        get() = if (hasLimit) (usage.totalForegroundMillis.toFloat() / effectiveLimitMillis).coerceIn(0f, 1f) else 0f
}