package com.screentime.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.Goal
import com.screentime.core.domain.model.UsageHistory
import com.screentime.core.domain.model.WeeklySchedule
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Apps
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApps(apps: List<AppInfo>)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApp(app: AppInfo)
    
    @Query("SELECT * FROM apps WHERE packageName = :packageName")
    fun getApp(packageName: String): Flow<AppInfo?>
    
    @Query("SELECT * FROM apps WHERE isSystemApp = 0 ORDER BY label ASC")
    fun getUserApps(): Flow<List<AppInfo>>
    
    @Query("SELECT * FROM apps ORDER BY label ASC")
    fun getAllApps(): Flow<List<AppInfo>>
    
    @Delete
    suspend fun deleteApp(app: AppInfo)
    
    @Query("DELETE FROM apps WHERE packageName = :packageName")
    suspend fun deleteAppByPackageName(packageName: String)
    
    // App Limits
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLimit(limit: AppLimit)
    
    @Query("SELECT * FROM app_limits WHERE packageName = :packageName")
    fun getLimit(packageName: String): Flow<AppLimit?>
    
    @Query("SELECT * FROM app_limits WHERE isEnabled = 1 AND dailyLimitMillis > 0")
    fun getEnabledLimits(): Flow<List<AppLimit>>
    
    @Query("SELECT * FROM app_limits ORDER BY packageName")
    fun getAllLimits(): Flow<List<AppLimit>>
    
    @Query("DELETE FROM app_limits WHERE packageName = :packageName")
    suspend fun deleteLimit(packageName: String)
    
    // Weekly Schedules
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(schedule: WeeklySchedule)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedules(schedules: List<WeeklySchedule>)
    
    @Query("SELECT * FROM weekly_schedules WHERE packageName = :packageName AND dayOfWeek = :dayOfWeek")
    fun getSchedule(packageName: String, dayOfWeek: Int): Flow<WeeklySchedule?>
    
    @Query("SELECT * FROM weekly_schedules WHERE packageName = :packageName ORDER BY dayOfWeek")
    fun getSchedulesForApp(packageName: String): Flow<List<WeeklySchedule>>
    
    @Query("SELECT * FROM weekly_schedules ORDER BY packageName, dayOfWeek")
    fun getAllSchedules(): Flow<List<WeeklySchedule>>
    
    @Query("DELETE FROM weekly_schedules WHERE packageName = :packageName AND dayOfWeek = :dayOfWeek")
    suspend fun deleteSchedule(packageName: String, dayOfWeek: Int)
    
    @Query("DELETE FROM weekly_schedules WHERE packageName = :packageName")
    suspend fun deleteAllSchedulesForApp(packageName: String)
    
    // Usage History
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUsageHistory(history: UsageHistory)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUsageHistories(histories: List<UsageHistory>)
    
    @Query("SELECT * FROM usage_history WHERE packageName = :packageName AND date = :date")
    fun getUsageHistory(packageName: String, date: Long): Flow<UsageHistory?>

    @Query("SELECT * FROM usage_history WHERE packageName = :packageName AND date = :date LIMIT 1")
    suspend fun getUsageHistoryOnce(packageName: String, date: Long): UsageHistory?
    
    @Query("SELECT * FROM usage_history WHERE date = :date ORDER BY totalForegroundMillis DESC")
    fun getUsageHistoryForDate(date: Long): Flow<List<UsageHistory>>

    @Query("SELECT * FROM usage_history WHERE date = :date ORDER BY totalForegroundMillis DESC")
    suspend fun getUsageHistoryForDateOnce(date: Long): List<UsageHistory>
    
    @Query("SELECT * FROM usage_history WHERE packageName = :packageName AND date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    fun getUsageHistoryForApp(packageName: String, startDate: Long, endDate: Long): Flow<List<UsageHistory>>
    
    @Query("SELECT * FROM usage_history WHERE date = (SELECT MAX(date) FROM usage_history) ORDER BY totalForegroundMillis DESC")
    fun getTodayUsage(): Flow<List<UsageHistory>>
    
    @Query("SELECT * FROM usage_history WHERE date BETWEEN :weekStart AND :weekEnd ORDER BY date DESC, totalForegroundMillis DESC")
    fun getWeekUsage(weekStart: Long, weekEnd: Long): Flow<List<UsageHistory>>

    @Query("SELECT * FROM usage_history WHERE date >= :startDate ORDER BY date DESC, totalForegroundMillis DESC")
    fun getUsageSince(startDate: Long): Flow<List<UsageHistory>>
    
    @Query("SELECT * FROM usage_history WHERE date BETWEEN :monthStart AND :monthEnd ORDER BY date DESC, totalForegroundMillis DESC")
    fun getMonthUsage(monthStart: Long, monthEnd: Long): Flow<List<UsageHistory>>
    
    // Stats
    @Query("SELECT COALESCE(SUM(totalForegroundMillis), 0) FROM usage_history WHERE date = :date")
    fun getTotalScreenTimeForDate(date: Long): Flow<Long>
    
    @Query("SELECT COALESCE(SUM(totalForegroundMillis), 0) FROM usage_history WHERE date = (SELECT MAX(date) FROM usage_history)")
    fun getTotalScreenTimeToday(): Flow<Long>
    
    @Query("""
        SELECT a.packageName, a.label, a.iconHash, a.isSystemApp, a.lastUpdated,
               COALESCE(SUM(u.totalForegroundMillis), 0) as totalTime
        FROM usage_history u
        JOIN apps a ON a.packageName = u.packageName
        WHERE u.date BETWEEN :startDate AND :endDate
        GROUP BY a.packageName
        ORDER BY totalTime DESC
        LIMIT :limit
    """)
    fun getTopAppsWithTime(startDate: Long, endDate: Long, limit: Int): Flow<List<TopAppWithTime>>
    
    data class TopAppWithTime(
        val packageName: String,
        val label: String,
        val iconHash: String,
        val isSystemApp: Boolean,
        val lastUpdated: Long,
        val totalTime: Long
    )
    
    @Query("DELETE FROM usage_history WHERE date < :cutoffDate")
    suspend fun deleteOldUsageHistory(cutoffDate: Long): Int

    // Metas (goals)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(goal: Goal): Long

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun getGoalById(id: Long): Goal?

    @Query("SELECT * FROM goals ORDER BY createdAt DESC")
    fun getAllGoals(): Flow<List<Goal>>

    @Query("SELECT * FROM goals ORDER BY createdAt DESC")
    suspend fun getAllGoalsOnce(): List<Goal>

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("""
        SELECT COALESCE(SUM(totalForegroundMillis), 0) FROM usage_history
        WHERE packageName IN (:packages) AND date >= :startDate AND date <= :endDate
    """)
    suspend fun getUsageSumForPackagesOnce(packages: List<String>, startDate: Long, endDate: Long): Long

    @Query("""
        SELECT COALESCE(SUM(totalForegroundMillis), 0) FROM usage_history
        WHERE packageName IN (:packages) AND date >= :startDate AND date <= :endDate
    """)
    fun getUsageSumForPackages(packages: List<String>, startDate: Long, endDate: Long): Flow<Long>
}