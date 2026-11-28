package com.example.worker

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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

    private data class ActiveJob(
        val itemId: Long,
        val originalUrl: String,
        val jobId: String,
        val startedAtMs: Long,
        val attemptNumber: Int,
        var nextPollAtMs: Long,
        var embedsCaptured: Int = 0,
        var consecutiveTransientErrors: Int = 0,
        var pollRateLimits: Int = 0
    )

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo(
            title = "Wayback Batch",
            subtitle = "Preparing high-speed SPN2 pipeline…",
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

        // If device lost network right as worker started, hand straight back to WorkManager
        // (zero battery drain while offline; SystemJobService wakes us the instant internet returns).
        if (!hasInternetCapability()) {
            return Result.retry()
        }

        // Recover any interrupted in-flight items cleanly back to QUEUED (preserving fresh jobIds!)
        repository.resetInFlightToQueued()

        val activeJobs = mutableListOf<ActiveJob>()
        val retryAttemptsByItem = mutableMapOf<Long, Int>()
        val itemNotBeforeMs = mutableMapOf<Long, Long>()

        var lastSubmitAtMs = 0L
        var nextAllowedSubmitAtMs = 0L
        var cachedAvailableSlots: Int? = null
        var slotCheckedAtMs = 0L
        var consecutiveSlotWaits = 0
        var consecutiveRateLimits = 0
        var consecutiveSuccessesSinceThrottle = 0
        var dynamicConcurrencyCap = settingsStore.current().maxConcurrency

        var lastNotifSignature = ""
        var lastNotifTimeMs = 0L
        var lastProgressSignature = ""
        var lastProgressTimeMs = 0L

        try {
            val initialTotal = repository.countAll()
            val initialDone = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                repository.countByStatus(ArchiveStatus.FAILED)

            setForeground(
                createForegroundInfo(
                    title = "Archiving ${min(initialDone + 1, initialTotal.coerceAtLeast(1))} of $initialTotal…",
                    subtitle = "High-speed SPN2 pipeline active",
                    completed = initialDone,
                    total = initialTotal,
                    indeterminate = initialTotal == 0
                )
            )

            // Resume any fresh interrupted SPN2 jobs immediately without submitting duplicates
            val initialCap = settingsStore.current().maxConcurrency
            val initialQueued = repository.getQueuedBatch(limit = initialCap.coerceAtLeast(12))
            val bootNow = System.currentTimeMillis()
            for (candidate in initialQueued) {
                if (activeJobs.size >= initialCap) break
                val existingJobId = candidate.jobId?.takeIf { it.isNotBlank() } ?: continue
                val ageMs = bootNow - candidate.updatedAt
                if (ageMs in 0L..RESUMABLE_JOB_MAX_AGE_MS) {
                    repository.markProcessing(candidate.id, existingJobId)
                    activeJobs.add(
                        ActiveJob(
                            itemId = candidate.id,
                            originalUrl = candidate.originalUrl,
                            jobId = existingJobId,
                            startedAtMs = candidate.updatedAt,
                            attemptNumber = 1,
                            nextPollAtMs = bootNow + 1_000L
                        )
                    )
                }
            }

            while (!isStopped) {
                val activeSettings = settingsStore.current()
                if (activeSettings.isPaused) {
                    activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                    val doneNow = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                        repository.countByStatus(ArchiveStatus.FAILED)
                    emitProgress(
                        phase = PHASE_PAUSED,
                        currentUrl = "",
                        currentIndex = 0,
                        activeJobCount = 0,
                        completed = doneNow,
                        total = repository.countAll(),
                        cooldownUntilMs = 0L,
                        processingStartedMs = 0L,
                        embedsCaptured = 0,
                        statusDetail = "Batch paused"
                    )
                    return Result.success()
                }

                // Bulletproof offline detection: if internet disappeared (screen off or background),
                // preserve all active jobs cleanly and yield Result.retry() so WorkManager auto-resumes
                // the instant connectivity returns with 0% battery drain and 0 false failures.
                if (!hasInternetCapability()) {
                    activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                    return Result.retry()
                }

                // Respect user setting changes dynamically mid-batch
                if (dynamicConcurrencyCap > activeSettings.maxConcurrency) {
                    dynamicConcurrencyCap = activeSettings.maxConcurrency
                }
                val desiredConcurrency = if (activeSettings.captureOutlinks) {
                    min(activeSettings.maxConcurrency, MAX_OUTLINKS_CONCURRENCY).coerceAtLeast(1)
                } else {
                    min(activeSettings.maxConcurrency, dynamicConcurrencyCap).coerceAtLeast(1)
                }

                // ------------------------------------------------------------------
                // PHASE 1: Coalesced single-request batch polling for all due jobs
                // ------------------------------------------------------------------
                val pollNow = System.currentTimeMillis()
                val timedOutJobs = activeJobs.filter { pollNow - it.startedAtMs >= MAX_POLL_DURATION_MS }
                for (job in timedOutJobs) {
                    if (isStopped) break
                    val recovered = apiClient.checkRecentWaybackSnapshot(
                        url = job.originalUrl,
                        minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
                    )
                    activeJobs.remove(job)
                    cachedAvailableSlots = null
                    if (recovered != null) {
                        retryAttemptsByItem.remove(job.itemId)
                        itemNotBeforeMs.remove(job.itemId)
                        repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
                    } else {
                        scheduleItemRetryOrFail(
                            itemId = job.itemId,
                            reason = "Timed out waiting for SPN2 snapshot after 5 min (${job.jobId})",
                            retryAttemptsByItem = retryAttemptsByItem,
                            itemNotBeforeMs = itemNotBeforeMs
                        )
                    }
                }

                // Coalesce jobs due now OR within 1.2s into ONE HTTP POST request to save battery & latency
                val hasImmediatelyDue = activeJobs.any { pollNow >= it.nextPollAtMs }
                val dueJobs = if (hasImmediatelyDue) {
                    activeJobs.filter { pollNow + POLL_COALESCE_WINDOW_MS >= it.nextPollAtMs }
                } else {
                    emptyList()
                }

                if (dueJobs.isNotEmpty() && !isStopped) {
                    val jobMap = LinkedHashMap<String, String>(dueJobs.size)
                    dueJobs.forEach { jobMap[it.jobId] = it.originalUrl }

                    val batchResults = apiClient.pollJobStatusesBatch(
                        jobIdsToOriginalUrl = jobMap,
                        credentials = credentialsStore.current()
                    )

                    // If every polled job hit a transient error and network is now unvalidated/offline,
                    // yield immediately to WorkManager instead of burning retry attempts!
                    val allTransient = batchResults.values.isNotEmpty() &&
                        batchResults.values.all { it is Spn2PollResult.TransientFailure }
                    if (allTransient && !hasValidatedInternet()) {
                        activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                        return Result.retry()
                    }

                    val completedNowMs = System.currentTimeMillis()
                    for (job in dueJobs) {
                        if (isStopped) break
                        val pollResult = batchResults[job.jobId] ?: continue

                        when (pollResult) {
                            is Spn2PollResult.Pending -> {
                                job.consecutiveTransientErrors = 0
                                job.pollRateLimits = 0
                                job.embedsCaptured = pollResult.embedsCount + pollResult.outlinksCount
                                val elapsed = completedNowMs - job.startedAtMs
                                val interval = if (elapsed < FAST_POLL_WINDOW_MS) {
                                    FAST_POLL_INTERVAL_MS
                                } else {
                                    STEADY_POLL_INTERVAL_MS
                                }
                                job.nextPollAtMs = completedNowMs + interval
                            }

                            is Spn2PollResult.Success -> {
                                activeJobs.remove(job)
                                retryAttemptsByItem.remove(job.itemId)
                                itemNotBeforeMs.remove(job.itemId)
                                repository.markArchived(
                                    id = job.itemId,
                                    snapshotUrl = pollResult.snapshotUrl,
                                    timestamp = pollResult.timestamp
                                )
                                consecutiveRateLimits = 0
                                consecutiveSlotWaits = 0
                                cachedAvailableSlots = cachedAvailableSlots?.plus(1)
                                // AIMD additive recovery: +1 lane after every 4 clean completions
                                consecutiveSuccessesSinceThrottle++
                                if (dynamicConcurrencyCap < activeSettings.maxConcurrency &&
                                    consecutiveSuccessesSinceThrottle >= AIMD_RECOVERY_SUCCESSES
                                ) {
                                    dynamicConcurrencyCap = min(
                                        dynamicConcurrencyCap + 1,
                                        activeSettings.maxConcurrency
                                    )
                                    consecutiveSuccessesSinceThrottle = 0
                                }
                            }

                            is Spn2PollResult.RateLimited -> {
                                job.pollRateLimits++
                                // AIMD multiplicative decrease: halve concurrency gently instead of stalling at 1
                                dynamicConcurrencyCap = (dynamicConcurrencyCap / 2).coerceAtLeast(1)
                                consecutiveSuccessesSinceThrottle = 0
                                val backoffSec = min(
                                    (pollResult.retryAfterSeconds ?: 6) *
                                        2.0.pow((job.pollRateLimits - 1).coerceAtMost(3)).toInt(),
                                    60
                                )
                                val resumeAt = completedNowMs + backoffSec * 1_000L
                                job.nextPollAtMs = resumeAt
                                nextAllowedSubmitAtMs = maxOf(nextAllowedSubmitAtMs, resumeAt)
                            }

                            is Spn2PollResult.TransientFailure -> {
                                job.consecutiveTransientErrors++
                                if (job.consecutiveTransientErrors >= MAX_CONSECUTIVE_POLL_TRANSIENT) {
                                    val recovered = apiClient.checkRecentWaybackSnapshot(
                                        url = job.originalUrl,
                                        minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
                                    )
                                    activeJobs.remove(job)
                                    cachedAvailableSlots = null
                                    if (recovered != null) {
                                        retryAttemptsByItem.remove(job.itemId)
                                        itemNotBeforeMs.remove(job.itemId)
                                        repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
                                    } else {
                                        scheduleItemRetryOrFail(
                                            itemId = job.itemId,
                                            reason = pollResult.message,
                                            retryAttemptsByItem = retryAttemptsByItem,
                                            itemNotBeforeMs = itemNotBeforeMs
                                        )
                                    }
                                } else {
                                    job.nextPollAtMs = completedNowMs + TRANSIENT_POLL_RETRY_DELAY_MS
                                }
                            }

                            is Spn2PollResult.RetryableJobError -> {
                                val recovered = apiClient.checkRecentWaybackSnapshot(
                                    url = job.originalUrl,
                                    minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
                                )
                                activeJobs.remove(job)
                                cachedAvailableSlots = null
                                if (recovered != null) {
                                    retryAttemptsByItem.remove(job.itemId)
                                    itemNotBeforeMs.remove(job.itemId)
                                    repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
                                } else {
                                    scheduleItemRetryOrFail(
                                        itemId = job.itemId,
                                        reason = pollResult.message,
                                        retryAttemptsByItem = retryAttemptsByItem,
                                        itemNotBeforeMs = itemNotBeforeMs
                                    )
                                }
                            }

                            is Spn2PollResult.PermanentError -> {
                                activeJobs.remove(job)
                                retryAttemptsByItem.remove(job.itemId)
                                itemNotBeforeMs.remove(job.itemId)
                                cachedAvailableSlots = null
                                repository.markFailed(job.itemId, pollResult.message)
                            }
                        }
                    }
                }

                if (isStopped || settingsStore.current().isPaused) continue

                // ------------------------------------------------------------------
                // PHASE 2: Refill free pipeline lanes cleanly paced by cooldown
                // ------------------------------------------------------------------
                val submitNow = System.currentTimeMillis()
                val activeIds = activeJobs.mapTo(HashSet()) { it.itemId }
                val queuedCandidates = repository.getQueuedBatch(limit = 32)
                val readyCandidate = queuedCandidates.firstOrNull { candidate ->
                    candidate.id !in activeIds &&
                        (itemNotBeforeMs[candidate.id] ?: 0L) <= submitNow
                }

                if (readyCandidate != null &&
                    activeJobs.size < desiredConcurrency &&
                    submitNow >= nextAllowedSubmitAtMs
                ) {
                    // Refresh SPN2 slot status only if uncached, zero, or stale (> 15s)
                    val needSlotRefresh = cachedAvailableSlots == null ||
                        (cachedAvailableSlots ?: 0) <= 0 ||
                        (submitNow - slotCheckedAtMs) > SLOT_CACHE_TTL_MS

                    if (needSlotRefresh) {
                        val slotStatus = apiClient.getUserSlotStatus(credentialsStore.current())
                        slotCheckedAtMs = System.currentTimeMillis()
                        if (slotStatus != null) {
                            if (slotStatus.dailyCaptures != null &&
                                slotStatus.dailyCapturesLimit != null &&
                                slotStatus.dailyCapturesLimit > 0 &&
                                slotStatus.dailyCaptures >= slotStatus.dailyCapturesLimit
                            ) {
                                activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                                settingsStore.setPaused(true)
                                return Result.failure(
                                    Data.Builder()
                                        .putString(
                                            KEY_ERROR_MESSAGE,
                                            "Archive.org daily capture limit reached. Try again after quota resets."
                                        )
                                        .build()
                                )
                            }
                            cachedAvailableSlots = slotStatus.available
                        } else if (!hasValidatedInternet()) {
                            activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                            return Result.retry()
                        }
                    }

                    val availableNow = cachedAvailableSlots
                    if (availableNow != null && availableNow <= 0) {
                        consecutiveSlotWaits++
                        val briskWaitSec = min(3 + (consecutiveSlotWaits - 1) * 2, MAX_SLOT_RECHECK_SECONDS)
                        nextAllowedSubmitAtMs = System.currentTimeMillis() + briskWaitSec * 1_000L
                    } else {
                        consecutiveSlotWaits = 0
                        val attemptNum = (retryAttemptsByItem[readyCandidate.id] ?: 0) + 1
                        repository.markSubmitting(readyCandidate.id)

                        val submitResult = apiClient.submitUrl(
                            url = readyCandidate.originalUrl,
                            credentials = credentialsStore.current(),
                            captureOutlinks = activeSettings.captureOutlinks,
                            skipFirstArchive = activeSettings.skipFirstArchive,
                            skipRecentlyArchived = activeSettings.skipRecentlyArchived
                        )

                        val afterSubmitMs = System.currentTimeMillis()
                        lastSubmitAtMs = afterSubmitMs

                        when (submitResult) {
                            is Spn2SubmitResult.Accepted -> {
                                consecutiveRateLimits = 0
                                cachedAvailableSlots = cachedAvailableSlots?.let { (it - 1).coerceAtLeast(0) }
                                nextAllowedSubmitAtMs = lastSubmitAtMs + activeSettings.cooldownSeconds * 1_000L
                                repository.markProcessing(readyCandidate.id, submitResult.jobId)
                                activeJobs.add(
                                    ActiveJob(
                                        itemId = readyCandidate.id,
                                        originalUrl = readyCandidate.originalUrl,
                                        jobId = submitResult.jobId,
                                        startedAtMs = afterSubmitMs,
                                        attemptNumber = attemptNum,
                                        nextPollAtMs = afterSubmitMs + INITIAL_POLL_DELAY_MS
                                    )
                                )
                            }

                            is Spn2SubmitResult.AlreadyCapturedRecently -> {
                                consecutiveRateLimits = 0
                                retryAttemptsByItem.remove(readyCandidate.id)
                                itemNotBeforeMs.remove(readyCandidate.id)
                                nextAllowedSubmitAtMs = lastSubmitAtMs + min(activeSettings.cooldownSeconds, 2) * 1_000L
                                val minMs = afterSubmitMs - RECENT_SNAPSHOT_WINDOW_MS
                                val existing = apiClient.checkRecentWaybackSnapshot(readyCandidate.originalUrl, minMs)
                                if (existing != null) {
                                    repository.markArchived(
                                        id = readyCandidate.id,
                                        snapshotUrl = existing.snapshotUrl,
                                        timestamp = existing.timestamp
                                    )
                                } else {
                                    repository.markArchived(
                                        id = readyCandidate.id,
                                        snapshotUrl = "https://web.archive.org/web/${readyCandidate.originalUrl}",
                                        timestamp = ""
                                    )
                                }
                            }

                            is Spn2SubmitResult.SessionLimitReached -> {
                                cachedAvailableSlots = 0
                                dynamicConcurrencyCap = (dynamicConcurrencyCap / 2).coerceAtLeast(1)
                                consecutiveSuccessesSinceThrottle = 0
                                consecutiveSlotWaits++
                                repository.resetItemToQueued(readyCandidate.id)
                                val briskWaitSec = min(4 + (consecutiveSlotWaits - 1) * 2, MAX_SLOT_RECHECK_SECONDS)
                                nextAllowedSubmitAtMs = afterSubmitMs + briskWaitSec * 1_000L
                            }

                            is Spn2SubmitResult.RateLimited -> {
                                consecutiveRateLimits++
                                dynamicConcurrencyCap = (dynamicConcurrencyCap / 2).coerceAtLeast(1)
                                consecutiveSuccessesSinceThrottle = 0
                                repository.resetItemToQueued(readyCandidate.id)
                                val baseDelay = maxOf(
                                    submitResult.retryAfterSeconds ?: 0,
                                    activeSettings.cooldownSeconds,
                                    4
                                )
                                val backoffSec = min(
                                    (baseDelay * 2.0.pow((consecutiveRateLimits - 1).coerceAtMost(3))).toInt(),
                                    MAX_BACKOFF_SECONDS
                                )
                                nextAllowedSubmitAtMs = afterSubmitMs + backoffSec * 1_000L
                            }

                            is Spn2SubmitResult.DailyLimitReached -> {
                                repository.resetItemToQueued(readyCandidate.id)
                                activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                                settingsStore.setPaused(true)
                                return Result.failure(
                                    Data.Builder()
                                        .putString(KEY_ERROR_MESSAGE, submitResult.message)
                                        .build()
                                )
                            }

                            is Spn2SubmitResult.AuthError -> {
                                repository.resetItemToQueued(readyCandidate.id)
                                activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                                settingsStore.setPaused(true)
                                return Result.failure(
                                    Data.Builder()
                                        .putString(KEY_ERROR_MESSAGE, submitResult.message)
                                        .build()
                                )
                            }

                            is Spn2SubmitResult.TransientFailure -> {
                                // If internet dropped mid-submit, DO NOT burn retry count or fail the item!
                                // Preserve everything and hand back to WorkManager for automatic resume.
                                if (!hasValidatedInternet()) {
                                    repository.resetItemToQueued(readyCandidate.id)
                                    activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                                    return Result.retry()
                                }
                                nextAllowedSubmitAtMs = afterSubmitMs + 3_000L
                                scheduleItemRetryOrFail(
                                    itemId = readyCandidate.id,
                                    reason = submitResult.message,
                                    retryAttemptsByItem = retryAttemptsByItem,
                                    itemNotBeforeMs = itemNotBeforeMs
                                )
                            }

                            is Spn2SubmitResult.PermanentFailure -> {
                                retryAttemptsByItem.remove(readyCandidate.id)
                                itemNotBeforeMs.remove(readyCandidate.id)
                                nextAllowedSubmitAtMs = afterSubmitMs + min(activeSettings.cooldownSeconds, 2) * 1_000L
                                repository.markFailed(readyCandidate.id, submitResult.message)
                            }
                        }
                    }
                }

                // ------------------------------------------------------------------
                // PHASE 3: Check completion & update calm UI + notification progress
                // ------------------------------------------------------------------
                val remainingQueued = repository.countByStatus(ArchiveStatus.QUEUED)
                if (activeJobs.isEmpty() && remainingQueued == 0) {
                    break
                }

                val totalCount = repository.countAll()
                val completedCount = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                    repository.countByStatus(ArchiveStatus.FAILED)
                val currentIndex = (completedCount + 1).coerceAtMost(totalCount.coerceAtLeast(1))
                val now = System.currentTimeMillis()

                val primaryJob = activeJobs.minByOrNull { it.startedAtMs }
                val totalEmbeds = activeJobs.sumOf { it.embedsCaptured }

                val (phase, cooldownUntil, statusDetail, subtitle) = when {
                    primaryJob != null -> {
                        val activeCount = activeJobs.size
                        val detail = if (activeCount > 1) {
                            "Capturing $activeCount parallel · #$currentIndex/$totalCount"
                        } else if (totalEmbeds > 0) {
                            "Capturing #$currentIndex/$totalCount · $totalEmbeds resources"
                        } else {
                            "Capturing #$currentIndex of $totalCount"
                        }
                        val sub = if (activeCount > 1) {
                            "$activeCount active · ${shortHostPath(primaryJob.originalUrl)}"
                        } else {
                            "Capturing ${shortHostPath(primaryJob.originalUrl)}"
                        }
                        Quad(PHASE_PROCESSING, 0L, detail, sub)
                    }
                    consecutiveRateLimits > 0 && nextAllowedSubmitAtMs > now -> {
                        val sec = ((nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                        Quad(
                            PHASE_RATE_LIMITED,
                            nextAllowedSubmitAtMs,
                            "Rate limit backoff · ${sec}s",
                            "Rate limit backoff (${sec}s)"
                        )
                    }
                    consecutiveSlotWaits > 0 && nextAllowedSubmitAtMs > now -> {
                        val sec = ((nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                        Quad(
                            PHASE_WAITING_SLOT,
                            nextAllowedSubmitAtMs,
                            "Checking SPN2 slot · ${sec}s",
                            "Waiting for SPN2 slot (${sec}s)"
                        )
                    }
                    nextAllowedSubmitAtMs > now -> {
                        val sec = ((nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                        Quad(
                            PHASE_COOLDOWN,
                            nextAllowedSubmitAtMs,
                            "Next link in ${sec}s · #$currentIndex/$totalCount",
                            "Cooldown (${sec}s) · #$currentIndex of $totalCount"
                        )
                    }
                    else -> {
                        Quad(
                            PHASE_RETRYING,
                            itemNotBeforeMs.values.minOrNull() ?: 0L,
                            "Preparing next link #$currentIndex/$totalCount",
                            "Preparing #$currentIndex of $totalCount"
                        )
                    }
                }

                val progressSig = "$phase|$completedCount|$totalCount|${activeJobs.size}|$totalEmbeds|${primaryJob?.jobId}"
                if (progressSig != lastProgressSignature || (now - lastProgressTimeMs) >= MIN_PROGRESS_REFRESH_MS) {
                    lastProgressSignature = progressSig
                    lastProgressTimeMs = now
                    emitProgress(
                        phase = phase,
                        currentUrl = primaryJob?.originalUrl ?: readyCandidate?.originalUrl.orEmpty(),
                        currentIndex = currentIndex,
                        activeJobCount = activeJobs.size,
                        completed = completedCount,
                        total = totalCount,
                        cooldownUntilMs = cooldownUntil,
                        processingStartedMs = primaryJob?.startedAtMs ?: 0L,
                        embedsCaptured = totalEmbeds,
                        statusDetail = statusDetail
                    )
                }

                val notifSig = "$phase|$completedCount|$totalCount|${activeJobs.size}"
                if (notifSig != lastNotifSignature || (now - lastNotifTimeMs) >= MIN_NOTIF_REFRESH_MS) {
                    lastNotifSignature = notifSig
                    lastNotifTimeMs = now
                    setForeground(
                        createForegroundInfo(
                            title = "Archiving $currentIndex of $totalCount…",
                            subtitle = subtitle,
                            completed = completedCount,
                            total = totalCount,
                            indeterminate = totalCount <= 0
                        )
                    )
                }

                // ------------------------------------------------------------------
                // PHASE 4: Zero-drain single interruptible sleep until next event
                // ------------------------------------------------------------------
                val wakeCandidates = buildList {
                    activeJobs.minOfOrNull { it.nextPollAtMs }?.let(::add)
                    if (remainingQueued > 0 && activeJobs.size < desiredConcurrency) {
                        if (nextAllowedSubmitAtMs > now) {
                            add(nextAllowedSubmitAtMs)
                        } else {
                            val earliestRetry = itemNotBeforeMs.values.filter { it > now }.minOrNull()
                            if (earliestRetry != null) {
                                add(earliestRetry)
                            } else {
                                // Ready to submit another queued lane immediately
                                add(now)
                            }
                        }
                    }
                }
                val earliestWake = wakeCandidates.minOrNull() ?: (now + 2_000L)
                val rawSleepMs = earliestWake - System.currentTimeMillis()
                if (rawSleepMs <= 50L) {
                    continue
                }
                val sleepMs = rawSleepMs.coerceIn(150L, 10_000L)

                val pausedDuringWait = withTimeoutOrNull(sleepMs) {
                    settingsStore.settings.first { it.isPaused }
                    true
                } ?: false

                if (pausedDuringWait) continue
            }

            // CRITICAL FIX FOR OFFLINE -> ONLINE AUTO-RESUME:
            // If WorkManager stopped us (network dropped while screen off, Doze/constraint stop,
            // or OS execution window limit), NEVER return Result.success() while work remains!
            // Returning Result.retry() keeps the job queued on NetworkType.CONNECTED so Android
            // automatically restarts it the instant internet comes back.
            if (isStopped) {
                activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
                repository.resetInFlightToQueued()
                val stillPaused = settingsStore.current().isPaused
                val remainingWork = repository.countByStatus(ArchiveStatus.QUEUED)
                return if (!stillPaused && remainingWork > 0) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }

            val finalTotal = repository.countAll()
            val finalArchived = repository.countByStatus(ArchiveStatus.ARCHIVED)
            val finalFailed = repository.countByStatus(ArchiveStatus.FAILED)

            emitProgress(
                phase = PHASE_COMPLETED,
                currentUrl = "",
                currentIndex = finalTotal,
                activeJobCount = 0,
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
            activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
            repository.resetInFlightToQueued()
            throw ce
        } catch (e: Exception) {
            activeJobs.forEach { repository.preserveJobAndRequeue(it.itemId) }
            repository.resetInFlightToQueued()
            if (!hasValidatedInternet()) {
                return Result.retry()
            }
            return Result.failure(
                Data.Builder()
                    .putString(KEY_ERROR_MESSAGE, e.localizedMessage ?: "Unexpected worker error")
                    .build()
            )
        }
    }

    private fun hasInternetCapability(): Boolean {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun hasValidatedInternet(): Boolean {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private suspend fun scheduleItemRetryOrFail(
        itemId: Long,
        reason: String,
        retryAttemptsByItem: MutableMap<Long, Int>,
        itemNotBeforeMs: MutableMap<Long, Long>
    ) {
        val repository = container.archiveRepository
        val attemptsUsed = (retryAttemptsByItem[itemId] ?: 0) + 1
        retryAttemptsByItem[itemId] = attemptsUsed

        if (attemptsUsed < MAX_ITEM_ATTEMPTS) {
            repository.resetItemToQueued(itemId)
            val delaySec = min(6 * attemptsUsed, 20)
            itemNotBeforeMs[itemId] = System.currentTimeMillis() + delaySec * 1_000L
        } else {
            retryAttemptsByItem.remove(itemId)
            itemNotBeforeMs.remove(itemId)
            repository.markFailed(itemId, reason)
        }
    }

    private data class Quad(
        val phase: String,
        val cooldownUntilMs: Long,
        val statusDetail: String,
        val subtitle: String
    )

    private suspend fun emitProgress(
        phase: String,
        currentUrl: String,
        currentIndex: Int,
        activeJobCount: Int,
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
                .putInt(KEY_ACTIVE_JOB_COUNT, activeJobCount)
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
        const val KEY_ACTIVE_JOB_COUNT = "active_job_count"
        const val KEY_COMPLETED_COUNT = "completed_count"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_COOLDOWN_UNTIL_MS = "cooldown_until_ms"
        const val KEY_PROCESSING_STARTED_MS = "processing_started_ms"
        const val KEY_EMBEDS_CAPTURED = "embeds_captured"
        const val KEY_STATUS_DETAIL = "status_detail"
        const val KEY_ERROR_MESSAGE = "error_message"

        const val PHASE_IDLE = "IDLE"
        const val PHASE_WAITING_NETWORK = "WAITING_NETWORK"
        const val PHASE_WAITING_SLOT = "WAITING_SLOT"
        const val PHASE_SUBMITTING = "SUBMITTING"
        const val PHASE_PROCESSING = "PROCESSING"
        const val PHASE_RETRYING = "RETRYING"
        const val PHASE_COOLDOWN = "COOLDOWN"
        const val PHASE_RATE_LIMITED = "RATE_LIMITED"
        const val PHASE_PAUSED = "PAUSED"
        const val PHASE_COMPLETED = "COMPLETED"

        private const val INITIAL_POLL_DELAY_MS = 2_800L
        private const val FAST_POLL_INTERVAL_MS = 2_800L
        private const val STEADY_POLL_INTERVAL_MS = 4_500L
        private const val POLL_COALESCE_WINDOW_MS = 1_200L
        private const val FAST_POLL_WINDOW_MS = 25_000L
        private const val MAX_POLL_DURATION_MS = 300_000L
        private const val TRANSIENT_POLL_RETRY_DELAY_MS = 4_000L
        private const val SLOT_CACHE_TTL_MS = 15_000L
        private const val MIN_NOTIF_REFRESH_MS = 6_000L
        private const val MIN_PROGRESS_REFRESH_MS = 2_000L
        private const val MAX_CONSECUTIVE_POLL_TRANSIENT = 8
        private const val MAX_ITEM_ATTEMPTS = 3
        private const val MAX_SLOT_RECHECK_SECONDS = 8
        private const val MAX_BACKOFF_SECONDS = 90
        private const val MAX_OUTLINKS_CONCURRENCY = 2
        private const val AIMD_RECOVERY_SUCCESSES = 4
        private const val RESUMABLE_JOB_MAX_AGE_MS = 10 * 60 * 1_000L
        private const val RECENT_SNAPSHOT_WINDOW_MS = 90 * 60 * 1_000L
        private const val SNAPSHOT_CLOCK_SKEW_MS = 2 * 60 * 1_000L
    }
}
