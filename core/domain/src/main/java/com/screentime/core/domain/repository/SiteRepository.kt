package com.screentime.core.domain.repository

import com.screentime.core.domain.model.BlockedSite
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.SiteSchedule
import kotlinx.coroutines.flow.Flow

interface SiteRepository {
    // Blocked Sites
    suspend fun upsertSite(site: BlockedSite)
    suspend fun deleteSite(domain: String)
    fun getSite(domain: String): Flow<BlockedSite?>
    fun getAllSites(): Flow<List<BlockedSite>>
    fun getEnabledSites(): Flow<List<BlockedSite>>
    
    // Site Schedules
    suspend fun upsertSchedule(schedule: SiteSchedule)
    suspend fun upsertSchedules(schedules: List<SiteSchedule>)
    suspend fun deleteSchedule(domain: String, dayOfWeek: Int)
    suspend fun deleteAllSchedulesForSite(domain: String)
    fun getSchedule(domain: String, dayOfWeek: Int): Flow<SiteSchedule?>
    fun getSchedulesForSite(domain: String): Flow<List<SiteSchedule>>
    fun getAllSchedules(): Flow<List<SiteSchedule>>
    fun getActiveSchedulesForDay(dayOfWeek: Int, timeMinutes: Int): Flow<List<SiteSchedule>>
    
    // Access Attempts
    suspend fun logAccessAttempt(attempt: SiteAccessAttempt)
    fun getAttemptsForSite(domain: String, startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>>
    fun getAllAttempts(startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>>
    fun getBlockedAttempts(startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>>
    fun getAttemptsCountForSite(domain: String, date: Long): Flow<Int>

    // Cleanup
    suspend fun deleteOldAttempts(cutoffDate: Long): Int
}