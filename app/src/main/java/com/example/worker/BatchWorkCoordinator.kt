package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class BatchWorkStatus(
    val isRunning: Boolean = false,
    val isEnqueued: Boolean = false,
    val phase: String = BatchArchiveWorker.PHASE_IDLE,
    val currentUrl: String = "",
    val currentIndex: Int = 0,
    val cooldownUntilMs: Long = 0L,
    val processingStartedMs: Long = 0L,
    val embedsCaptured: Int = 0,
    val statusDetail: String = "",
    val lastError: String? = null
)

class BatchWorkCoordinator(context: Context) {

    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext)

    val workStatus: Flow<BatchWorkStatus> = workManager
        .getWorkInfosForUniqueWorkFlow(BatchArchiveWorker.UNIQUE_WORK_NAME)
        .map { workInfos ->
            val info = workInfos.firstOrNull() ?: return@map BatchWorkStatus()
            val progress = info.progress
            val output = info.outputData

            when (info.state) {
                WorkInfo.State.RUNNING -> BatchWorkStatus(
                    isRunning = true,
                    isEnqueued = false,
                    phase = progress.getString(BatchArchiveWorker.KEY_PHASE)
                        ?: BatchArchiveWorker.PHASE_SUBMITTING,
                    currentUrl = progress.getString(BatchArchiveWorker.KEY_CURRENT_URL).orEmpty(),
                    currentIndex = progress.getInt(BatchArchiveWorker.KEY_CURRENT_INDEX, 0),
                    cooldownUntilMs = progress.getLong(BatchArchiveWorker.KEY_COOLDOWN_UNTIL_MS, 0L),
                    processingStartedMs = progress.getLong(BatchArchiveWorker.KEY_PROCESSING_STARTED_MS, 0L),
                    embedsCaptured = progress.getInt(BatchArchiveWorker.KEY_EMBEDS_CAPTURED, 0),
                    statusDetail = progress.getString(BatchArchiveWorker.KEY_STATUS_DETAIL).orEmpty()
                )

                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> BatchWorkStatus(
                    isRunning = false,
                    isEnqueued = true,
                    phase = BatchArchiveWorker.PHASE_SUBMITTING,
                    statusDetail = "Waiting for network…"
                )

                WorkInfo.State.FAILED -> BatchWorkStatus(
                    isRunning = false,
                    isEnqueued = false,
                    phase = BatchArchiveWorker.PHASE_IDLE,
                    lastError = output.getString(BatchArchiveWorker.KEY_ERROR_MESSAGE)
                )

                WorkInfo.State.SUCCEEDED, WorkInfo.State.CANCELLED -> BatchWorkStatus(
                    isRunning = false,
                    isEnqueued = false,
                    phase = BatchArchiveWorker.PHASE_IDLE
                )
            }
        }

    fun startOrResume() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<BatchArchiveWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        // Use KEEP so tapping Start/Retry while a worker is already running never cancels
        // an in-flight SPN2 job or spawns duplicate concurrent sessions.
        workManager.enqueueUniqueWork(
            BatchArchiveWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancel() {
        workManager.cancelUniqueWork(BatchArchiveWorker.UNIQUE_WORK_NAME)
    }
}
