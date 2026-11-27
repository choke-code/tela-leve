package com.screentime.core.domain.model

import com.screentime.core.common.*

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "app_limits",
    foreignKeys = [
        ForeignKey(
            entity = AppInfo::class,
            parentColumns = ["packageName"],
            childColumns = ["packageName"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("packageName")])
@Serializable
data class AppLimit(
    @PrimaryKey val packageName: String,
    val dailyLimitMillis: Long = 0,      // 0 = sem limite
    val isEnabled: Boolean = true,
    val notificationEnabled: Boolean = true,
    val gracePeriodMillis: Long = Constants.DEFAULT_GRACE_PERIOD_MILLIS,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val hasLimit: Boolean
        get() = dailyLimitMillis > 0 && isEnabled
    
    val formattedLimit: String
        get() = dailyLimitMillis.formatDuration()
}