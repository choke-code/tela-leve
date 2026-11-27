package com.screentime.core.domain.model

import com.screentime.core.common.*

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "weekly_schedules",
    primaryKeys = ["packageName", "dayOfWeek"],
    foreignKeys = [
        ForeignKey(
            entity = AppInfo::class,
            parentColumns = ["packageName"],
            childColumns = ["packageName"],
            onDelete = ForeignKey.CASCADE
        )
    ])
@Serializable
data class WeeklySchedule(
    val packageName: String,
    val dayOfWeek: Int,           // 1=Dom ... 7=Sáb (Calendar constants)
    val limitMillis: Long = 0,    // 0 = sem limite / desativado
    val isEnabled: Boolean = true
) {
    val hasLimit: Boolean
        get() = limitMillis > 0 && isEnabled
    
    val formattedLimit: String
        get() = limitMillis.formatDuration()
    
    val dayName: String
        get() = Constants.DAY_NAMES[dayOfWeek] ?: ""
    
    val dayNameShort: String
        get() = Constants.DAY_NAMES_SHORT[dayOfWeek] ?: ""
    
    companion object {
        fun createDefault(packageName: String): List<WeeklySchedule> {
            return Constants.DAYS_OF_WEEK.map { day ->
                WeeklySchedule(
                    packageName = packageName,
                    dayOfWeek = day,
                    limitMillis = 0,
                    isEnabled = false
                )
            }
        }
    }
}