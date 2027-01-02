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
import com.screentime.core.domain.model.Goal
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
        SiteAccessAttempt::class,
        Goal::class
    ],
    version = 5,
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
        
        // v2: tabela de metas (goals). Mantem os dados existentes do usuario.
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageNames` TEXT NOT NULL,
                        `weeklyLimitMillis` INTEGER NOT NULL,
                        `durationDays` INTEGER NOT NULL,
                        `startAt` INTEGER NOT NULL,
                        `endAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `endedEarlyAt` INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        // v3: metas passam a ter limite DIARIO por app (appLimits) em vez de
        // limite semanal compartilhado. A tabela goals foi criada na v2 (sem
        // dados relevantes ainda), entao recriamos com o schema novo.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("DROP TABLE IF EXISTS `goals`")
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `appLimits` TEXT NOT NULL,
                        `durationDays` INTEGER NOT NULL,
                        `startAt` INTEGER NOT NULL,
                        `endAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `endedEarlyAt` INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        // v4: limpa linhas corrompidas de usage_history sem apagar o resto.
        // - totalForegroundMillis > 24h ou negativo veio de sessao antiga
        //   restaurada pelo monitor (ex.: launcher com 185h).
        // - lastEventTimestamp fora do proprio dia (25h de folga para DST)
        //   veio do fallback de buckets antigos sobrescrevendo dias passados.
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    DELETE FROM `usage_history`
                    WHERE `totalForegroundMillis` > 86400000
                       OR `totalForegroundMillis` < 0
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    DELETE FROM `usage_history`
                    WHERE `lastEventTimestamp` > 0
                      AND (
                          `lastEventTimestamp` < `date`
                          OR `lastEventTimestamp` >= `date` + 90000000
                      )
                    """.trimIndent()
                )
            }
        }

        // v5: metas passam a suportar areas (limite compartilhado ou cotas por
        // app dentro de uma area). Todas as colunas novas sao nullable.
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `goals` ADD COLUMN `areaId` TEXT")
                database.execSQL("ALTER TABLE `goals` ADD COLUMN `areaName` TEXT")
                database.execSQL("ALTER TABLE `goals` ADD COLUMN `mode` TEXT")
                database.execSQL("ALTER TABLE `goals` ADD COLUMN `areaLimitMillis` INTEGER")
                database.execSQL("ALTER TABLE `goals` ADD COLUMN `areaPackages` TEXT")
            }
        }
    }
}