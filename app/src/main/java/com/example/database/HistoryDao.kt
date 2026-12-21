package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int = 100): Flow<List<HistoryEntity>>

    @Query(
        "SELECT * FROM history " +
            "WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' " +
            "ORDER BY visitedAt DESC LIMIT 100"
    )
    fun searchHistory(query: String): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query(
        "DELETE FROM history WHERE id NOT IN (" +
            "SELECT id FROM history ORDER BY visitedAt DESC LIMIT :maxEntries)"
    )
    suspend fun trimOldEntries(maxEntries: Int = 500)
}
