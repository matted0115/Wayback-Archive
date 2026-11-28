package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.ArchiveStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ArchiveItemDao {
    @Query("SELECT * FROM archive_items ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<ArchiveItemEntity>>

    @Query("SELECT * FROM archive_items ORDER BY createdAt ASC, id ASC")
    suspend fun getAllSnapshot(): List<ArchiveItemEntity>

    @Query("SELECT * FROM archive_items WHERE status = :status ORDER BY createdAt ASC, id ASC LIMIT 1")
    suspend fun getNextByStatus(status: ArchiveStatus = ArchiveStatus.QUEUED): ArchiveItemEntity?

    @Query("SELECT COUNT(*) FROM archive_items")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM archive_items WHERE status = :status")
    suspend fun countByStatus(status: ArchiveStatus): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<ArchiveItemEntity>): List<Long>

    @Query(
        """
        UPDATE archive_items
        SET status = :status,
            jobId = :jobId,
            errorMessage = :errorMessage,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: Long,
        status: ArchiveStatus,
        jobId: String?,
        errorMessage: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE archive_items
        SET status = :status,
            snapshotUrl = :snapshotUrl,
            timestamp = :timestamp,
            errorMessage = NULL,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun markArchived(
        id: Long,
        snapshotUrl: String,
        timestamp: String,
        status: ArchiveStatus = ArchiveStatus.ARCHIVED,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE archive_items
        SET status = :status,
            errorMessage = :errorMessage,
            retryCount = retryCount + 1,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun markFailed(
        id: Long,
        errorMessage: String,
        status: ArchiveStatus = ArchiveStatus.FAILED,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE archive_items
        SET status = :queued,
            jobId = NULL,
            errorMessage = NULL,
            updatedAt = :updatedAt
        WHERE status = :failed
        """
    )
    suspend fun resetFailedToQueued(
        queued: ArchiveStatus = ArchiveStatus.QUEUED,
        failed: ArchiveStatus = ArchiveStatus.FAILED,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query(
        """
        UPDATE archive_items
        SET status = :queued,
            updatedAt = :updatedAt
        WHERE status IN (:submitting, :processing)
        """
    )
    suspend fun resetInFlightToQueued(
        queued: ArchiveStatus = ArchiveStatus.QUEUED,
        submitting: ArchiveStatus = ArchiveStatus.SUBMITTING,
        processing: ArchiveStatus = ArchiveStatus.PROCESSING,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("DELETE FROM archive_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM archive_items WHERE status = :archived")
    suspend fun deleteCompleted(archived: ArchiveStatus = ArchiveStatus.ARCHIVED): Int

    @Query("DELETE FROM archive_items")
    suspend fun clearAll()
}
