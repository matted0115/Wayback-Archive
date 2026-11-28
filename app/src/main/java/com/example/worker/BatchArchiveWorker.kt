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

    private sealed interface PollOutcome {
        data object Completed : PollOutcome
        data object StoppedOrPaused : PollOutcome
        data class RetryRequested(val reason: String) : PollOutcome
    }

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

        // Recover any interrupted in-flight items cleanly back to QUEUED (preserving fresh jobIds!)
        repository.resetInFlightToQueued()

        var processedInSession = 0
        var consecutiveRateLimits = 0
        var consecutiveSessionLimits = 0
        val retryAttemptsByItem = mutableMapOf<Long, Int>()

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
                        processingStartedMs = 0L,
                        embedsCaptured = 0,
                        statusDetail = "Batch paused"
                    )
                    return Result.success()
                }

                val nextItem = repository.getNextQueued() ?: break

                val totalCount = repository.countAll()
                val completedCount = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                    repository.countByStatus(ArchiveStatus.FAILED)
                val currentIndex = (completedCount + 1).coerceAtMost(totalCount.coerceAtLeast(1))

                // If this item already has a recent SPN2 jobId (from a pause/resume or worker restart),
                // resume polling that exact job instead of submitting a duplicate session!
                val existingJobId = nextItem.jobId?.takeIf { it.isNotBlank() }
                val jobAgeMs = System.currentTimeMillis() - nextItem.updatedAt
                if (existingJobId != null && jobAgeMs in 0L..RESUMABLE_JOB_MAX_AGE_MS) {
                    repository.markProcessing(nextItem.id, existingJobId)
                    val outcome = pollUntilResolved(
                        itemId = nextItem.id,
                        jobId = existingJobId,
                        originalUrl = nextItem.originalUrl,
                        currentIndex = currentIndex,
                        completedCount = completedCount,
                        totalCount = totalCount,
                        attemptNumber = (retryAttemptsByItem[nextItem.id] ?: 0) + 1
                    )
                    when (outcome) {
                        PollOutcome.Completed -> {
                            processedInSession++
                            retryAttemptsByItem.remove(nextItem.id)
                            continue
                        }
                        PollOutcome.StoppedOrPaused -> return Result.success()
                        is PollOutcome.RetryRequested -> {
                            val handled = handleRetryableFailure(
                                itemId = nextItem.id,
                                url = nextItem.originalUrl,
                                reason = outcome.reason,
                                currentIndex = currentIndex,
                                completedCount = completedCount,
                                totalCount = totalCount,
                                retryAttemptsByItem = retryAttemptsByItem
                            )
                            if (!handled) return Result.success()
                            continue
                        }
                    }
                }

                // Zero-drain cooldown between URL submissions
                if (processedInSession > 0) {
                    val cooldownTotal = currentSettings.cooldownSeconds
                    val finishedCooldown = suspendEfficiently(
                        seconds = cooldownTotal,
                        phase = PHASE_COOLDOWN,
                        nextUrl = nextItem.originalUrl,
                        currentIndex = currentIndex,
                        completed = completedCount,
                        total = totalCount,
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

                // Pre-flight check for available SPN2 concurrent slots so we don't slam into user-session-limit
                val slotCheckOk = waitForAvailableSpn2Slot(
                    nextUrl = nextItem.originalUrl,
                    currentIndex = currentIndex,
                    completedCount = completedCount,
                    totalCount = totalCount
                )
                if (slotCheckOk == SlotWaitResult.STOPPED_OR_PAUSED) {
                    return Result.success()
                }
                if (slotCheckOk == SlotWaitResult.DAILY_LIMIT_REACHED) {
                    settingsStore.setPaused(true)
                    return Result.failure(
                        Data.Builder()
                            .putString(
                                KEY_ERROR_MESSAGE,
                                "Archive.org daily capture limit reached. Try again after the daily quota resets."
                            )
                            .build()
                    )
                }

                val attemptNumber = (retryAttemptsByItem[nextItem.id] ?: 0) + 1
                val attemptSuffix = if (attemptNumber > 1) " · Retry $attemptNumber/$MAX_ITEM_ATTEMPTS" else ""

                repository.markSubmitting(nextItem.id)
                updateNotificationAndProgress(
                    title = "Archiving $currentIndex of $totalCount…",
                    subtitle = "Submitting ${shortHostPath(nextItem.originalUrl)}$attemptSuffix",
                    phase = PHASE_SUBMITTING,
                    currentUrl = nextItem.originalUrl,
                    currentIndex = currentIndex,
                    completed = completedCount,
                    total = totalCount,
                    cooldownUntilMs = 0L,
                    processingStartedMs = 0L,
                    embedsCaptured = 0,
                    statusDetail = "Submitting #$currentIndex of $totalCount$attemptSuffix"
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
                        consecutiveSessionLimits = 0
                        repository.markProcessing(nextItem.id, submitResult.jobId)

                        val pollOutcome = pollUntilResolved(
                            itemId = nextItem.id,
                            jobId = submitResult.jobId,
                            originalUrl = nextItem.originalUrl,
                            currentIndex = currentIndex,
                            completedCount = completedCount,
                            totalCount = totalCount,
                            attemptNumber = attemptNumber
                        )
                        when (pollOutcome) {
                            PollOutcome.Completed -> {
                                processedInSession++
                                retryAttemptsByItem.remove(nextItem.id)
                            }
                            PollOutcome.StoppedOrPaused -> return Result.success()
                            is PollOutcome.RetryRequested -> {
                                val continued = handleRetryableFailure(
                                    itemId = nextItem.id,
                                    url = nextItem.originalUrl,
                                    reason = pollOutcome.reason,
                                    currentIndex = currentIndex,
                                    completedCount = completedCount,
                                    totalCount = totalCount,
                                    retryAttemptsByItem = retryAttemptsByItem
                                )
                                if (!continued) return Result.success()
                            }
                        }
                    }

                    is Spn2SubmitResult.AlreadyCapturedRecently -> {
                        consecutiveRateLimits = 0
                        consecutiveSessionLimits = 0
                        processedInSession++
                        retryAttemptsByItem.remove(nextItem.id)
                        val minMs = System.currentTimeMillis() - RECENT_SNAPSHOT_WINDOW_MS
                        val existing = apiClient.checkRecentWaybackSnapshot(nextItem.originalUrl, minMs)
                        if (existing != null) {
                            repository.markArchived(
                                id = nextItem.id,
                                snapshotUrl = existing.snapshotUrl,
                                timestamp = existing.timestamp
                            )
                        } else {
                            repository.markArchived(
                                id = nextItem.id,
                                snapshotUrl = "https://web.archive.org/web/${nextItem.originalUrl}",
                                timestamp = ""
                            )
                        }
                    }

                    is Spn2SubmitResult.SessionLimitReached -> {
                        consecutiveSessionLimits++
                        repository.resetItemToQueued(nextItem.id)
                        val waitSeconds = min(
                            20 + (consecutiveSessionLimits - 1) * 15,
                            MAX_SESSION_WAIT_SECONDS
                        )
                        val ok = suspendEfficiently(
                            seconds = waitSeconds,
                            phase = PHASE_WAITING_SLOT,
                            nextUrl = nextItem.originalUrl,
                            currentIndex = currentIndex,
                            completed = completedCount,
                            total = totalCount,
                            labelPrefix = "SPN2 slots busy · waiting ${waitSeconds}s"
                        )
                        if (!ok) return Result.success()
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
                            labelPrefix = "Rate limit backoff (${backoffSeconds}s)"
                        )
                        if (!finishedBackoff) return Result.success()
                    }

                    is Spn2SubmitResult.DailyLimitReached -> {
                        repository.resetItemToQueued(nextItem.id)
                        settingsStore.setPaused(true)
                        return Result.failure(
                            Data.Builder()
                                .putString(KEY_ERROR_MESSAGE, submitResult.message)
                                .build()
                        )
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

                    is Spn2SubmitResult.TransientFailure -> {
                        val continued = handleRetryableFailure(
                            itemId = nextItem.id,
                            url = nextItem.originalUrl,
                            reason = submitResult.message,
                            currentIndex = currentIndex,
                            completedCount = completedCount,
                            totalCount = totalCount,
                            retryAttemptsByItem = retryAttemptsByItem
                        )
                        if (!continued) return Result.success()
                    }

                    is Spn2SubmitResult.PermanentFailure -> {
                        processedInSession++
                        retryAttemptsByItem.remove(nextItem.id)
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
                processingStartedMs = 0L,
                embedsCaptured = 0,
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

    private enum class SlotWaitResult {
        READY,
        STOPPED_OR_PAUSED,
        DAILY_LIMIT_REACHED
    }

    private suspend fun waitForAvailableSpn2Slot(
        nextUrl: String,
        currentIndex: Int,
        completedCount: Int,
        totalCount: Int
    ): SlotWaitResult {
        val apiClient = container.spn2ApiClient
        val credentialsStore = container.credentialsStore

        repeat(MAX_SLOT_WAIT_CHECKS) { attempt ->
            val status = apiClient.getUserSlotStatus(credentialsStore.current())
                ?: return SlotWaitResult.READY

            if (status.dailyCaptures != null &&
                status.dailyCapturesLimit != null &&
                status.dailyCapturesLimit > 0 &&
                status.dailyCaptures >= status.dailyCapturesLimit
            ) {
                return SlotWaitResult.DAILY_LIMIT_REACHED
            }

            val available = status.available
            if (available == null || available > 0) {
                return SlotWaitResult.READY
            }

            val waitSec = min(15 + attempt * 5, 45)
            val ok = suspendEfficiently(
                seconds = waitSec,
                phase = PHASE_WAITING_SLOT,
                nextUrl = nextUrl,
                currentIndex = currentIndex,
                completed = completedCount,
                total = totalCount,
                labelPrefix = "Waiting for SPN2 slot (${status.processing ?: 0} active)"
            )
            if (!ok) return SlotWaitResult.STOPPED_OR_PAUSED
        }

        return SlotWaitResult.READY
    }

    private suspend fun handleRetryableFailure(
        itemId: Long,
        url: String,
        reason: String,
        currentIndex: Int,
        completedCount: Int,
        totalCount: Int,
        retryAttemptsByItem: MutableMap<Long, Int>
    ): Boolean {
        val repository = container.archiveRepository
        val attemptsUsed = (retryAttemptsByItem[itemId] ?: 0) + 1
        retryAttemptsByItem[itemId] = attemptsUsed

        if (attemptsUsed < MAX_ITEM_ATTEMPTS) {
            repository.resetItemToQueued(itemId)
            val backoffSeconds = min(15 * attemptsUsed, 45)
            return suspendEfficiently(
                seconds = backoffSeconds,
                phase = PHASE_RETRYING,
                nextUrl = url,
                currentIndex = currentIndex,
                completed = completedCount,
                total = totalCount,
                labelPrefix = "Retry ${attemptsUsed + 1}/$MAX_ITEM_ATTEMPTS in ${backoffSeconds}s"
            )
        } else {
            retryAttemptsByItem.remove(itemId)
            repository.markFailed(itemId, reason)
            return true
        }
    }

    private suspend fun pollUntilResolved(
        itemId: Long,
        jobId: String,
        originalUrl: String,
        currentIndex: Int,
        completedCount: Int,
        totalCount: Int,
        attemptNumber: Int
    ): PollOutcome {
        val repository = container.archiveRepository
        val settingsStore = container.settingsStore
        val credentialsStore = container.credentialsStore
        val apiClient = container.spn2ApiClient

        val startedAtMs = System.currentTimeMillis()
        var pollRateLimits = 0
        var consecutiveTransientPollErrors = 0
        var lastReportedEmbeds = -1

        val attemptTag = if (attemptNumber > 1) " · Retry $attemptNumber/$MAX_ITEM_ATTEMPTS" else ""

        // Update Foreground notification once when entering processing phase
        updateNotificationAndProgress(
            title = "Archiving $currentIndex of $totalCount…",
            subtitle = "Capturing ${shortHostPath(originalUrl)}$attemptTag",
            phase = PHASE_PROCESSING,
            currentUrl = originalUrl,
            currentIndex = currentIndex,
            completed = completedCount,
            total = totalCount,
            cooldownUntilMs = 0L,
            processingStartedMs = startedAtMs,
            embedsCaptured = 0,
            statusDetail = "Capturing #$currentIndex of $totalCount$attemptTag"
        )

        while (System.currentTimeMillis() - startedAtMs < MAX_POLL_DURATION_MS) {
            if (isStopped || settingsStore.current().isPaused) {
                repository.preserveJobAndRequeue(itemId)
                return PollOutcome.StoppedOrPaused
            }

            val elapsedMs = System.currentTimeMillis() - startedAtMs
            val pollWaitMs = if (elapsedMs < FAST_POLL_WINDOW_MS) {
                FAST_POLL_INTERVAL_MS
            } else {
                STEADY_POLL_INTERVAL_MS
            }

            // Battery-friendly interruptible wait: wakes instantly if paused
            val pausedDuringWait = withTimeoutOrNull(pollWaitMs) {
                settingsStore.settings.first { it.isPaused }
                true
            } ?: false

            if (pausedDuringWait || isStopped || settingsStore.current().isPaused) {
                repository.preserveJobAndRequeue(itemId)
                return PollOutcome.StoppedOrPaused
            }

            when (val status = apiClient.pollJobStatus(jobId, originalUrl, credentialsStore.current())) {
                is Spn2PollResult.Pending -> {
                    pollRateLimits = 0
                    consecutiveTransientPollErrors = 0
                    val totalResources = status.embedsCount + status.outlinksCount
                    if (totalResources != lastReportedEmbeds && (totalResources > 0 || lastReportedEmbeds == -1)) {
                        lastReportedEmbeds = totalResources
                        val detail = if (totalResources > 0) {
                            "Capturing #$currentIndex of $totalCount · $totalResources resources"
                        } else {
                            "Capturing #$currentIndex of $totalCount$attemptTag"
                        }
                        emitProgress(
                            phase = PHASE_PROCESSING,
                            currentUrl = originalUrl,
                            currentIndex = currentIndex,
                            completed = completedCount,
                            total = totalCount,
                            cooldownUntilMs = 0L,
                            processingStartedMs = startedAtMs,
                            embedsCaptured = totalResources,
                            statusDetail = detail
                        )
                    }
                }

                is Spn2PollResult.Success -> {
                    repository.markArchived(
                        id = itemId,
                        snapshotUrl = status.snapshotUrl,
                        timestamp = status.timestamp
                    )
                    return PollOutcome.Completed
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
                        labelPrefix = "Poll rate limit (${backoff}s)"
                    )
                    if (!ok) {
                        repository.preserveJobAndRequeue(itemId)
                        return PollOutcome.StoppedOrPaused
                    }
                }

                is Spn2PollResult.TransientFailure -> {
                    consecutiveTransientPollErrors++
                    if (consecutiveTransientPollErrors >= MAX_CONSECUTIVE_POLL_TRANSIENT) {
                        val recovered = apiClient.checkRecentWaybackSnapshot(
                            url = originalUrl,
                            minTimestampUtcMs = startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
                        )
                        if (recovered != null) {
                            repository.markArchived(
                                id = itemId,
                                snapshotUrl = recovered.snapshotUrl,
                                timestamp = recovered.timestamp
                            )
                            return PollOutcome.Completed
                        }
                        return PollOutcome.RetryRequested(status.message)
                    }
                    // Brief pause before next status poll without aborting the live job
                    val pausedWait = withTimeoutOrNull(TRANSIENT_POLL_RETRY_DELAY_MS) {
                        settingsStore.settings.first { it.isPaused }
                        true
                    } ?: false
                    if (pausedWait || isStopped || settingsStore.current().isPaused) {
                        repository.preserveJobAndRequeue(itemId)
                        return PollOutcome.StoppedOrPaused
                    }
                }

                is Spn2PollResult.RetryableJobError -> {
                    val recovered = apiClient.checkRecentWaybackSnapshot(
                        url = originalUrl,
                        minTimestampUtcMs = startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
                    )
                    if (recovered != null) {
                        repository.markArchived(
                            id = itemId,
                            snapshotUrl = recovered.snapshotUrl,
                            timestamp = recovered.timestamp
                        )
                        return PollOutcome.Completed
                    }
                    return PollOutcome.RetryRequested(status.message)
                }

                is Spn2PollResult.PermanentError -> {
                    repository.markFailed(itemId, status.message)
                    return PollOutcome.Completed
                }
            }
        }

        // Before timing out, check Wayback Availability API in case SPN2 finished silently
        val recoveredSnapshot = apiClient.checkRecentWaybackSnapshot(
            url = originalUrl,
            minTimestampUtcMs = startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
        )
        if (recoveredSnapshot != null) {
            repository.markArchived(
                id = itemId,
                snapshotUrl = recoveredSnapshot.snapshotUrl,
                timestamp = recoveredSnapshot.timestamp
            )
            return PollOutcome.Completed
        }

        return PollOutcome.RetryRequested(
            "Timed out waiting for SPN2 snapshot after 5 min ($jobId)"
        )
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
            subtitle = "$labelPrefix · ${shortHostPath(nextUrl)}",
            phase = phase,
            currentUrl = nextUrl,
            currentIndex = currentIndex,
            completed = completed,
            total = total,
            cooldownUntilMs = endsAtMs,
            processingStartedMs = 0L,
            embedsCaptured = 0,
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
        processingStartedMs: Long,
        embedsCaptured: Int,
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
            processingStartedMs = processingStartedMs,
            embedsCaptured = embedsCaptured,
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
        processingStartedMs: Long,
        embedsCaptured: Int,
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
                .putLong(KEY_PROCESSING_STARTED_MS, processingStartedMs)
                .putInt(KEY_EMBEDS_CAPTURED, embedsCaptured)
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
        const val KEY_PROCESSING_STARTED_MS = "processing_started_ms"
        const val KEY_EMBEDS_CAPTURED = "embeds_captured"
        const val KEY_STATUS_DETAIL = "status_detail"
        const val KEY_ERROR_MESSAGE = "error_message"

        const val PHASE_IDLE = "IDLE"
        const val PHASE_WAITING_SLOT = "WAITING_SLOT"
        const val PHASE_SUBMITTING = "SUBMITTING"
        const val PHASE_PROCESSING = "PROCESSING"
        const val PHASE_RETRYING = "RETRYING"
        const val PHASE_COOLDOWN = "COOLDOWN"
        const val PHASE_RATE_LIMITED = "RATE_LIMITED"
        const val PHASE_PAUSED = "PAUSED"
        const val PHASE_COMPLETED = "COMPLETED"

        private const val FAST_POLL_INTERVAL_MS = 3_000L
        private const val STEADY_POLL_INTERVAL_MS = 5_000L
        private const val FAST_POLL_WINDOW_MS = 30_000L
        private const val MAX_POLL_DURATION_MS = 300_000L
        private const val TRANSIENT_POLL_RETRY_DELAY_MS = 5_000L
        private const val MAX_CONSECUTIVE_POLL_TRANSIENT = 8
        private const val MAX_ITEM_ATTEMPTS = 3
        private const val MAX_SLOT_WAIT_CHECKS = 10
        private const val MAX_BACKOFF_SECONDS = 180
        private const val MAX_SESSION_WAIT_SECONDS = 90
        private const val RESUMABLE_JOB_MAX_AGE_MS = 10 * 60 * 1_000L
        private const val RECENT_SNAPSHOT_WINDOW_MS = 90 * 60 * 1_000L
        private const val SNAPSHOT_CLOCK_SKEW_MS = 2 * 60 * 1_000L
    }
}
