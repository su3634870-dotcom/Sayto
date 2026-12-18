package com.sayto.gtastudio.data.history

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RecentActivityEntity::class,
        RecentProjectEntity::class,
        ModLibraryEntity::class,
        ModInstallHistoryEntity::class,
        SavedWorldLocationEntity::class,
        ModProfileProjectEntity::class,
        OperationHistoryEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SaytoDatabase : RoomDatabase() {
    abstract fun activityDao(): ActivityDao
    abstract fun modLibraryDao(): ModLibraryDao
    abstract fun ultimateStudioDao(): UltimateStudioDao

    companion object {
        @Volatile
        private var INSTANCE: SaytoDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mod_library` (
                        `id` TEXT NOT NULL,
                        `modName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `sourceKind` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `method` TEXT NOT NULL,
                        `destinationSummary` TEXT NOT NULL,
                        `fileCount` INTEGER NOT NULL,
                        `totalSizeBytes` INTEGER NOT NULL,
                        `latestStatus` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `latestHistoryId` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mod_install_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `modId` TEXT NOT NULL,
                        `modName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `method` TEXT NOT NULL,
                        `destinationSummary` TEXT NOT NULL,
                        `overallStatus` TEXT NOT NULL,
                        `installedCount` INTEGER NOT NULL,
                        `skippedCount` INTEGER NOT NULL,
                        `failedCount` INTEGER NOT NULL,
                        `fileManifestSummary` TEXT NOT NULL,
                        `failureDetails` TEXT,
                        `timestampMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_world_locations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `regionName` TEXT NOT NULL,
                        `posX` REAL NOT NULL,
                        `posY` REAL NOT NULL,
                        `posZ` REAL NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mod_profile_projects` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `targetPackageId` TEXT NOT NULL,
                        `workspaceTreeUri` TEXT,
                        `manifestJson` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `operation_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `moduleName` TEXT NOT NULL,
                        `actionLabel` TEXT NOT NULL,
                        `targetName` TEXT NOT NULL,
                        `beforeSnapshotSummary` TEXT NOT NULL,
                        `afterSnapshotSummary` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): SaytoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SaytoDatabase::class.java,
                    "sayto_gta_studio.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
