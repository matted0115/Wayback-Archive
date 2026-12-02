package com.example.worker

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

data class BatchWorkStatus(
    val isRunning: Boolean = false,
    val isEnqueued: Boolean = false,
    val phase: String = BatchArchiveWorker.PHASE_IDLE,
    val currentUrl: String = "",
    val currentIndex: Int = 0,
    val activeJobCount: Int = 0,
    val availableSlots: Int = -1,
    val cooldownUntilMs: Long = 0L,
    val processingStartedMs: Long = 0L,
    val embedsCaptured: Int = 0,
    val urlsPerMinute: Float = 0f,
    val throughputSamples: List<Float> = emptyList(),
    val effectivePaceMs: Long = 0L,
    val engineModeId: String = "",
    val ecoModeActive: Boolean = false,
    val cdxSkippedCount: Int = 0,
    val statusDetail: String = "",
    val lastError: String? = null
)

class BatchWorkCoordinator(context: Context) {

    private val appContext: Context = context.applicationContext
    private val workManager: WorkManager = WorkManager.getInstance(appContext)

    private fun isDeviceOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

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
                    activeJobCount = progress.getInt(BatchArchiveWorker.KEY_ACTIVE_JOB_COUNT, 1),
                    availableSlots = progress.getInt(BatchArchiveWorker.KEY_AVAILABLE_SLOTS, -1),
                    cooldownUntilMs = progress.getLong(BatchArchiveWorker.KEY_COOLDOWN_UNTIL_MS, 0L),
                    processingStartedMs = progress.getLong(BatchArchiveWorker.KEY_PROCESSING_STARTED_MS, 0L),
                    embedsCaptured = progress.getInt(BatchArchiveWorker.KEY_EMBEDS_CAPTURED, 0),
                    urlsPerMinute = progress.getFloat(BatchArchiveWorker.KEY_URLS_PER_MINUTE, 0f),
                    throughputSamples = progress.getFloatArray(BatchArchiveWorker.KEY_THROUGHPUT_SAMPLES)
                        ?.toList()
                        ?: emptyList(),
                    effectivePaceMs = progress.getLong(BatchArchiveWorker.KEY_EFFECTIVE_PACE_MS, 0L),
                    engineModeId = progress.getString(BatchArchiveWorker.KEY_ENGINE_MODE).orEmpty(),
                    ecoModeActive = progress.getBoolean(BatchArchiveWorker.KEY_ECO_MODE_ACTIVE, false),
                    cdxSkippedCount = progress.getInt(BatchArchiveWorker.KEY_CDX_SKIPPED_COUNT, 0),
                    statusDetail = progress.getString(BatchArchiveWorker.KEY_STATUS_DETAIL).orEmpty()
                )

                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                    val online = isDeviceOnline()
                    BatchWorkStatus(
                        isRunning = false,
                        isEnqueued = true,
                        phase = if (online) {
                            BatchArchiveWorker.PHASE_SUBMITTING
                        } else {
                            BatchArchiveWorker.PHASE_WAITING_NETWORK
                        },
                        statusDetail = if (online) {
                            "Starting SPN2 pipeline…"
                        } else {
                            "Offline · auto-resumes when connected"
                        }
                    )
                }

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

    suspend fun isWorkActive(): Boolean {
        val current = runCatching {
            workManager.getWorkInfosForUniqueWorkFlow(BatchArchiveWorker.UNIQUE_WORK_NAME).first()
        }.getOrDefault(emptyList())
        return current.any {
            it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
        }
    }

    fun pruneFinishedWork() {
        runCatching { workManager.pruneWork() }
    }

    suspend fun startOrResumeSmart() {
        val currentInfos = runCatching {
            workManager.getWorkInfosForUniqueWorkFlow(BatchArchiveWorker.UNIQUE_WORK_NAME).first()
        }.getOrDefault(emptyList())

        val alreadyRunning = currentInfos.any { it.state == WorkInfo.State.RUNNING }
        if (alreadyRunning) return

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<BatchArchiveWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10L, TimeUnit.SECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        workManager.enqueueUniqueWork(
            BatchArchiveWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel() {
        workManager.cancelUniqueWork(BatchArchiveWorker.UNIQUE_WORK_NAME)
    }
}
