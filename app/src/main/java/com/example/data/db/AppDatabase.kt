package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AppSettingsEntity
import com.example.data.model.BrowserEntity
import com.example.data.model.PinnedLink
import com.example.data.model.TabEntity
import com.example.data.model.TabHistoryEntity

@Database(
    entities = [
        BrowserEntity::class,
        TabEntity::class,
        TabHistoryEntity::class,
        PinnedLink::class,
        AppSettingsEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun browserDao(): BrowserDao
    abstract fun pinnedLinkDao(): PinnedLinkDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_settings ADD COLUMN privacyShieldEnabled INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE browser_sessions ADD COLUMN identitySeed INTEGER NOT NULL DEFAULT 101"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_settings ADD COLUMN autoSignupEnabled INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE browser_sessions ADD COLUMN browserAppId TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE browser_sessions ADD COLUMN phoneProfileId TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN shieldEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN autoEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN utlsEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN freeIpEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN proxyEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN proxyHasCredentials INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN proxyHost TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN proxyPort INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN proxyProtocol TEXT NOT NULL DEFAULT 'HTTP'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE browser_sessions ADD COLUMN desktopModeEnabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "blast_browser_database"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
