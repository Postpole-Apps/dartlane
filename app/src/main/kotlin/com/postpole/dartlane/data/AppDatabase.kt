package com.postpole.dartlane.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [LevelResult::class, ExpertResult::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun levelResultDao(): LevelResultDao

    abstract fun expertResultDao(): ExpertResultDao
}

/** v1 -> v2: adds the Expert track's results table. Existing `level_result` rows are untouched. */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `expert_result` (`level` INTEGER NOT NULL, " +
                "`firstClearedAt` INTEGER NOT NULL, `bestTaps` INTEGER NOT NULL, " +
                "`bestBumps` INTEGER NOT NULL, `hintsUsed` INTEGER NOT NULL, PRIMARY KEY(`level`))",
        )
    }
}
