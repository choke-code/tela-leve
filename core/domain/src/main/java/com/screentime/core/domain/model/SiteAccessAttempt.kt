package com.screentime.core.domain.model

import com.screentime.core.common.*

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "site_access_attempts",
    indices = [Index("domain"), Index("timestamp"), Index("packageName")])
@Serializable
data class SiteAccessAttempt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val domain: String,
    val packageName: String?,       // app que tentou acessar (via UID)
    val timestamp: Long,
    val wasBlocked: Boolean
) {
    val formattedTime: String
        get() = timestamp.formatDateTime()
    
    val formattedDate: String
        get() = timestamp.formatDate()
    
    val appLabel: String
        get() = packageName ?: "Desconhecido"
}