package com.bridge.scanner.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanHistoryDao {

    @Insert
    suspend fun insert(entity: ScanHistoryEntity): Long

    @Query("SELECT * FROM scan_history ORDER BY timestamp DESC")
    fun getAll(): Flow<List<ScanHistoryEntity>>

    @Query("UPDATE scan_history SET photoUploaded = 1 WHERE id = :id")
    suspend fun markPhotoUploaded(id: Long)

    @Query("UPDATE scan_history SET photoPath = :path WHERE id = :id")
    suspend fun setPhotoPath(id: Long, path: String)

    @Query("DELETE FROM scan_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE scan_history SET dataSent = 1 WHERE id = :id")
    suspend fun markDataSent(id: Long)

    @Query("SELECT * FROM scan_history WHERE dataSent = 0 OR (photoPath IS NOT NULL AND photoUploaded = 0) ORDER BY timestamp DESC")
    suspend fun getUnsynced(): List<ScanHistoryEntity>
}
