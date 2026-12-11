package com.postpole.dartlane.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [LevelResult::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun levelResultDao(): LevelResultDao
}
