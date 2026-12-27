package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HomeEntity::class,
        RoomEntity::class,
        DeviceProfileEntity::class,
        DeviceEntity::class,
        TrustedSessionEntity::class,
        DeviceGroupEntity::class,
        CustomRemoteLayoutEntity::class,
        CommandHistoryEntity::class,
        AutomationEntity::class,
        AutomationRunEntity::class,
        AppNotificationEntity::class,
        SecurityLogEntity::class,
        PluginEntity::class,
        PendingSyncOpEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun homeDao(): HomeDao
    abstract fun deviceProfileDao(): DeviceProfileDao
    abstract fun deviceDao(): DeviceDao
    abstract fun sessionDao(): SessionDao
    abstract fun groupDao(): GroupDao
    abstract fun customLayoutDao(): CustomLayoutDao
    abstract fun commandHistoryDao(): CommandHistoryDao
    abstract fun automationDao(): AutomationDao
    abstract fun notificationDao(): NotificationDao
    abstract fun securityLogDao(): SecurityLogDao
    abstract fun pluginDao(): PluginDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE trusted_sessions ADD COLUMN hmacSecretBase64 TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_sync_ops (
                        opId TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        entityType TEXT NOT NULL,
                        entityId TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        localRevision INTEGER NOT NULL DEFAULT 1,
                        retryCount INTEGER NOT NULL DEFAULT 0,
                        lastError TEXT,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "all_in_one_remote.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
