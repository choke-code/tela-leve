package com.screentime.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.screentime.core.domain.model.BlockedSite
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.SiteSchedule
import kotlinx.coroutines.flow.Flow

@Dao
interface SiteDao {
    // Blocked Sites
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSite(site: BlockedSite)
    
    @Query("SELECT * FROM blocked_sites WHERE domain = :domain")
    fun getSite(domain: String): Flow<BlockedSite?>
    
    @Query("SELECT * FROM blocked_sites WHERE isEnabled = 1 ORDER BY domain")
    fun getEnabledSites(): Flow<List<BlockedSite>>
    
    @Query("SELECT * FROM blocked_sites ORDER BY domain")
    fun getAllSites(): Flow<List<BlockedSite>>
    
    @Query("DELETE FROM blocked_sites WHERE domain = :domain")
    suspend fun deleteSite(domain: String)
    
    // Site Schedules
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(schedule: SiteSchedule)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedules(schedules: List<SiteSchedule>)
    
    @Query("SELECT * FROM site_schedules WHERE domain = :domain AND dayOfWeek = :dayOfWeek")
    fun getSchedule(domain: String, dayOfWeek: Int): Flow<SiteSchedule?>
    
    @Query("SELECT * FROM site_schedules WHERE domain = :domain ORDER BY dayOfWeek")
    fun getSchedulesForSite(domain: String): Flow<List<SiteSchedule>>
    
    @Query("SELECT * FROM site_schedules ORDER BY domain, dayOfWeek")
    fun getAllSchedules(): Flow<List<SiteSchedule>>
    
    @Query("""
        SELECT * FROM site_schedules 
        WHERE dayOfWeek = :dayOfWeek 
        AND isBlocked = 1
        AND (
            (startTimeMinutes = 0 AND endTimeMinutes = 1439)
            OR (:timeMinutes BETWEEN startTimeMinutes AND endTimeMinutes)
        )
    """)
    fun getActiveSchedulesForDay(dayOfWeek: Int, timeMinutes: Int): Flow<List<SiteSchedule>>
    
    @Query("DELETE FROM site_schedules WHERE domain = :domain AND dayOfWeek = :dayOfWeek")
    suspend fun deleteSchedule(domain: String, dayOfWeek: Int)
    
    @Query("DELETE FROM site_schedules WHERE domain = :domain")
    suspend fun deleteAllSchedulesForSite(domain: String)
    
    // Access Attempts
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun logAccessAttempt(attempt: SiteAccessAttempt)
    
    @Query("SELECT * FROM site_access_attempts WHERE domain = :domain AND timestamp BETWEEN :startDate AND :endDate ORDER BY timestamp DESC")
    fun getAttemptsForSite(domain: String, startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>>
    
    @Query("SELECT * FROM site_access_attempts WHERE timestamp BETWEEN :startDate AND :endDate ORDER BY timestamp DESC")
    fun getAllAttempts(startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>>
    
    @Query("SELECT * FROM site_access_attempts WHERE wasBlocked = 1 AND timestamp BETWEEN :startDate AND :endDate ORDER BY timestamp DESC")
    fun getBlockedAttempts(startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>>
    
    @Query("SELECT COUNT(*) FROM site_access_attempts WHERE domain = :domain AND date(timestamp/1000, 'unixepoch') = date(:date/1000, 'unixepoch')")
    fun getAttemptsCountForSite(domain: String, date: Long): Flow<Int>
    
    @Query("DELETE FROM site_access_attempts WHERE timestamp < :cutoffDate")
    suspend fun deleteOldAttempts(cutoffDate: Long): Int
}