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

        urls.chunked(SQLITE_INSERT_CHUNK_SIZE).forEach { batch ->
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

    suspend fun countAll(): Int = dao.countAll()

    suspend fun countByStatus(status: ArchiveStatus): Int = dao.countByStatus(status)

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

    suspend fun markArchived(id: Long, snapshotUrl: String, timestamp: String) {
        dao.markArchived(
            id = id,
            snapshotUrl = snapshotUrl,
            timestamp = timestamp
        )
    }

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

    suspend fun deleteCompleted(): Int = dao.deleteCompleted()

    suspend fun clearAll() = dao.clearAll()

    companion object {
        private const val SQLITE_INSERT_CHUNK_SIZE = 400
    }
}
