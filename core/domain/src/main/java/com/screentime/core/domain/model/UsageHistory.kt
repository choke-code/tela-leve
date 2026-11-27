package com.screentime.core.domain.model

import com.screentime.core.common.*

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "usage_history",
    indices = [
        Index("packageName"),
        Index("date"),
        Index(value = ["packageName", "date"], unique = true)
    ])
@Serializable
data class UsageHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val date: Long,                         // timestamp à 00:00 local
    val totalForegroundMillis: Long = 0,
    val launchCount: Int = 0,
    val lastEventTimestamp: Long = 0,
    val synced: Boolean = false             // para sync futuro se necessário
) {
    val formattedUsage: String
        get() = totalForegroundMillis.formatDuration()
    
    val formattedDate: String
        get() = date.formatDate()
    
    companion object {
        fun createToday(packageName: String): UsageHistory {
            return UsageHistory(
                packageName = packageName,
                date = getTodayStartMillis(),
                totalForegroundMillis = 0,
                launchCount = 0,
                lastEventTimestamp = 0
            )
        }
    }
}