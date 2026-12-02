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

    @Query("SELECT * FROM archive_items WHERE status = :status ORDER BY createdAt ASC, id ASC LIMIT :limit")
    suspend fun getQueuedBatch(
        limit: Int = 25,
        status: ArchiveStatus = ArchiveStatus.QUEUED
    ): List<ArchiveItemEntity>

    @Query(
        """
        SELECT id FROM archive_items
        WHERE status IN (:archived, :failed)
        ORDER BY updatedAt DESC, id DESC
        """
    )
    suspend fun getFinishedIdsNewestFirst(
        archived: ArchiveStatus = ArchiveStatus.ARCHIVED,
        failed: ArchiveStatus = ArchiveStatus.FAILED
    ): List<Long>

    @Query("SELECT COUNT(*) FROM archive_items")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM archive_items WHERE status = :status")
    suspend fun countByStatus(status: ArchiveStatus): Int

    @Query("SELECT EXISTS(SELECT 1 FROM archive_items WHERE id = :id)")
    suspend fun existsById(id: Long): Boolean

    @Query("SELECT * FROM archive_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ArchiveItemEntity?

    @Query("SELECT * FROM archive_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<ArchiveItemEntity>

    @Query("SELECT * FROM archive_items WHERE status = :failed AND retryCount <= :maxRetries ORDER BY updatedAt ASC LIMIT :limit")
    suspend fun getRetryableFailedBatch(
        maxRetries: Int = 1,
        limit: Int = 60,
        failed: ArchiveStatus = ArchiveStatus.FAILED
    ): List<ArchiveItemEntity>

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

    /**
     * Restores an interrupted item back to PROCESSING without overwriting its original
     * updatedAt timestamp so job timeout and age calculations stay exact.
     */
    @Query(
        """
        UPDATE archive_items
        SET status = :processing,
            jobId = :jobId,
            errorMessage = NULL
        WHERE id = :id
        """
    )
    suspend fun markResumedProcessing(
        id: Long,
        jobId: String,
        processing: ArchiveStatus = ArchiveStatus.PROCESSING
    )

    /**
     * Re-queues an interrupted item WITHOUT erasing its active SPN2 jobId so the worker
     * resumes polling the existing job instead of submitting a duplicate capture request.
     */
    @Query(
        """
        UPDATE archive_items
        SET status = :queued,
            errorMessage = NULL
        WHERE id = :id
        """
    )
    suspend fun preserveJobAndRequeue(
        id: Long,
        queued: ArchiveStatus = ArchiveStatus.QUEUED
    )

    @Query(
        """
        SELECT * FROM archive_items
        WHERE jobId IS NOT NULL AND jobId != ''
        ORDER BY updatedAt DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentItemsWithJobId(limit: Int = 30): List<ArchiveItemEntity>

    @Query(
        """
        UPDATE archive_items
        SET status = :status,
            snapshotUrl = :snapshotUrl,
            screenshotUrl = COALESCE(:screenshotUrl, screenshotUrl),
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
        screenshotUrl: String? = null,
        status: ArchiveStatus = ArchiveStatus.ARCHIVED,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE archive_items
        SET status = :archived,
            snapshotUrl = :snapshotUrl,
            screenshotUrl = COALESCE(:screenshotUrl, screenshotUrl),
            timestamp = :timestamp,
            errorMessage = NULL,
            updatedAt = :updatedAt
        WHERE jobId = :jobId
          AND status != :archived
        """
    )
    suspend fun markArchivedByJobId(
        jobId: String,
        snapshotUrl: String,
        timestamp: String,
        screenshotUrl: String? = null,
        archived: ArchiveStatus = ArchiveStatus.ARCHIVED,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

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

    /**
     * Preserves jobId and updatedAt when recovering interrupted in-flight items so
     * fresh SPN2 jobs can resume polling rather than creating duplicate sessions.
     */
    @Query(
        """
        UPDATE archive_items
        SET status = :queued
        WHERE status IN (:submitting, :processing)
        """
    )
    suspend fun resetInFlightToQueued(
        queued: ArchiveStatus = ArchiveStatus.QUEUED,
        submitting: ArchiveStatus = ArchiveStatus.SUBMITTING,
        processing: ArchiveStatus = ArchiveStatus.PROCESSING
    ): Int

    @Query("DELETE FROM archive_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM archive_items WHERE id IN (:ids)")
    suspend fun deleteByIdsSafe(ids: List<Long>): Int

    @Query("DELETE FROM archive_items WHERE status = :status")
    suspend fun deleteByStatus(status: ArchiveStatus): Int

    @Query(
        """
        DELETE FROM archive_items
        WHERE status IN (:archived, :failed)
          AND updatedAt < :cutoffEpochMs
        """
    )
    suspend fun deleteOlderFinished(
        cutoffEpochMs: Long,
        archived: ArchiveStatus = ArchiveStatus.ARCHIVED,
        failed: ArchiveStatus = ArchiveStatus.FAILED
    ): Int

    @Query(
        """
        DELETE FROM archive_items
        WHERE status IN (:queued, :submitting, :processing)
        """
    )
    suspend fun deleteAllQueueItems(
        queued: ArchiveStatus = ArchiveStatus.QUEUED,
        submitting: ArchiveStatus = ArchiveStatus.SUBMITTING,
        processing: ArchiveStatus = ArchiveStatus.PROCESSING
    ): Int

    @Query("DELETE FROM archive_items")
    suspend fun clearAll()
}
