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
import com.example.data.local.ArchiveItemEntity
import com.example.data.model.ArchiveStatus
import com.example.data.model.BatchSettings
import com.example.data.network.Spn2PollResult
import com.example.data.network.Spn2SubmitResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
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
        var pollRateLimits: Int = 0,
        var checkedMidFlightRecovery: Boolean = false
    )

    private class PipelineState(
        val batchStartedMs: Long,
        var dynamicConcurrencyCap: Int,
        var learnedMinGapMs: Long
    ) {
        val activeJobs = mutableListOf<ActiveJob>()
        val retryAttemptsByItem = mutableMapOf<Long, Int>()
        val itemNotBeforeMs = mutableMapOf<Long, Long>()
        val completedTimestampsMs = ArrayDeque<Long>()

        var lastSubmitAtMs: Long = 0L
        var nextAllowedSubmitAtMs: Long = 0L
        var cachedAvailableSlots: Int? = null
        var slotCheckedAtMs: Long = 0L
        var consecutiveSlotWaits: Int = 0
        var consecutiveRateLimits: Int = 0
        var consecutiveCleanSubmits: Int = 0

        var lastNotifSignature: String = ""
        var lastNotifTimeMs: Long = 0L
        var lastProgressSignature: String = ""
        var lastProgressTimeMs: Long = 0L
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo(
            title = "Wayback Batch",
            subtitle = "Starting adaptive SPN2 pipeline…",
            completed = 0,
            total = 0,
            indeterminate = true
        )
    }

    override suspend fun doWork(): Result {
        val repository = container.archiveRepository
        val credentialsStore = container.credentialsStore
        val settingsStore = container.settingsStore

        val credentials = credentialsStore.current()
        if (!credentials.isConfigured) {
            return Result.failure(
                Data.Builder()
                    .putString(KEY_ERROR_MESSAGE, "Archive.org S3 credentials are not configured.")
                    .build()
            )
        }

        if (!hasInternetCapability()) {
            return Result.retry()
        }

        repository.resetInFlightToQueued()

        val bootSettings = settingsStore.current()
        val initialGapMs = if (bootSettings.smartAutoPace) {
            maxOf(bootSettings.cooldownSeconds * 1_000L, SMART_INITIAL_GAP_MS)
        } else {
            bootSettings.cooldownSeconds * 1_000L
        }
        val state = PipelineState(
            batchStartedMs = System.currentTimeMillis(),
            dynamicConcurrencyCap = bootSettings.maxConcurrency,
            learnedMinGapMs = initialGapMs
        )

        try {
            val initialTotal = repository.countAll()
            val initialDone = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                repository.countByStatus(ArchiveStatus.FAILED)

            setForeground(
                createForegroundInfo(
                    title = "Archiving ${min(initialDone + 1, initialTotal.coerceAtLeast(1))} of $initialTotal…",
                    subtitle = "Smart adaptive SPN2 pipeline active",
                    completed = initialDone,
                    total = initialTotal,
                    indeterminate = initialTotal == 0
                )
            )

            restoreResumableJobs(state, bootSettings.maxConcurrency)

            while (!isStopped) {
                val activeSettings = settingsStore.current()
                if (activeSettings.isPaused) {
                    return handlePausedExit(state)
                }

                if (!hasInternetCapability()) {
                    preserveActiveJobs(state)
                    return Result.retry()
                }

                pruneDeletedActiveJobs(state)

                if (state.dynamicConcurrencyCap > activeSettings.maxConcurrency) {
                    state.dynamicConcurrencyCap = activeSettings.maxConcurrency
                }
                val userGapMs = activeSettings.cooldownSeconds * 1_000L
                val minAllowedGapMs = if (activeSettings.smartAutoPace) {
                    maxOf(userGapMs, SMART_FLOOR_GAP_MS)
                } else {
                    userGapMs
                }
                val effectiveGapMs = maxOf(userGapMs, state.learnedMinGapMs)

                val desiredConcurrency = if (activeSettings.captureOutlinks) {
                    min(activeSettings.maxConcurrency, MAX_OUTLINKS_CONCURRENCY).coerceAtLeast(1)
                } else {
                    min(activeSettings.maxConcurrency, state.dynamicConcurrencyCap).coerceAtLeast(1)
                }

                val pollInterrupt = runPollingPhase(
                    state = state,
                    effectiveGapMs = effectiveGapMs,
                    captureOutlinks = activeSettings.captureOutlinks
                )
                if (pollInterrupt != null) return pollInterrupt

                if (isStopped || settingsStore.current().isPaused) continue

                val readyCandidate = findReadyCandidate(state)
                if (readyCandidate != null &&
                    state.activeJobs.size < desiredConcurrency &&
                    System.currentTimeMillis() >= state.nextAllowedSubmitAtMs
                ) {
                    val submitInterrupt = runSubmissionPhase(
                        state = state,
                        candidate = readyCandidate,
                        activeSettings = activeSettings,
                        userGapMs = userGapMs,
                        minAllowedGapMs = minAllowedGapMs,
                        effectiveGapMs = effectiveGapMs
                    )
                    if (submitInterrupt != null) return submitInterrupt
                }

                val remainingQueued = repository.countByStatus(ArchiveStatus.QUEUED)
                if (state.activeJobs.isEmpty() && remainingQueued == 0) {
                    break
                }

                emitTelemetryAndNotification(
                    state = state,
                    fallbackUrl = readyCandidate?.originalUrl.orEmpty(),
                    userGapMs = userGapMs
                )

                sleepUntilNextEvent(
                    state = state,
                    remainingQueued = remainingQueued,
                    desiredConcurrency = desiredConcurrency
                )
            }

            if (isStopped) {
                return withContext(NonCancellable) {
                    preserveActiveJobs(state)
                    repository.resetInFlightToQueued()
                    val stillPaused = settingsStore.current().isPaused
                    val remainingWork = repository.countByStatus(ArchiveStatus.QUEUED)
                    if (!stillPaused && remainingWork > 0) Result.retry() else Result.success()
                }
            }

            return finishBatchAndNotify(state)
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                preserveActiveJobs(state)
                repository.resetInFlightToQueued()
            }
            throw ce
        } catch (e: Exception) {
            withContext(NonCancellable) {
                preserveActiveJobs(state)
                repository.resetInFlightToQueued()
            }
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

    private suspend fun restoreResumableJobs(state: PipelineState, initialCap: Int) {
        val repository = container.archiveRepository
        val initialQueued = repository.getQueuedBatch(limit = initialCap.coerceAtLeast(12))
        val bootNow = System.currentTimeMillis()
        for (candidate in initialQueued) {
            if (state.activeJobs.size >= initialCap) break
            val existingJobId = candidate.jobId?.takeIf { it.isNotBlank() } ?: continue
            val ageMs = bootNow - candidate.updatedAt
            if (ageMs in 0L..RESUMABLE_JOB_MAX_AGE_MS) {
                repository.markResumedProcessing(candidate.id, existingJobId)
                state.activeJobs.add(
                    ActiveJob(
                        itemId = candidate.id,
                        originalUrl = candidate.originalUrl,
                        jobId = existingJobId,
                        startedAtMs = candidate.updatedAt,
                        attemptNumber = 1,
                        nextPollAtMs = bootNow + 1_500L
                    )
                )
            }
        }
    }

    private suspend fun handlePausedExit(state: PipelineState): Result {
        val repository = container.archiveRepository
        preserveActiveJobs(state)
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
            urlsPerMinute = 0f,
            effectivePaceMs = state.learnedMinGapMs,
            statusDetail = "Batch paused"
        )
        return Result.success()
    }

    private suspend fun preserveActiveJobs(state: PipelineState) {
        val repository = container.archiveRepository
        for (job in state.activeJobs) {
            if (repository.exists(job.itemId)) {
                repository.preserveJobAndRequeue(job.itemId)
            }
        }
    }

    private suspend fun pruneDeletedActiveJobs(state: PipelineState) {
        val repository = container.archiveRepository
        val iterator = state.activeJobs.iterator()
        while (iterator.hasNext()) {
            val job = iterator.next()
            val dbItem = repository.getById(job.itemId)
            val stillTrackingSameJob = dbItem != null &&
                dbItem.status == ArchiveStatus.PROCESSING &&
                dbItem.jobId == job.jobId
            if (!stillTrackingSameJob) {
                iterator.remove()
                state.cachedAvailableSlots = null
                if (dbItem == null || dbItem.status == ArchiveStatus.ARCHIVED || dbItem.status == ArchiveStatus.FAILED) {
                    state.retryAttemptsByItem.remove(job.itemId)
                    state.itemNotBeforeMs.remove(job.itemId)
                }
            }
        }
    }

    private suspend fun findReadyCandidate(state: PipelineState): ArchiveItemEntity? {
        val now = System.currentTimeMillis()
        val activeIds = state.activeJobs.mapTo(HashSet()) { it.itemId }
        val queuedCandidates = container.archiveRepository.getQueuedBatch(limit = 32)
        return queuedCandidates.firstOrNull { candidate ->
            candidate.id !in activeIds &&
                (state.itemNotBeforeMs[candidate.id] ?: 0L) <= now
        }
    }

    private suspend fun runPollingPhase(
        state: PipelineState,
        effectiveGapMs: Long,
        captureOutlinks: Boolean
    ): Result? {
        val repository = container.archiveRepository
        val apiClient = container.spn2ApiClient
        val credentialsStore = container.credentialsStore

        val maxPollDurationMs = if (captureOutlinks) MAX_POLL_DURATION_OUTLINKS_MS else MAX_POLL_DURATION_MS
        val midFlightRecoveryMs = if (captureOutlinks) MID_FLIGHT_RECOVERY_OUTLINKS_MS else MID_FLIGHT_RECOVERY_MS

        val pollNow = System.currentTimeMillis()
        val timedOutJobs = state.activeJobs.filter { pollNow - it.startedAtMs >= maxPollDurationMs }
        for (job in timedOutJobs) {
            if (isStopped) break
            val recovered = apiClient.checkRecentWaybackSnapshot(
                url = job.originalUrl,
                minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
            )
            state.activeJobs.remove(job)
            state.cachedAvailableSlots = null
            if (recovered != null) {
                state.retryAttemptsByItem.remove(job.itemId)
                state.itemNotBeforeMs.remove(job.itemId)
                if (repository.exists(job.itemId)) {
                    repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
                }
                recordCompletion(state.completedTimestampsMs)
            } else {
                val timeoutLabel = if (captureOutlinks) "4 min" else "2 min"
                scheduleItemRetryOrFail(
                    itemId = job.itemId,
                    reason = "SPN2 capture stalled after $timeoutLabel (${job.jobId})",
                    retryAttemptsByItem = state.retryAttemptsByItem,
                    itemNotBeforeMs = state.itemNotBeforeMs
                )
            }
        }

        // Mid-flight recovery probe: if SPN2's status endpoint hangs on "pending" after 70s
        // even though Wayback already saved the snapshot, recover it immediately and free the lane!
        val slowJobs = state.activeJobs.filter {
            !it.checkedMidFlightRecovery && (pollNow - it.startedAtMs) >= midFlightRecoveryMs
        }
        for (job in slowJobs) {
            if (isStopped) break
            job.checkedMidFlightRecovery = true
            val recovered = apiClient.checkRecentWaybackSnapshot(
                url = job.originalUrl,
                minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
            )
            if (recovered != null) {
                state.activeJobs.remove(job)
                state.retryAttemptsByItem.remove(job.itemId)
                state.itemNotBeforeMs.remove(job.itemId)
                state.cachedAvailableSlots = state.cachedAvailableSlots?.plus(1)
                if (repository.exists(job.itemId)) {
                    repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
                }
                recordCompletion(state.completedTimestampsMs)
            }
        }

        val hasImmediatelyDue = state.activeJobs.any { pollNow >= it.nextPollAtMs }
        val dueJobs = if (hasImmediatelyDue) {
            state.activeJobs.filter { pollNow + POLL_COALESCE_WINDOW_MS >= it.nextPollAtMs }
        } else {
            emptyList()
        }
        if (dueJobs.isEmpty() || isStopped) return null

        val jobMap = LinkedHashMap<String, String>(dueJobs.size)
        dueJobs.forEach { jobMap[it.jobId] = it.originalUrl }

        val batchResults = apiClient.pollJobStatusesBatch(
            jobIdsToOriginalUrl = jobMap,
            credentials = credentialsStore.current()
        )

        val allTransient = batchResults.values.isNotEmpty() &&
            batchResults.values.all { it is Spn2PollResult.TransientFailure }
        if (allTransient && !hasValidatedInternet()) {
            preserveActiveJobs(state)
            return Result.retry()
        }

        val completedNowMs = System.currentTimeMillis()
        for (job in dueJobs) {
            if (isStopped) break
            // Never skip updating nextPollAtMs — treat any omitted job as a transient failure
            // so a tight polling spin loop is mathematically impossible.
            val pollResult = batchResults[job.jobId]
                ?: Spn2PollResult.TransientFailure("SPN2 status omitted job ${job.jobId}")
            applyPollOutcome(state, job, pollResult, completedNowMs, effectiveGapMs)
        }
        return null
    }

    private suspend fun applyPollOutcome(
        state: PipelineState,
        job: ActiveJob,
        pollResult: Spn2PollResult,
        completedNowMs: Long,
        effectiveGapMs: Long
    ) {
        val repository = container.archiveRepository
        val apiClient = container.spn2ApiClient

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
                state.activeJobs.remove(job)
                state.retryAttemptsByItem.remove(job.itemId)
                state.itemNotBeforeMs.remove(job.itemId)
                if (repository.exists(job.itemId)) {
                    repository.markArchived(
                        id = job.itemId,
                        snapshotUrl = pollResult.snapshotUrl,
                        timestamp = pollResult.timestamp
                    )
                }
                recordCompletion(state.completedTimestampsMs)
                state.consecutiveRateLimits = 0
                state.consecutiveSlotWaits = 0
                state.cachedAvailableSlots = state.cachedAvailableSlots?.plus(1)
            }

            is Spn2PollResult.RateLimited -> {
                job.pollRateLimits++
                state.consecutiveCleanSubmits = 0
                state.learnedMinGapMs = ((maxOf(state.learnedMinGapMs, effectiveGapMs) * 1.25).toLong() + 500L)
                    .coerceIn(SMART_RATE_LIMIT_FLOOR_MS, SMART_MAX_LEARNED_GAP_MS)
                val backoffSec = min(
                    (pollResult.retryAfterSeconds ?: 8) *
                        2.0.pow((job.pollRateLimits - 1).coerceAtMost(2)).toInt(),
                    45
                )
                val resumeAt = completedNowMs + backoffSec * 1_000L
                job.nextPollAtMs = resumeAt
                state.nextAllowedSubmitAtMs = maxOf(state.nextAllowedSubmitAtMs, resumeAt)
            }

            is Spn2PollResult.TransientFailure -> {
                job.consecutiveTransientErrors++
                if (job.consecutiveTransientErrors >= MAX_CONSECUTIVE_POLL_TRANSIENT) {
                    recoverOrScheduleRetry(state, job, pollResult.message)
                } else {
                    job.nextPollAtMs = completedNowMs + TRANSIENT_POLL_RETRY_DELAY_MS
                }
            }

            is Spn2PollResult.RetryableJobError -> {
                recoverOrScheduleRetry(state, job, pollResult.message)
            }

            is Spn2PollResult.PermanentError -> {
                state.activeJobs.remove(job)
                state.retryAttemptsByItem.remove(job.itemId)
                state.itemNotBeforeMs.remove(job.itemId)
                state.cachedAvailableSlots = null
                if (repository.exists(job.itemId)) {
                    repository.markFailed(job.itemId, pollResult.message)
                }
            }
        }
    }

    private suspend fun recoverOrScheduleRetry(
        state: PipelineState,
        job: ActiveJob,
        reason: String
    ) {
        val repository = container.archiveRepository
        val recovered = container.spn2ApiClient.checkRecentWaybackSnapshot(
            url = job.originalUrl,
            minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
        )
        state.activeJobs.remove(job)
        state.cachedAvailableSlots = null
        if (recovered != null) {
            state.retryAttemptsByItem.remove(job.itemId)
            state.itemNotBeforeMs.remove(job.itemId)
            if (repository.exists(job.itemId)) {
                repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
            }
            recordCompletion(state.completedTimestampsMs)
        } else {
            scheduleItemRetryOrFail(
                itemId = job.itemId,
                reason = reason,
                retryAttemptsByItem = state.retryAttemptsByItem,
                itemNotBeforeMs = state.itemNotBeforeMs
            )
        }
    }

    private suspend fun runSubmissionPhase(
        state: PipelineState,
        candidate: ArchiveItemEntity,
        activeSettings: BatchSettings,
        userGapMs: Long,
        minAllowedGapMs: Long,
        effectiveGapMs: Long
    ): Result? {
        val repository = container.archiveRepository
        val apiClient = container.spn2ApiClient
        val credentialsStore = container.credentialsStore
        val settingsStore = container.settingsStore

        val submitNow = System.currentTimeMillis()
        val needSlotRefresh = state.cachedAvailableSlots == null ||
            (state.cachedAvailableSlots ?: 0) <= 0 ||
            (submitNow - state.slotCheckedAtMs) > SLOT_CACHE_TTL_MS

        if (needSlotRefresh) {
            val slotStatus = apiClient.getUserSlotStatus(credentialsStore.current())
            state.slotCheckedAtMs = System.currentTimeMillis()
            if (slotStatus != null) {
                if (slotStatus.dailyCaptures != null &&
                    slotStatus.dailyCapturesLimit != null &&
                    slotStatus.dailyCapturesLimit > 0 &&
                    slotStatus.dailyCaptures >= slotStatus.dailyCapturesLimit
                ) {
                    preserveActiveJobs(state)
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
                state.cachedAvailableSlots = slotStatus.available
            } else if (!hasValidatedInternet()) {
                preserveActiveJobs(state)
                return Result.retry()
            }
        }

        val availableNow = state.cachedAvailableSlots
        if (availableNow != null && availableNow <= 0) {
            state.consecutiveSlotWaits++
            val briskWaitSec = min(3 + (state.consecutiveSlotWaits - 1) * 2, MAX_SLOT_RECHECK_SECONDS)
            state.nextAllowedSubmitAtMs = System.currentTimeMillis() + briskWaitSec * 1_000L
            return null
        }

        state.consecutiveSlotWaits = 0
        val attemptNum = (state.retryAttemptsByItem[candidate.id] ?: 0) + 1
        repository.markSubmitting(candidate.id)

        val submitResult = apiClient.submitUrl(
            url = candidate.originalUrl,
            credentials = credentialsStore.current(),
            captureOutlinks = activeSettings.captureOutlinks,
            skipFirstArchive = activeSettings.skipFirstArchive,
            skipRecentlyArchived = activeSettings.skipRecentlyArchived
        )

        val afterSubmitMs = System.currentTimeMillis()
        state.lastSubmitAtMs = afterSubmitMs

        return applySubmitOutcome(
            state = state,
            candidate = candidate,
            submitResult = submitResult,
            attemptNum = attemptNum,
            afterSubmitMs = afterSubmitMs,
            activeSettings = activeSettings,
            userGapMs = userGapMs,
            minAllowedGapMs = minAllowedGapMs,
            effectiveGapMs = effectiveGapMs
        )
    }

    private suspend fun applySubmitOutcome(
        state: PipelineState,
        candidate: ArchiveItemEntity,
        submitResult: Spn2SubmitResult,
        attemptNum: Int,
        afterSubmitMs: Long,
        activeSettings: BatchSettings,
        userGapMs: Long,
        minAllowedGapMs: Long,
        effectiveGapMs: Long
    ): Result? {
        val repository = container.archiveRepository
        val apiClient = container.spn2ApiClient
        val settingsStore = container.settingsStore

        when (submitResult) {
            is Spn2SubmitResult.Accepted -> {
                state.consecutiveRateLimits = 0
                state.consecutiveCleanSubmits++
                state.cachedAvailableSlots = state.cachedAvailableSlots?.let { (it - 1).coerceAtLeast(0) }

                if (state.consecutiveCleanSubmits >= CLEAN_SUBMITS_FOR_SPEEDUP) {
                    state.consecutiveCleanSubmits = 0
                    if (state.learnedMinGapMs > minAllowedGapMs) {
                        state.learnedMinGapMs = (state.learnedMinGapMs - 300L).coerceAtLeast(minAllowedGapMs)
                    }
                    if (state.dynamicConcurrencyCap < activeSettings.maxConcurrency) {
                        state.dynamicConcurrencyCap = min(
                            state.dynamicConcurrencyCap + 1,
                            activeSettings.maxConcurrency
                        )
                    }
                }

                val nextGapMs = maxOf(userGapMs, state.learnedMinGapMs)
                state.nextAllowedSubmitAtMs = state.lastSubmitAtMs + nextGapMs

                if (repository.exists(candidate.id)) {
                    if (isStopped || settingsStore.current().isPaused) {
                        // Guard against cancel/pause race while submitUrl() was in flight:
                        // preserve the jobId in QUEUED status instead of leaving an orphaned PROCESSING row.
                        repository.saveJobIdQueued(candidate.id, submitResult.jobId)
                    } else {
                        repository.markProcessing(candidate.id, submitResult.jobId)
                        state.activeJobs.add(
                            ActiveJob(
                                itemId = candidate.id,
                                originalUrl = candidate.originalUrl,
                                jobId = submitResult.jobId,
                                startedAtMs = afterSubmitMs,
                                attemptNumber = attemptNum,
                                nextPollAtMs = afterSubmitMs + INITIAL_POLL_DELAY_MS
                            )
                        )
                    }
                }
            }

            is Spn2SubmitResult.AlreadyCapturedRecently -> {
                state.consecutiveRateLimits = 0
                state.retryAttemptsByItem.remove(candidate.id)
                state.itemNotBeforeMs.remove(candidate.id)
                state.nextAllowedSubmitAtMs = state.lastSubmitAtMs + maxOf(min(userGapMs, 2_500L), 1_500L)
                val minMs = afterSubmitMs - RECENT_SNAPSHOT_WINDOW_MS
                val existing = apiClient.checkRecentWaybackSnapshot(candidate.originalUrl, minMs)
                if (repository.exists(candidate.id)) {
                    if (existing != null) {
                        repository.markArchived(
                            id = candidate.id,
                            snapshotUrl = existing.snapshotUrl,
                            timestamp = existing.timestamp
                        )
                    } else {
                        repository.markArchived(
                            id = candidate.id,
                            snapshotUrl = "https://web.archive.org/web/${candidate.originalUrl}",
                            timestamp = ""
                        )
                    }
                    recordCompletion(state.completedTimestampsMs)
                }
            }

            is Spn2SubmitResult.SessionLimitReached -> {
                state.cachedAvailableSlots = 0
                state.consecutiveCleanSubmits = 0
                val minCap = if (state.activeJobs.isEmpty()) 1 else min(2, activeSettings.maxConcurrency)
                state.dynamicConcurrencyCap = (state.dynamicConcurrencyCap - 1).coerceAtLeast(minCap)
                state.consecutiveSlotWaits++
                if (repository.exists(candidate.id)) {
                    repository.resetItemToQueued(candidate.id)
                }
                val briskWaitSec = min(4 + (state.consecutiveSlotWaits - 1) * 2, MAX_SLOT_RECHECK_SECONDS)
                state.nextAllowedSubmitAtMs = afterSubmitMs + briskWaitSec * 1_000L
            }

            is Spn2SubmitResult.RateLimited -> {
                state.consecutiveRateLimits++
                state.consecutiveCleanSubmits = 0
                state.learnedMinGapMs = ((maxOf(state.learnedMinGapMs, effectiveGapMs) * 1.35).toLong() + 800L)
                    .coerceIn(SMART_RATE_LIMIT_FLOOR_MS, SMART_MAX_LEARNED_GAP_MS)
                if (state.dynamicConcurrencyCap > 2) {
                    state.dynamicConcurrencyCap -= 1
                }
                if (repository.exists(candidate.id)) {
                    repository.resetItemToQueued(candidate.id)
                }
                val backoffSec = if (submitResult.retryAfterSeconds != null && submitResult.retryAfterSeconds > 0) {
                    submitResult.retryAfterSeconds.coerceIn(6, MAX_BACKOFF_SECONDS)
                } else {
                    min(10 * state.consecutiveRateLimits, 40)
                }
                state.nextAllowedSubmitAtMs = afterSubmitMs + backoffSec * 1_000L
            }

            is Spn2SubmitResult.DailyLimitReached -> {
                if (repository.exists(candidate.id)) repository.resetItemToQueued(candidate.id)
                preserveActiveJobs(state)
                settingsStore.setPaused(true)
                return Result.failure(
                    Data.Builder().putString(KEY_ERROR_MESSAGE, submitResult.message).build()
                )
            }

            is Spn2SubmitResult.AuthError -> {
                if (repository.exists(candidate.id)) repository.resetItemToQueued(candidate.id)
                preserveActiveJobs(state)
                settingsStore.setPaused(true)
                return Result.failure(
                    Data.Builder().putString(KEY_ERROR_MESSAGE, submitResult.message).build()
                )
            }

            is Spn2SubmitResult.TransientFailure -> {
                if (!hasValidatedInternet()) {
                    if (repository.exists(candidate.id)) repository.resetItemToQueued(candidate.id)
                    preserveActiveJobs(state)
                    return Result.retry()
                }
                state.nextAllowedSubmitAtMs = afterSubmitMs + 3_500L
                scheduleItemRetryOrFail(
                    itemId = candidate.id,
                    reason = submitResult.message,
                    retryAttemptsByItem = state.retryAttemptsByItem,
                    itemNotBeforeMs = state.itemNotBeforeMs
                )
            }

            is Spn2SubmitResult.PermanentFailure -> {
                state.retryAttemptsByItem.remove(candidate.id)
                state.itemNotBeforeMs.remove(candidate.id)
                state.nextAllowedSubmitAtMs = afterSubmitMs + maxOf(min(userGapMs, 3_000L), 1_500L)
                if (repository.exists(candidate.id)) {
                    repository.markFailed(candidate.id, submitResult.message)
                }
            }
        }
        return null
    }

    private suspend fun emitTelemetryAndNotification(
        state: PipelineState,
        fallbackUrl: String,
        userGapMs: Long
    ) {
        val repository = container.archiveRepository
        val totalCount = repository.countAll()
        val completedCount = repository.countByStatus(ArchiveStatus.ARCHIVED) +
            repository.countByStatus(ArchiveStatus.FAILED)
        val currentIndex = (completedCount + 1).coerceAtMost(totalCount.coerceAtLeast(1))
        val now = System.currentTimeMillis()
        val liveRate = calculateUrlsPerMinute(state.completedTimestampsMs, state.batchStartedMs, now)
        val currentPaceMs = maxOf(userGapMs, state.learnedMinGapMs)

        val primaryJob = state.activeJobs.minByOrNull { it.startedAtMs }
        val totalEmbeds = state.activeJobs.sumOf { it.embedsCaptured }

        val (phase, cooldownUntil, statusDetail, subtitle) = when {
            primaryJob != null -> {
                val activeCount = state.activeJobs.size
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
            state.consecutiveRateLimits > 0 && state.nextAllowedSubmitAtMs > now -> {
                val sec = ((state.nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                Quad(
                    PHASE_RATE_LIMITED,
                    state.nextAllowedSubmitAtMs,
                    "Auto-tuning pace · resuming in ${sec}s",
                    "Auto-tuning pace (${sec}s)"
                )
            }
            state.consecutiveSlotWaits > 0 && state.nextAllowedSubmitAtMs > now -> {
                val sec = ((state.nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                Quad(
                    PHASE_WAITING_SLOT,
                    state.nextAllowedSubmitAtMs,
                    "Checking SPN2 slot · ${sec}s",
                    "Waiting for SPN2 slot (${sec}s)"
                )
            }
            state.nextAllowedSubmitAtMs > now -> {
                val sec = ((state.nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                Quad(
                    PHASE_COOLDOWN,
                    state.nextAllowedSubmitAtMs,
                    "Next link in ${sec}s · #$currentIndex/$totalCount",
                    "Smooth pace (${sec}s) · #$currentIndex of $totalCount"
                )
            }
            else -> {
                Quad(
                    PHASE_RETRYING,
                    state.itemNotBeforeMs.values.minOrNull() ?: 0L,
                    "Preparing next link #$currentIndex/$totalCount",
                    "Preparing #$currentIndex of $totalCount"
                )
            }
        }

        val progressSig = "$phase|$completedCount|$totalCount|${state.activeJobs.size}|$totalEmbeds|${primaryJob?.jobId}|$currentPaceMs"
        if (progressSig != state.lastProgressSignature || (now - state.lastProgressTimeMs) >= MIN_PROGRESS_REFRESH_MS) {
            state.lastProgressSignature = progressSig
            state.lastProgressTimeMs = now
            emitProgress(
                phase = phase,
                currentUrl = primaryJob?.originalUrl ?: fallbackUrl,
                currentIndex = currentIndex,
                activeJobCount = state.activeJobs.size,
                completed = completedCount,
                total = totalCount,
                cooldownUntilMs = cooldownUntil,
                processingStartedMs = primaryJob?.startedAtMs ?: 0L,
                embedsCaptured = totalEmbeds,
                urlsPerMinute = liveRate,
                effectivePaceMs = currentPaceMs,
                statusDetail = statusDetail
            )
        }

        val notifSig = "$phase|$completedCount|$totalCount|${state.activeJobs.size}"
        if (notifSig != state.lastNotifSignature || (now - state.lastNotifTimeMs) >= MIN_NOTIF_REFRESH_MS) {
            state.lastNotifSignature = notifSig
            state.lastNotifTimeMs = now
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
    }

    private suspend fun sleepUntilNextEvent(
        state: PipelineState,
        remainingQueued: Int,
        desiredConcurrency: Int
    ) {
        val now = System.currentTimeMillis()
        val wakeCandidates = buildList {
            state.activeJobs.minOfOrNull { it.nextPollAtMs }?.let(::add)
            if (remainingQueued > 0 && state.activeJobs.size < desiredConcurrency) {
                if (state.nextAllowedSubmitAtMs > now) {
                    add(state.nextAllowedSubmitAtMs)
                } else {
                    val earliestRetry = state.itemNotBeforeMs.values.filter { it > now }.minOrNull()
                    add(earliestRetry ?: now)
                }
            }
        }
        val earliestWake = wakeCandidates.minOrNull() ?: (now + 2_000L)
        val rawSleepMs = earliestWake - System.currentTimeMillis()
        if (rawSleepMs <= 50L) return
        val sleepMs = rawSleepMs.coerceIn(150L, 10_000L)

        withTimeoutOrNull(sleepMs) {
            container.settingsStore.settings.first { it.isPaused }
            true
        }
    }

    private suspend fun finishBatchAndNotify(state: PipelineState): Result {
        val repository = container.archiveRepository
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
            urlsPerMinute = 0f,
            effectivePaceMs = state.learnedMinGapMs,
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
    }

    private fun recordCompletion(window: ArrayDeque<Long>) {
        val now = System.currentTimeMillis()
        window.addLast(now)
        val cutoff = now - THROUGHPUT_WINDOW_MS
        while (window.isNotEmpty() && window.first() < cutoff) {
            window.removeFirst()
        }
    }

    private fun calculateUrlsPerMinute(
        window: ArrayDeque<Long>,
        batchStartedMs: Long,
        nowMs: Long
    ): Float {
        val cutoff = nowMs - THROUGHPUT_WINDOW_MS
        while (window.isNotEmpty() && window.first() < cutoff) {
            window.removeFirst()
        }
        if (window.isEmpty()) return 0f
        val elapsedMs = (nowMs - maxOf(batchStartedMs, cutoff)).coerceAtLeast(15_000L)
        return (window.size.toFloat() * 60_000f) / elapsedMs.toFloat()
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
        if (!repository.exists(itemId)) {
            retryAttemptsByItem.remove(itemId)
            itemNotBeforeMs.remove(itemId)
            return
        }
        val attemptsUsed = (retryAttemptsByItem[itemId] ?: 0) + 1
        retryAttemptsByItem[itemId] = attemptsUsed

        if (attemptsUsed < MAX_ITEM_ATTEMPTS) {
            repository.resetItemToQueued(itemId)
            val delaySec = min(6 * attemptsUsed, 30)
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
        urlsPerMinute: Float,
        effectivePaceMs: Long,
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
                .putFloat(KEY_URLS_PER_MINUTE, urlsPerMinute)
                .putLong(KEY_EFFECTIVE_PACE_MS, effectivePaceMs)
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
        const val KEY_URLS_PER_MINUTE = "urls_per_minute"
        const val KEY_EFFECTIVE_PACE_MS = "effective_pace_ms"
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

        private const val INITIAL_POLL_DELAY_MS = 4_000L
        private const val FAST_POLL_INTERVAL_MS = 4_500L
        private const val STEADY_POLL_INTERVAL_MS = 7_000L
        private const val POLL_COALESCE_WINDOW_MS = 1_500L
        private const val FAST_POLL_WINDOW_MS = 30_000L
        private const val MID_FLIGHT_RECOVERY_MS = 70_000L
        private const val MID_FLIGHT_RECOVERY_OUTLINKS_MS = 140_000L
        private const val MAX_POLL_DURATION_MS = 135_000L
        private const val MAX_POLL_DURATION_OUTLINKS_MS = 240_000L
        private const val TRANSIENT_POLL_RETRY_DELAY_MS = 4_500L
        private const val SLOT_CACHE_TTL_MS = 15_000L
        private const val MIN_NOTIF_REFRESH_MS = 6_000L
        private const val MIN_PROGRESS_REFRESH_MS = 2_000L
        private const val THROUGHPUT_WINDOW_MS = 180_000L

        // Adaptive anti-80s-stall rate ceiling constants
        private const val SMART_INITIAL_GAP_MS = 4_200L
        private const val SMART_FLOOR_GAP_MS = 3_400L
        private const val SMART_RATE_LIMIT_FLOOR_MS = 4_800L
        private const val SMART_MAX_LEARNED_GAP_MS = 12_000L
        private const val CLEAN_SUBMITS_FOR_SPEEDUP = 5

        private const val MAX_CONSECUTIVE_POLL_TRANSIENT = 4
        private const val MAX_ITEM_ATTEMPTS = 5
        private const val MAX_SLOT_RECHECK_SECONDS = 8
        private const val MAX_BACKOFF_SECONDS = 65
        private const val MAX_OUTLINKS_CONCURRENCY = 2
        private const val RESUMABLE_JOB_MAX_AGE_MS = 4 * 60 * 1_000L
        private const val RECENT_SNAPSHOT_WINDOW_MS = 90 * 60 * 1_000L
        private const val SNAPSHOT_CLOCK_SKEW_MS = 2 * 60 * 1_000L
    }
}
