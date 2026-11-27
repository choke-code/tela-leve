package com.screentime.core.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "apps",
    indices = [androidx.room.Index(value = ["packageName"], unique = true)])
@Serializable
data class AppInfo(
    @PrimaryKey val packageName: String,
    val label: String,
    val iconHash: String = "",
    val isSystemApp: Boolean = false,
    val lastUpdated: Long = System.currentTimeMillis()
) {
    companion object {
        fun create(packageName: String, label: String, iconHash: String = "", isSystemApp: Boolean = false): AppInfo {
            return AppInfo(
                packageName = packageName,
                label = label,
                iconHash = iconHash,
                isSystemApp = isSystemApp,
                lastUpdated = System.currentTimeMillis()
            )
        }
    }
}