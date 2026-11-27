package com.screentime.core.domain.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.Locale

@Entity(tableName = "blocked_sites",
    indices = [Index(value = ["domain"], unique = true)])
@Serializable
data class BlockedSite(
    @PrimaryKey val domain: String,       // ex: "youtube.com" ou "*.youtube.com"
    val isEnabled: Boolean = true,
    val blockSubdomains: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isWildcard: Boolean
        get() = domain.startsWith("*.")
    
    val baseDomain: String
        get() = if (isWildcard) domain.substring(2) else domain
    
    fun matches(queryDomain: String): Boolean {
        if (isWildcard) {
            return queryDomain == baseDomain || queryDomain.endsWith(".$baseDomain")
        }
        return queryDomain == domain
    }
    
    companion object {
        fun normalize(domain: String): String {
            return domain.lowercase(Locale.getDefault())
                .trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .removePrefix("www.")
                .split("/")[0]
        }
    }
}