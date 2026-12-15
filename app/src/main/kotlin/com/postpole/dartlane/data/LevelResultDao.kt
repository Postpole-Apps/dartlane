package com.postpole.dartlane.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LevelResultDao {
    @Query("SELECT * FROM level_result ORDER BY level ASC")
    fun observeAll(): Flow<List<LevelResult>>

    @Query("SELECT * FROM level_result WHERE level = :level")
    suspend fun get(level: Int): LevelResult?

    @Upsert
    suspend fun upsert(result: LevelResult)

    @Query("SELECT MAX(level) FROM level_result")
    fun maxCleared(): Flow<Int?>

    @Query("DELETE FROM level_result")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM level_result")
    fun count(): Flow<Int>
}
