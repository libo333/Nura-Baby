package com.nurababy.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regression test for [AppDatabase.MIGRATION_1_2]. Runs on a device or emulator and validates
 * the migrated schema against the exported JSON in `app/schemas`.
 */
@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migrate1To2KeepsExistingRowsAndFillsNewColumns() {
        val dayNap = epochMillis(hour = 10)
        val nightStart = epochMillis(hour = 22)
        val nightEnd = epochMillis(hour = 6, dayOffset = 1)

        helper.createDatabase(TEST_DATABASE, 1).use { db ->
            db.execSQL(
                "INSERT INTO baby_profile (`id`, `name`, `birthDate`, `createdAt`, `updatedAt`) " +
                    "VALUES ('baby-1', 'Nora', '2026-01-01', 1, 1)"
            )
            db.execSQL(
                "INSERT INTO sleep_record (`id`, `babyId`, `startedAt`, `endedAt`, `source`, `createdAt`, `updatedAt`) " +
                    "VALUES ('nap', 'baby-1', $dayNap, ${dayNap + HOUR_MILLIS}, 'MANUAL', 1, 1)"
            )
            db.execSQL(
                "INSERT INTO sleep_record (`id`, `babyId`, `startedAt`, `endedAt`, `source`, `createdAt`, `updatedAt`) " +
                    "VALUES ('night', 'baby-1', $nightStart, $nightEnd, 'TIMER', 1, 1)"
            )
        }

        val db = helper.runMigrationsAndValidate(TEST_DATABASE, 2, true, AppDatabase.MIGRATION_1_2)

        db.query(
            "SELECT `type`, `isDeleted`, `syncState`, `note` FROM sleep_record WHERE `id` = 'nap'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("NAP", cursor.getString(0))
            assertEquals(0, cursor.getInt(1))
            assertEquals("PENDING", cursor.getString(2))
            assertTrue(cursor.isNull(3))
        }
        db.query("SELECT `type` FROM sleep_record WHERE `id` = 'night'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("NIGHT_SLEEP", cursor.getString(0))
        }
        db.query(
            "SELECT `ownerUid`, `sex`, `profileImageUrl`, `deletedAt` FROM baby_profile WHERE `id` = 'baby-1'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("", cursor.getString(0))
            assertEquals("UNSPECIFIED", cursor.getString(1))
            assertTrue(cursor.isNull(2))
            assertTrue(cursor.isNull(3))
        }
        db.close()
    }

    private fun epochMillis(hour: Int, dayOffset: Long = 0): Long =
        LocalDateTime.of(2026, 6, 1, hour, 0)
            .plusDays(dayOffset)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private companion object {
        const val TEST_DATABASE = "migration-test.db"
        const val HOUR_MILLIS = 60 * 60 * 1000L
    }
}
