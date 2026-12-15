package com.postpole.dartlane.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpertResultDao {
    @Query("SELECT * FROM expert_result ORDER BY level ASC")
    fun observeAll(): Flow<List<ExpertResult>>

    @Query("SELECT * FROM expert_result WHERE level = :level")
    suspend fun get(level: Int): ExpertResult?

    @Upsert
    suspend fun upsert(result: ExpertResult)

    @Query("SELECT MAX(level) FROM expert_result")
    fun maxCleared(): Flow<Int?>

    @Query("DELETE FROM expert_result")
    suspend fun deleteAll()
}
