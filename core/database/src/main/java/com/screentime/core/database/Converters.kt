package com.screentime.core.database

import androidx.room.TypeConverter
import com.screentime.core.common.Constants
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter
    fun fromThemeMode(value: Int): Constants.ThemeMode {
        return Constants.ThemeMode.entries.firstOrNull { it.value == value } ?: Constants.ThemeMode.SYSTEM
    }
    
    @TypeConverter
    fun toThemeMode(mode: Constants.ThemeMode): Int {
        return mode.value
    }
    
    // Para listas serializadas se necessário
    @TypeConverter
    fun fromStringList(value: String?): List<String> {
        return value?.let { Json.decodeFromString<List<String>>(it) } ?: emptyList()
    }
    
    @TypeConverter
    fun toStringList(list: List<String>): String {
        return Json.encodeToString(list)
    }
}