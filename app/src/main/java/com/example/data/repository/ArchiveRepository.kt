package com.example.data.repository

import com.example.data.local.ArchiveItemDao
import com.example.data.local.ArchiveItemEntity
import com.example.data.model.ArchiveStatus
import kotlinx.coroutines.flow.Flow

data class EnqueueResult(
    val addedCount: Int,
    val duplicateCount: Int
)

class ArchiveRepository(
    private val dao: ArchiveItemDao
) {
    val allItems: Flow<List<ArchiveItemEntity>> = dao.observeAll()

    suspend fun getAllSnapshot(): List<ArchiveItemEntity> = dao.getAllSnapshot()

    /**
     * Hard-saves every unique URL into Room SQLite in safe chunks so large .txt
     * imports (hundreds or thousands of URLs) persist atomically without hitting
     * SQLite bind-parameter limits.
     */
    suspend fun enqueueUrls(urls: List<String>): EnqueueResult {
        if (urls.isEmpty()) return EnqueueResult(0, 0)
        val baseTime = System.currentTimeMillis()
        var addedTotal = 0
        var offset = 0

        urls.chunked(SQLITE_CHUNK_SIZE).forEach { batch ->
            val entities = batch.mapIndexed { index, url ->
                val ts = baseTime + offset + index
                ArchiveItemEntity(
                    originalUrl = url,
                    status = ArchiveStatus.QUEUED,
                    createdAt = ts,
                    updatedAt = ts
                )
            }
            val rowIds = dao.insertAll(entities)
            addedTotal += rowIds.count { it != -1L }
            offset += batch.size
        }

        val duplicates = (urls.size - addedTotal).coerceAtLeast(0)
        return EnqueueResult(addedCount = addedTotal, duplicateCount = duplicates)
    }

    suspend fun getNextQueued(): ArchiveItemEntity? = dao.getNextByStatus(ArchiveStatus.QUEUED)

    suspend fun getQueuedBatch(limit: Int = 25): List<ArchiveItemEntity> = dao.getQueuedBatch(limit)

    suspend fun countAll(): Int = dao.countAll()

    suspend fun countByStatus(status: ArchiveStatus): Int = dao.countByStatus(status)

    suspend fun exists(id: Long): Boolean = dao.existsById(id)

    suspend fun getById(id: Long): ArchiveItemEntity? = dao.getById(id)

    suspend fun getByIds(ids: Collection<Long>): Map<Long, ArchiveItemEntity> {
        if (ids.isEmpty()) return emptyMap()
        val result = HashMap<Long, ArchiveItemEntity>(ids.size)
        ids.toList().chunked(SQLITE_CHUNK_SIZE).forEach { chunk ->
            dao.getByIds(chunk).forEach { entity -> result[entity.id] = entity }
        }
        return result
    }

    suspend fun getRetryableFailedBatch(maxRetries: Int = 1, limit: Int = 60): List<ArchiveItemEntity> =
        dao.getRetryableFailedBatch(maxRetries = maxRetries, limit = limit)

    suspend fun markSubmitting(id: Long) {
        dao.updateProgress(
            id = id,
            status = ArchiveStatus.SUBMITTING,
            jobId = null,
            errorMessage = null
        )
    }

    suspend fun markProcessing(id: Long, jobId: String) {
        dao.updateProgress(
            id = id,
            status = ArchiveStatus.PROCESSING,
            jobId = jobId,
            errorMessage = null
        )
    }

    suspend fun markResumedProcessing(id: Long, jobId: String) {
        dao.markResumedProcessing(id = id, jobId = jobId)
    }

    suspend fun saveJobIdQueued(id: Long, jobId: String) {
        dao.updateProgress(
            id = id,
            status = ArchiveStatus.QUEUED,
            jobId = jobId,
            errorMessage = null
        )
    }

    suspend fun getRecentItemsWithJobId(limit: Int = 30): List<ArchiveItemEntity> =
        dao.getRecentItemsWithJobId(limit)

    suspend fun markArchived(
        id: Long,
        snapshotUrl: String,
        timestamp: String,
        screenshotUrl: String? = null
    ) {
        dao.markArchived(
            id = id,
            snapshotUrl = snapshotUrl,
            timestamp = timestamp,
            screenshotUrl = screenshotUrl
        )
    }

    suspend fun syncCompletedServerJob(
        jobId: String,
        snapshotUrl: String,
        timestamp: String,
        screenshotUrl: String? = null
    ): Int = dao.markArchivedByJobId(
        jobId = jobId,
        snapshotUrl = snapshotUrl,
        timestamp = timestamp,
        screenshotUrl = screenshotUrl
    )

    suspend fun markFailed(id: Long, errorMessage: String) {
        dao.markFailed(
            id = id,
            errorMessage = errorMessage
        )
    }

    suspend fun preserveJobAndRequeue(id: Long) {
        dao.preserveJobAndRequeue(id)
    }

    suspend fun resetItemToQueued(id: Long) {
        dao.updateProgress(
            id = id,
            status = ArchiveStatus.QUEUED,
            jobId = null,
            errorMessage = null
        )
    }

    suspend fun resetFailedToQueued(): Int = dao.resetFailedToQueued()

    suspend fun resetInFlightToQueued(): Int = dao.resetInFlightToQueued()

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    /**
     * Deletes any subset of non-active item IDs in safe SQLite chunks without ever
     * affecting queued/recent items the user did not select.
     */
    suspend fun deleteByIds(ids: Collection<Long>): Int {
        if (ids.isEmpty()) return 0
        var deletedTotal = 0
        ids.toList().chunked(SQLITE_CHUNK_SIZE).forEach { chunk ->
            deletedTotal += dao.deleteByIdsSafe(chunk)
        }
        return deletedTotal
    }

    suspend fun deleteCompleted(): Int = dao.deleteByStatus(ArchiveStatus.ARCHIVED)

    suspend fun deleteFailed(): Int = dao.deleteByStatus(ArchiveStatus.FAILED)

    suspend fun deleteOlderFinished(cutoffEpochMs: Long): Int =
        dao.deleteOlderFinished(cutoffEpochMs = cutoffEpochMs)

    /**
     * Keeps the newest [keepLatestCount] finished (saved/failed) records intact and removes
     * all older finished entries, leaving active and queued items untouched.
     */
    suspend fun deleteOlderFinishedKeepingLatest(keepLatestCount: Int): Int {
        val finishedNewestFirst = dao.getFinishedIdsNewestFirst()
        val olderIds = finishedNewestFirst.drop(keepLatestCount.coerceAtLeast(0))
        if (olderIds.isEmpty()) return 0
        return deleteByIds(olderIds)
    }

    suspend fun deleteAllQueueItems(): Int = dao.deleteAllQueueItems()

    suspend fun clearAll() = dao.clearAll()

    companion object {
        private const val SQLITE_CHUNK_SIZE = 400
    }
}
