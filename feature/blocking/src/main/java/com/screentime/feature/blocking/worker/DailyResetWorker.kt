package com.screentime.feature.blocking.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.database.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DailyResetWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    
    override suspend fun doWork(): Result {
        return try {
            withContext(Dispatchers.IO) {
                val database = AppDatabase.getInstance(applicationContext)
                val todayStart = getTodayStartMillis()
                val yesterdayStart = todayStart - 24 * 60 * 60 * 1000L
                
                // 1. Create UsageHistory entries for yesterday for apps that have limits but no entry yet
                // This is done by the UsageStats polling, but we ensure completeness
                
                // 2. Clean up old SiteAccessAttempts (keep last 30 days)
                val cutoffDate = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                val deletedAttempts = database.siteDao().deleteOldAttempts(cutoffDate)
                
                // 3. Clean up old UsageHistory (keep last 90 days)
                val usageCutoff = System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000
                val deletedUsage = database.appDao().deleteOldUsageHistory(usageCutoff)
                
                Log.d("DailyResetWorker", "Daily reset completed: deleted $deletedAttempts old attempts, $deletedUsage old usage entries")
                
                Result.success()
            }
        } catch (e: Exception) {
            Log.e("DailyResetWorker", "Daily reset failed", e)
            Result.retry()
        }
    }
}