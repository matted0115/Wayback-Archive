package com.example.worker

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.WaybackBatchApplication
import com.example.data.model.ArchiveStatus
import com.example.data.network.Spn2PollResult
import com.example.data.network.Spn2SubmitResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min
import kotlin.math.pow

class BatchArchiveWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val container
        get() = (applicationContext as WaybackBatchApplication).container

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo(
            title = "Wayback Batch",
            subtitle = "Preparing SPN2 archive queue…",
            completed = 0,
            total = 0,
            indeterminate = true
        )
    }

    override suspend fun doWork(): Result {
        val repository = container.archiveRepository
        val credentialsStore = container.credentialsStore
        val settingsStore = container.settingsStore
        val apiClient = container.spn2ApiClient

        val credentials = credentialsStore.current()
        if (!credentials.isConfigured) {
            return Result.failure(
                Data.Builder()
                    .putString(KEY_ERROR_MESSAGE, "Archive.org S3 credentials are not configured.")
                    .build()
            )
        }

        // Recover any interrupted in-flight items cleanly back to QUEUED
        repository.resetInFlightToQueued()

        var processedInSession = 0
        var consecutiveRateLimits = 0

        try {
            val initialTotal = repository.countAll()
            val initialDone = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                repository.countByStatus(ArchiveStatus.FAILED)

            setForeground(
                createForegroundInfo(
                    title = "Archiving ${min(initialDone + 1, initialTotal.coerceAtLeast(1))} of $initialTotal…",
                    subtitle = "Running in background · SPN2",
                    completed = initialDone,
                    total = initialTotal,
                    indeterminate = initialTotal == 0
                )
            )

            while (!isStopped) {
                val currentSettings = settingsStore.current()
                if (currentSettings.isPaused) {
                    emitProgress(
                        phase = PHASE_PAUSED,
                        currentUrl = "",
                        currentIndex = 0,
                        completed = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                            repository.countByStatus(ArchiveStatus.FAILED),
                        total = repository.countAll(),
                        cooldownUntilMs = 0L,
                        statusDetail = "Batch paused"
                    )
                    return Result.success()
                }

                val nextItem = repository.getNextQueued() ?: break

                // Zero-drain cooldown wait: suspends cleanly with zero per-second wakeups
                if (processedInSession > 0) {
                    val cooldownTotal = currentSettings.cooldownSeconds
                    val completedNow = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                        repository.countByStatus(ArchiveStatus.FAILED)
                    val totalNow = repository.countAll()
                    val nextIndex = (completedNow + 1).coerceAtMost(totalNow.coerceAtLeast(1))

                    val finishedCooldown = suspendEfficiently(
                        seconds = cooldownTotal,
                        phase = PHASE_COOLDOWN,
                        nextUrl = nextItem.originalUrl,
                        currentIndex = nextIndex,
                        completed = completedNow,
                        total = totalNow,
                        labelPrefix = "Cooldown (${cooldownTotal}s)"
                    )
                    if (!finishedCooldown) {
                        return Result.success()
                    }
                }

                val activeSettings = settingsStore.current()
                if (isStopped || activeSettings.isPaused) {
                    return Result.success()
                }

                val totalCount = repository.countAll()
                val completedCount = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                    repository.countByStatus(ArchiveStatus.FAILED)
                val currentIndex = (completedCount + 1).coerceAtMost(totalCount.coerceAtLeast(1))

                repository.markSubmitting(nextItem.id)
                updateNotificationAndProgress(
                    title = "Archiving $currentIndex of $totalCount…",
                    subtitle = "Submitting ${shortHostPath(nextItem.originalUrl)}",
                    phase = PHASE_SUBMITTING,
                    currentUrl = nextItem.originalUrl,
                    currentIndex = currentIndex,
                    completed = completedCount,
                    total = totalCount,
                    cooldownUntilMs = 0L,
                    statusDetail = "Submitting #$currentIndex of $totalCount"
                )

                val submitResult = apiClient.submitUrl(
                    url = nextItem.originalUrl,
                    credentials = credentialsStore.current(),
                    captureOutlinks = activeSettings.captureOutlinks,
                    skipFirstArchive = activeSettings.skipFirstArchive
                )

                when (submitResult) {
                    is Spn2SubmitResult.Accepted -> {
                        consecutiveRateLimits = 0
                        processedInSession++
                        repository.markProcessing(nextItem.id, submitResult.jobId)

                        val pollOutcome = pollUntilResolved(
                            itemId = nextItem.id,
                            jobId = submitResult.jobId,
                            originalUrl = nextItem.originalUrl,
                            currentIndex = currentIndex,
                            completedCount = completedCount,
                            totalCount = totalCount
                        )
                        if (!pollOutcome) {
                            return Result.success()
                        }
                    }

                    is Spn2SubmitResult.RateLimited -> {
                        consecutiveRateLimits++
                        repository.resetItemToQueued(nextItem.id)
                        val baseDelay = maxOf(
                            submitResult.retryAfterSeconds ?: 0,
                            activeSettings.cooldownSeconds
                        )
                        val backoffSeconds = min(
                            (baseDelay * 2.0.pow((consecutiveRateLimits - 1).coerceAtMost(4))).toInt(),
                            MAX_BACKOFF_SECONDS
                        )
                        val finishedBackoff = suspendEfficiently(
                            seconds = backoffSeconds,
                            phase = PHASE_RATE_LIMITED,
                            nextUrl = nextItem.originalUrl,
                            currentIndex = currentIndex,
                            completed = completedCount,
                            total = totalCount,
                            labelPrefix = "429 Backoff (${backoffSeconds}s)"
                        )
                        if (!finishedBackoff) {
                            return Result.success()
                        }
                    }

                    is Spn2SubmitResult.AuthError -> {
                        repository.resetItemToQueued(nextItem.id)
                        settingsStore.setPaused(true)
                        return Result.failure(
                            Data.Builder()
                                .putString(KEY_ERROR_MESSAGE, submitResult.message)
                                .build()
                        )
                    }

                    is Spn2SubmitResult.Failed -> {
                        processedInSession++
                        repository.markFailed(nextItem.id, submitResult.message)
                    }
                }
            }

            val finalTotal = repository.countAll()
            val finalArchived = repository.countByStatus(ArchiveStatus.ARCHIVED)
            val finalFailed = repository.countByStatus(ArchiveStatus.FAILED)

            emitProgress(
                phase = PHASE_COMPLETED,
                currentUrl = "",
                currentIndex = finalTotal,
                completed = finalArchived + finalFailed,
                total = finalTotal,
                cooldownUntilMs = 0L,
                statusDetail = "Done · $finalArchived saved, $finalFailed failed"
            )

            postCompletionSummaryNotification(
                archived = finalArchived,
                failed = finalFailed,
                total = finalTotal
            )

            return Result.success(
                Data.Builder()
                    .putInt(KEY_COMPLETED_COUNT, finalArchived)
                    .putInt(KEY_TOTAL_COUNT, finalTotal)
                    .build()
            )
        } catch (ce: CancellationException) {
            repository.resetInFlightToQueued()
            throw ce
        } catch (e: Exception) {
            repository.resetInFlightToQueued()
            return Result.failure(
                Data.Builder()
                    .putString(KEY_ERROR_MESSAGE, e.localizedMessage ?: "Unexpected worker error")
                    .build()
            )
        }
    }

    private suspend fun pollUntilResolved(
        itemId: Long,
        jobId: String,
        originalUrl: String,
        currentIndex: Int,
        completedCount: Int,
        totalCount: Int
    ): Boolean {
        val repository = container.archiveRepository
        val settingsStore = container.settingsStore
        val credentialsStore = container.credentialsStore
        val apiClient = container.spn2ApiClient

        var pollAttempt = 0
        var pollRateLimits = 0

        // Update notification once when entering processing phase (no redundant redraw spam!)
        updateNotificationAndProgress(
            title = "Archiving $currentIndex of $totalCount…",
            subtitle = "Processing ${shortHostPath(originalUrl)}",
            phase = PHASE_PROCESSING,
            currentUrl = originalUrl,
            currentIndex = currentIndex,
            completed = completedCount,
            total = totalCount,
            cooldownUntilMs = 0L,
            statusDetail = "Processing #$currentIndex of $totalCount"
        )

        while (pollAttempt < MAX_POLL_ATTEMPTS) {
            if (isStopped || settingsStore.current().isPaused) {
                repository.resetItemToQueued(itemId)
                return false
            }

            // Battery-friendly interruptible 3s poll wait: wakes instantly if paused
            val pausedDuringWait = withTimeoutOrNull(POLL_INTERVAL_MS) {
                settingsStore.settings.first { it.isPaused }
                true
            } ?: false

            pollAttempt++

            if (pausedDuringWait || isStopped || settingsStore.current().isPaused) {
                repository.resetItemToQueued(itemId)
                return false
            }

            when (val status = apiClient.pollJobStatus(jobId, originalUrl, credentialsStore.current())) {
                Spn2PollResult.Pending -> {
                    pollRateLimits = 0
                }
                is Spn2PollResult.Success -> {
                    repository.markArchived(
                        id = itemId,
                        snapshotUrl = status.snapshotUrl,
                        timestamp = status.timestamp
                    )
                    return true
                }
                is Spn2PollResult.RateLimited -> {
                    pollRateLimits++
                    val backoff = min(
                        (status.retryAfterSeconds ?: 10) * 2.0.pow((pollRateLimits - 1).coerceAtMost(3)).toInt(),
                        90
                    )
                    val ok = suspendEfficiently(
                        seconds = backoff,
                        phase = PHASE_RATE_LIMITED,
                        nextUrl = originalUrl,
                        currentIndex = currentIndex,
                        completed = completedCount,
                        total = totalCount,
                        labelPrefix = "429 Poll Backoff (${backoff}s)"
                    )
                    if (!ok) {
                        repository.resetItemToQueued(itemId)
                        return false
                    }
                }
                is Spn2PollResult.Error -> {
                    repository.markFailed(itemId, status.message)
                    return true
                }
            }
        }

        repository.markFailed(itemId, "Timed out waiting for SPN2 snapshot status ($jobId)")
        return true
    }

    /**
     * Battery-friendly suspension: updates the Foreground Service notification ONCE with
     * the target end timestamp and sleeps in a single interruptible coroutine suspension
     * (zero per-second CPU wakeups or NotificationManager binder spam), while still waking
     * up instantaneously the moment the user taps Pause or Cancel.
     */
    private suspend fun suspendEfficiently(
        seconds: Int,
        phase: String,
        nextUrl: String,
        currentIndex: Int,
        completed: Int,
        total: Int,
        labelPrefix: String
    ): Boolean {
        val settingsStore = container.settingsStore
        if (isStopped || settingsStore.current().isPaused) return false

        val waitMs = seconds.coerceAtLeast(1) * 1_000L
        val endsAtMs = System.currentTimeMillis() + waitMs

        updateNotificationAndProgress(
            title = "Archiving $currentIndex of $total…",
            subtitle = "$labelPrefix · Next: ${shortHostPath(nextUrl)}",
            phase = phase,
            currentUrl = nextUrl,
            currentIndex = currentIndex,
            completed = completed,
            total = total,
            cooldownUntilMs = endsAtMs,
            statusDetail = "$labelPrefix · #$currentIndex of $total"
        )

        val pausedEarly = withTimeoutOrNull(waitMs) {
            settingsStore.settings.first { it.isPaused }
            true
        } ?: false

        return !pausedEarly && !isStopped && !settingsStore.current().isPaused
    }

    private suspend fun updateNotificationAndProgress(
        title: String,
        subtitle: String,
        phase: String,
        currentUrl: String,
        currentIndex: Int,
        completed: Int,
        total: Int,
        cooldownUntilMs: Long,
        statusDetail: String
    ) {
        setForeground(
            createForegroundInfo(
                title = title,
                subtitle = subtitle,
                completed = completed,
                total = total,
                indeterminate = total <= 0
            )
        )
        emitProgress(
            phase = phase,
            currentUrl = currentUrl,
            currentIndex = currentIndex,
            completed = completed,
            total = total,
            cooldownUntilMs = cooldownUntilMs,
            statusDetail = statusDetail
        )
    }

    private suspend fun emitProgress(
        phase: String,
        currentUrl: String,
        currentIndex: Int,
        completed: Int,
        total: Int,
        cooldownUntilMs: Long,
        statusDetail: String
    ) {
        setProgress(
            Data.Builder()
                .putString(KEY_PHASE, phase)
                .putString(KEY_CURRENT_URL, currentUrl)
                .putInt(KEY_CURRENT_INDEX, currentIndex)
                .putInt(KEY_COMPLETED_COUNT, completed)
                .putInt(KEY_TOTAL_COUNT, total)
                .putLong(KEY_COOLDOWN_UNTIL_MS, cooldownUntilMs)
                .putString(KEY_STATUS_DETAIL, statusDetail)
                .build()
        )
    }

    private fun createForegroundInfo(
        title: String,
        subtitle: String,
        completed: Int,
        total: Int,
        indeterminate: Boolean
    ): ForegroundInfo {
        val pendingIntent = createMainPendingIntent()

        val notification = NotificationCompat.Builder(
            applicationContext,
            WaybackBatchApplication.CHANNEL_BATCH_PROGRESS
        )
            .setSmallIcon(R.drawable.ic_stat_archive)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(total.coerceAtLeast(1), completed.coerceAtLeast(0), indeterminate)
            .setContentIntent(pendingIntent)
            .build()

        return ForegroundInfo(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun postCompletionSummaryNotification(archived: Int, failed: Int, total: Int) {
        if (total <= 0) return
        val hasPermission = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return

        val summary = if (failed > 0) {
            "$archived saved · $failed failed · Open History for details"
        } else {
            "All $archived URLs archived successfully · Open History"
        }

        val notification = NotificationCompat.Builder(
            applicationContext,
            WaybackBatchApplication.CHANNEL_BATCH_PROGRESS
        )
            .setSmallIcon(R.drawable.ic_stat_archive)
            .setContentTitle("Wayback Batch Complete")
            .setContentText(summary)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(createMainPendingIntent())
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(COMPLETION_NOTIFICATION_ID, notification)
        }
    }

    private fun createMainPendingIntent(): PendingIntent {
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            applicationContext,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun shortHostPath(url: String): String {
        val clean = url.removePrefix("https://").removePrefix("http://")
        return if (clean.length > 44) "${clean.take(41)}…" else clean
    }

    companion object {
        const val UNIQUE_WORK_NAME = "wayback_spn2_batch_worker"
        const val NOTIFICATION_ID = 4107
        const val COMPLETION_NOTIFICATION_ID = 4108

        const val KEY_PHASE = "phase"
        const val KEY_CURRENT_URL = "current_url"
        const val KEY_CURRENT_INDEX = "current_index"
        const val KEY_COMPLETED_COUNT = "completed_count"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_COOLDOWN_UNTIL_MS = "cooldown_until_ms"
        const val KEY_STATUS_DETAIL = "status_detail"
        const val KEY_ERROR_MESSAGE = "error_message"

        const val PHASE_IDLE = "IDLE"
        const val PHASE_SUBMITTING = "SUBMITTING"
        const val PHASE_PROCESSING = "PROCESSING"
        const val PHASE_COOLDOWN = "COOLDOWN"
        const val PHASE_RATE_LIMITED = "RATE_LIMITED"
        const val PHASE_PAUSED = "PAUSED"
        const val PHASE_COMPLETED = "COMPLETED"

        private const val POLL_INTERVAL_MS = 3_000L
        private const val MAX_POLL_ATTEMPTS = 60
        private const val MAX_BACKOFF_SECONDS = 180
    }
}
