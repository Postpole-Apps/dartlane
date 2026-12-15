package com.postpole.dartlane.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private fun SupportSQLiteDatabase.count(table: String): Int =
        query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }

    @Test fun v1To2_keepsEveryLevelResult_andAddsAnEmptyExpertTable() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO level_result VALUES (1, 1000, 5, 0, 0)")
            db.execSQL("INSERT INTO level_result VALUES (2, 2000, 7, 2, 1)")
            db.execSQL("INSERT INTO level_result VALUES (3, 3000, 9, 1, 0)")
        }

        helper.runMigrationsAndValidate(DB, 2, true, MIGRATION_1_2).use { db ->
            assertEquals(3, db.count("level_result"))
            assertEquals(0, db.count("expert_result"))
            db.query("SELECT level, firstClearedAt, bestTaps, bestBumps, hintsUsed FROM level_result WHERE level = 2").use {
                it.moveToFirst()
                assertEquals(listOf(2, 2000, 7, 2, 1), List(5) { i -> it.getLong(i).toInt() })
            }
            db.execSQL("INSERT INTO expert_result VALUES (1, 10, 4, 0, 0)")
            assertEquals(1, db.count("expert_result"))
        }
    }

    @Test fun v1To2_onAnEmptyDatabase_createsBothTables() {
        helper.createDatabase(DB_EMPTY, 1).close()
        helper.runMigrationsAndValidate(DB_EMPTY, 2, true, MIGRATION_1_2).use { db ->
            assertEquals(0, db.count("level_result"))
            assertEquals(0, db.count("expert_result"))
        }
    }

    private companion object {
        const val DB = "migration-test"
        const val DB_EMPTY = "migration-test-empty"
    }
}
