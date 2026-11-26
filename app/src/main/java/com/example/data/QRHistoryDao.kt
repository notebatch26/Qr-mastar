package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QRHistoryDao {
    @Query("SELECT * FROM qr_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<QRHistory>>

    @Query("SELECT * FROM qr_history WHERE isGenerated = :isGenerated ORDER BY timestamp DESC")
    fun getHistoryByType(isGenerated: Boolean): Flow<List<QRHistory>>

    @Query("SELECT * FROM qr_history WHERE content LIKE '%' || :query || '%' OR title LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchHistory(query: String): Flow<List<QRHistory>>

    @Query("SELECT * FROM qr_history WHERE syncedToCloud = 0 ORDER BY timestamp DESC")
    suspend fun getUnsyncedHistory(): List<QRHistory>

    @Query("SELECT COUNT(*) FROM qr_history WHERE syncedToCloud = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("UPDATE qr_history SET syncedToCloud = 1, cloudId = :cloudId WHERE id = :id")
    suspend fun markSynced(id: Long, cloudId: String)

    @Query("UPDATE qr_history SET syncedToCloud = 0, cloudId = NULL WHERE cloudId = :cloudId")
    suspend fun clearCloudLink(cloudId: String)

    @Query("UPDATE qr_history SET syncedToCloud = 0, cloudId = NULL")
    suspend fun clearAllCloudLinks()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(item: QRHistory): Long

    @Query("DELETE FROM qr_history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM qr_history")
    suspend fun clearAllHistory()
}
