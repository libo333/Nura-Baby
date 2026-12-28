package com.nurababy.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [BabyEntity::class, SleepRecordEntity::class],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun babyDao(): BabyDao
    abstract fun sleepRecordDao(): SleepRecordDao

    companion object {
        /**
         * Aligns the local schema with development doc 6.1/6.2: adds the fields needed by soft
         * delete, sync and the sleep type / note. Existing rows get safe defaults; a record that
         * started between 19:00 and 06:00 local time becomes NIGHT_SLEEP, otherwise NAP.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `baby_profile` ADD COLUMN `ownerUid` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "ALTER TABLE `baby_profile` ADD COLUMN `sex` TEXT NOT NULL DEFAULT 'UNSPECIFIED'"
                )
                db.execSQL("ALTER TABLE `baby_profile` ADD COLUMN `profileImageUrl` TEXT")
                db.execSQL("ALTER TABLE `baby_profile` ADD COLUMN `deletedAt` INTEGER")

                db.execSQL("ALTER TABLE `sleep_record` ADD COLUMN `type` TEXT NOT NULL DEFAULT 'NAP'")
                db.execSQL(
                    "UPDATE `sleep_record` SET `type` = 'NIGHT_SLEEP' WHERE " +
                        "CAST(strftime('%H', `startedAt` / 1000, 'unixepoch', 'localtime') AS INTEGER) >= 19 OR " +
                        "CAST(strftime('%H', `startedAt` / 1000, 'unixepoch', 'localtime') AS INTEGER) < 6"
                )
                db.execSQL("ALTER TABLE `sleep_record` ADD COLUMN `note` TEXT")
                db.execSQL(
                    "ALTER TABLE `sleep_record` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `sleep_record` ADD COLUMN `syncState` TEXT NOT NULL DEFAULT 'PENDING'"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nura_baby.db"
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
