package com.screentime.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.screentime.core.database.Converters
import com.screentime.core.database.dao.AppDao
import com.screentime.core.database.dao.SiteDao
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.BlockedSite
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.SiteSchedule
import com.screentime.core.domain.model.UsageHistory
import com.screentime.core.domain.model.WeeklySchedule

@Database(
    entities = [
        AppInfo::class,
        AppLimit::class,
        WeeklySchedule::class,
        UsageHistory::class,
        BlockedSite::class,
        SiteSchedule::class,
        SiteAccessAttempt::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun siteDao(): SiteDao
    
    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "screen_time_database"
                )
                    .addMigrations(MIGRATION_1_2) // placeholder for future
                    .fallbackToDestructiveMigration() // safe for v1
                    .build()
                INSTANCE = instance
                instance
            }
        }
        
        // Future migrations go here
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Example migration when schema changes
            }
        }
    }
}