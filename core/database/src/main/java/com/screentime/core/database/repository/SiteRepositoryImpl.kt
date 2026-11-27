package com.screentime.core.database.repository

import com.screentime.core.database.AppDatabase
import com.screentime.core.database.dao.SiteDao
import com.screentime.core.domain.model.BlockedSite
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.SiteSchedule
import com.screentime.core.domain.repository.SiteRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SiteRepositoryImpl @Inject constructor(
    private val database: AppDatabase
) : SiteRepository {
    private val siteDao: SiteDao = database.siteDao()
    
    // Blocked Sites
    override suspend fun upsertSite(site: BlockedSite) = siteDao.upsertSite(site)
    
    override suspend fun deleteSite(domain: String) = siteDao.deleteSite(domain)
    
    override fun getSite(domain: String): Flow<BlockedSite?> = siteDao.getSite(domain)
    
    override fun getAllSites(): Flow<List<BlockedSite>> = siteDao.getAllSites()
    
    override fun getEnabledSites(): Flow<List<BlockedSite>> = siteDao.getEnabledSites()
    
    // Site Schedules
    override suspend fun upsertSchedule(schedule: SiteSchedule) = siteDao.upsertSchedule(schedule)
    
    override suspend fun upsertSchedules(schedules: List<SiteSchedule>) = siteDao.upsertSchedules(schedules)
    
    override suspend fun deleteSchedule(domain: String, dayOfWeek: Int) = siteDao.deleteSchedule(domain, dayOfWeek)
    
    override suspend fun deleteAllSchedulesForSite(domain: String) = siteDao.deleteAllSchedulesForSite(domain)
    
    override fun getSchedule(domain: String, dayOfWeek: Int): Flow<SiteSchedule?> = siteDao.getSchedule(domain, dayOfWeek)
    
    override fun getSchedulesForSite(domain: String): Flow<List<SiteSchedule>> = siteDao.getSchedulesForSite(domain)
    
    override fun getAllSchedules(): Flow<List<SiteSchedule>> = siteDao.getAllSchedules()
    
    override fun getActiveSchedulesForDay(dayOfWeek: Int, timeMinutes: Int): Flow<List<SiteSchedule>> =
        siteDao.getActiveSchedulesForDay(dayOfWeek, timeMinutes)
    
    // Access Attempts
    override suspend fun logAccessAttempt(attempt: SiteAccessAttempt) = siteDao.logAccessAttempt(attempt)
    
    override fun getAttemptsForSite(domain: String, startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>> =
        siteDao.getAttemptsForSite(domain, startDate, endDate)
    
    override fun getAllAttempts(startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>> =
        siteDao.getAllAttempts(startDate, endDate)
    
    override fun getBlockedAttempts(startDate: Long, endDate: Long): Flow<List<SiteAccessAttempt>> =
        siteDao.getBlockedAttempts(startDate, endDate)
    
    override fun getAttemptsCountForSite(domain: String, date: Long): Flow<Int> =
        siteDao.getAttemptsCountForSite(domain, date)

    // Cleanup
    override suspend fun deleteOldAttempts(cutoffDate: Long): Int = siteDao.deleteOldAttempts(cutoffDate)
}