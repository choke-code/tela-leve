package com.screentime.core.domain.model

import com.screentime.core.common.*

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.Locale

@Entity(tableName = "site_schedules",
    primaryKeys = ["domain", "dayOfWeek"],
    foreignKeys = [
        ForeignKey(
            entity = BlockedSite::class,
            parentColumns = ["domain"],
            childColumns = ["domain"],
            onDelete = ForeignKey.CASCADE
        )
    ])
@Serializable
data class SiteSchedule(
    val domain: String,
    val dayOfWeek: Int,           // 1=Dom ... 7=Sáb
    val isBlocked: Boolean = true,
    val startTimeMinutes: Int = 0,      // 0..1439 (minutos desde meia-noite)
    val endTimeMinutes: Int = 1439
) {
    val isAllDay: Boolean
        get() = startTimeMinutes == 0 && endTimeMinutes == 1439
    
    val formattedTimeRange: String
        get() {
            if (isAllDay) return "Todo o dia"
            val start = minutesToTime(startTimeMinutes)
            val end = minutesToTime(endTimeMinutes)
            return "$start - $end"
        }
    
    val dayName: String
        get() = Constants.DAY_NAMES[dayOfWeek] ?: ""
    
    val dayNameShort: String
        get() = Constants.DAY_NAMES_SHORT[dayOfWeek] ?: ""
    
    private fun minutesToTime(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return String.format(Locale.getDefault(), "%02d:%02d", h, m)
    }
    
    fun isActiveAt(timeMinutes: Int): Boolean {
        if (!isBlocked) return false
        if (isAllDay) return true
        return timeMinutes >= startTimeMinutes && timeMinutes <= endTimeMinutes
    }
    
    companion object {
        fun createDefault(domain: String): List<SiteSchedule> {
            return Constants.DAYS_OF_WEEK.map { day ->
                SiteSchedule(
                    domain = domain,
                    dayOfWeek = day,
                    isBlocked = true,
                    startTimeMinutes = 0,
                    endTimeMinutes = 1439
                )
            }
        }
    }
}