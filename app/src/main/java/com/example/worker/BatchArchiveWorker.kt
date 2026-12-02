package com.example.worker

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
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
import com.example.data.model.ArchivingEngineMode
import com.example.data.model.BatchSettings
import com.example.data.model.BatteryPowerMode
import com.example.data.network.CdxLookupResult
import com.example.data.network.Spn2PollResult
import com.example.data.network.Spn2SubmitResult
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min
import kotlin.math.pow

/**
 * Slot-driven, zero-waste decoupled SPN2 archiving worker:
 *
 * 1. **Fast Slot-Driven Submission Coroutine**: Continuously fills open SPN2 server slots
 *    without artificial 4s delays or waiting for slow `/save/status` confirmations (because
 *    SPN2 frees server slots as soon as capture finishes, often before `/save/status` updates!).
 *    - `SessionLimitReached` ("all slots momentarily busy") is handled cleanly with a brisk
 *      2–3s slot re-check and NEVER triggers rate-limit slowdowns.
 *    - Real HTTP 429 (`RateLimited`) re-queues the URL cleanly (never failing it), applies
 *      brief backoff, and quickly ramps back to full speed once submissions succeed.
 * 2. **Independent Background Status & Slot Updater Coroutine**: Polls all submitted jobs in
 *    batched `POST /save/status` calls (25 per request), refreshes live free server slots in
 *    the background, and immediately marks items ARCHIVED or FAILED.
 */
class BatchArchiveWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val container
        get() = (applicationContext as WaybackBatchApplication).container

    private data class TrackedJob(
        val itemId: Long,
        val originalUrl: String,
        val jobId: String,
        val startedAtMs: Long,
        var nextPollAtMs: Long,
        var embedsCaptured: Int = 0,
        var consecutiveTransientErrors: Int = 0,
        var pollRateLimits: Int = 0,
        var checkedMidFlightRecovery: Boolean = false
    )

    private data class PowerProfile(
        val isEcoActive: Boolean,
        val pollFastMs: Long,
        val pollSteadyMs: Long,
        val slotProbeFastMs: Long,
        val slotProbeSteadyMs: Long,
        val progressMinRefreshMs: Long,
        val notifMinRefreshMs: Long,
        val idleSleepCapMs: Long,
        val maxBurstCap: Int
    )

    private class PipelineState(
        val batchStartedMs: Long,
        var learnedMinGapMs: Long
    ) {
        val trackedJobs = mutableListOf<TrackedJob>()
        val retryAttemptsByItem = mutableMapOf<Long, Int>()
        val itemNotBeforeMs = mutableMapOf<Long, Long>()
        val hostNotBeforeMs = mutableMapOf<String, Long>()
        val completedTimestampsMs = ArrayDeque<Long>()
        val throughputHistory = ArrayDeque<Float>()

        var lastSubmitAtMs: Long = 0L
        var nextAllowedSubmitAtMs: Long = 0L
        var consecutiveRateLimits: Int = 0
        var consecutiveSlotWaits: Int = 0
        var consecutiveCleanSubmits: Int = 0
        var latestSubmittedUrl: String = ""
        var isSubmittingNow: Boolean = false
        var cdxSkippedCount: Int = 0
        var cdxCheckedIds = HashSet<Long>()
        var cdxBackoffUntilMs: Long = 0L
        var autoRecoveryPassRan: Boolean = false
        var lastSparklineSampleMs: Long = 0L

        // Real-time server slot telemetry refreshed asynchronously (never blocks submits!)
        var serverAvailableSlots: Int? = null
        var lastSlotCheckAtMs: Long = 0L

        var lastNotifSignature: String = ""
        var lastNotifTimeMs: Long = 0L
        var lastProgressSignature: String = ""
        var lastProgressTimeMs: Long = 0L
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo(
            title = "Wayback Batch",
            subtitle = "Starting slot-driven SPN2 pipeline…",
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
            learnedMinGapMs = initialGapMs
        )
        val stateMutex = Mutex()
        val telemetryMutex = Mutex()
        val stopResult = AtomicReference<Result?>(null)
        val submitterDone = AtomicBoolean(false)
        val updaterWake = Channel<Unit>(Channel.CONFLATED)
        val submitterWake = Channel<Unit>(Channel.CONFLATED)

        try {
            val initialTotal = repository.countAll()
            val initialDone = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                repository.countByStatus(ArchiveStatus.FAILED)

            setForeground(
                createForegroundInfo(
                    title = "Archiving ${min(initialDone + 1, initialTotal.coerceAtLeast(1))} of $initialTotal…",
                    subtitle = "Slot-driven fast submission active",
                    completed = initialDone,
                    total = initialTotal,
                    indeterminate = initialTotal == 0
                )
            )

            // Boot-time slot probe + job restoration in parallel so free SPN2 slots are known at t=0ms
            coroutineScope {
                val bootSlotDeferred = async {
                    container.spn2ApiClient.getUserSlotStatus(credentials)
                }
                restoreResumableJobs(state, stateMutex, computeTrackedCeiling(bootSettings))
                val bootSlots = bootSlotDeferred.await()
                if (bootSlots?.available != null) {
                    stateMutex.withLock {
                        state.serverAvailableSlots = bootSlots.available
                        state.lastSlotCheckAtMs = System.currentTimeMillis()
                    }
                }
            }

            coroutineScope {
                val submitJob = launch {
                    runSubmissionLoop(
                        state = state,
                        stateMutex = stateMutex,
                        telemetryMutex = telemetryMutex,
                        stopResult = stopResult,
                        updaterWake = updaterWake,
                        submitterWake = submitterWake
                    )
                    submitterDone.set(true)
                    updaterWake.trySend(Unit)
                }

                val statusJob = launch {
                    runStatusUpdaterLoop(
                        state = state,
                        stateMutex = stateMutex,
                        telemetryMutex = telemetryMutex,
                        stopResult = stopResult,
                        submitterDone = submitterDone,
                        updaterWake = updaterWake,
                        submitterWake = submitterWake
                    )
                    submitterWake.trySend(Unit)
                }

                // Pause observer: immediately triggers clean exit without waiting on sleep timers
                val pauseWatchJob = launch {
                    runCatching {
                        settingsStore.settings.first { it.isPaused }
                        stopResult.compareAndSet(null, Result.success())
                        submitJob.cancel()
                        statusJob.cancel()
                    }
                }

                submitJob.join()
                statusJob.join()
                pauseWatchJob.cancel()
            }

            if (settingsStore.current().isPaused) {
                return withContext(NonCancellable) {
                    handlePausedExit(state, stateMutex)
                }
            }

            val forcedResult = stopResult.get()
            if (forcedResult != null) {
                return withContext(NonCancellable) {
                    preserveTrackedJobs(state, stateMutex)
                    repository.resetInFlightToQueued()
                    forcedResult
                }
            }

            if (isStopped) {
                return withContext(NonCancellable) {
                    preserveTrackedJobs(state, stateMutex)
                    repository.resetInFlightToQueued()
                    val stillPaused = settingsStore.current().isPaused
                    val remainingWork = repository.countByStatus(ArchiveStatus.QUEUED)
                    if (!stillPaused && remainingWork > 0) Result.retry() else Result.success()
                }
            }

            return finishBatchAndNotify(state, stateMutex)
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                preserveTrackedJobs(state, stateMutex)
                repository.resetInFlightToQueued()
            }
            if (settingsStore.current().isPaused) {
                return withContext(NonCancellable) {
                    handlePausedExit(state, stateMutex)
                }
            }
            val forced = stopResult.get()
            if (forced != null) return forced
            throw ce
        } catch (e: Exception) {
            withContext(NonCancellable) {
                preserveTrackedJobs(state, stateMutex)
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

    /**
     * Slot-driven submission lane:
     * Submits queued URLs immediately whenever SPN2 has free slots (even if previous jobs
     * haven't yet shown up as "success" in `/save/status`), with zero artificial 4s stalls.
     */
    private suspend fun runSubmissionLoop(
        state: PipelineState,
        stateMutex: Mutex,
        telemetryMutex: Mutex,
        stopResult: AtomicReference<Result?>,
        updaterWake: Channel<Unit>,
        submitterWake: Channel<Unit>
    ) {
        val repository = container.archiveRepository
        val apiClient = container.spn2ApiClient
        val credentialsStore = container.credentialsStore
        val settingsStore = container.settingsStore

        while (!isStopped && stopResult.get() == null) {
            val activeSettings = settingsStore.current()
            if (activeSettings.isPaused) return

            if (!hasInternetCapability()) {
                stopResult.compareAndSet(null, Result.retry())
                return
            }

            val powerProfile = resolvePowerProfile(activeSettings)
            val userGapMs = when (activeSettings.engineMode) {
                ArchivingEngineMode.STEALTH_SAFE -> maxOf(activeSettings.cooldownSeconds * 1_000L, 3_500L)
                else -> activeSettings.cooldownSeconds * 1_000L
            }
            val minAllowedGapMs = if (activeSettings.smartAutoPace) {
                maxOf(userGapMs, SMART_FLOOR_GAP_MS)
            } else {
                userGapMs
            }

            val now = System.currentTimeMillis()
            val snap = stateMutex.withLock {
                if (state.consecutiveRateLimits == 0 && state.learnedMinGapMs > maxOf(userGapMs, SMART_INITIAL_GAP_MS)) {
                    state.learnedMinGapMs = maxOf(userGapMs, minAllowedGapMs)
                }
                val baseCeiling = computeTrackedCeiling(activeSettings)
                val hasConfirmedFreeSlot = (state.serverAvailableSlots ?: -1) > 0 && !activeSettings.captureOutlinks
                val effectiveCeiling = if (hasConfirmedFreeSlot) {
                    maxOf(baseCeiling, HARD_MAX_TRACKED)
                } else {
                    baseCeiling
                }
                SubmitSnapshot(
                    trackedCount = state.trackedJobs.size,
                    effectiveCeiling = effectiveCeiling,
                    nextAllowedMs = state.nextAllowedSubmitAtMs,
                    effectiveGapMs = if (activeSettings.smartAutoPace) {
                        maxOf(userGapMs, state.learnedMinGapMs)
                    } else {
                        userGapMs
                    },
                    activeIds = state.trackedJobs.mapTo(HashSet()) { it.itemId },
                    notBeforeSnapshot = HashMap(state.itemNotBeforeMs),
                    hostNotBeforeSnapshot = HashMap(state.hostNotBeforeMs)
                )
            }

            val queuedCandidates = repository.getQueuedBatch(limit = 120)
            val readyCandidates = queuedCandidates.filter { candidate ->
                val host = extractHost(candidate.originalUrl)
                candidate.id !in snap.activeIds &&
                    (snap.notBeforeSnapshot[candidate.id] ?: 0L) <= now &&
                    (host == null || (snap.hostNotBeforeSnapshot[host] ?: 0L) <= now)
            }

            if (queuedCandidates.isEmpty()) {
                if (snap.trackedCount == 0) {
                    // Optional single smart auto-recovery pass for transient failures
                    val recoveredCount = maybeQueueTransientAutoRecovery(
                        activeSettings = activeSettings,
                        state = state,
                        stateMutex = stateMutex
                    )
                    if (recoveredCount > 0) {
                        continue
                    }
                    return
                }
                emitTelemetryAndNotification(state, stateMutex, telemetryMutex, userGapMs, activeSettings, powerProfile)
                withTimeoutOrNull(powerProfile.idleSleepCapMs.coerceAtMost(2_500L)) { submitterWake.receive() }
                continue
            }

            val waitTargetMs = when {
                snap.trackedCount >= snap.effectiveCeiling -> now + powerProfile.idleSleepCapMs.coerceAtMost(2_200L)
                snap.nextAllowedMs > now -> snap.nextAllowedMs
                readyCandidates.isEmpty() -> {
                    val earliestItemRetry = queuedCandidates
                        .filter { it.id !in snap.activeIds }
                        .mapNotNull { snap.notBeforeSnapshot[it.id] }
                        .filter { it > now }
                        .minOrNull()
                    val earliestHostRetry = queuedCandidates
                        .filter { it.id !in snap.activeIds }
                        .mapNotNull { extractHost(it.originalUrl)?.let { h -> snap.hostNotBeforeSnapshot[h] } }
                        .filter { it > now }
                        .minOrNull()
                    listOfNotNull(earliestItemRetry, earliestHostRetry).minOrNull() ?: (now + 900L)
                }
                else -> 0L
            }

            if (waitTargetMs > now) {
                emitTelemetryAndNotification(state, stateMutex, telemetryMutex, userGapMs, activeSettings, powerProfile)
                val sleepMs = (waitTargetMs - now).coerceIn(100L, powerProfile.idleSleepCapMs)
                withTimeoutOrNull(sleepMs) { submitterWake.receive() }
                continue
            }

            // Hybrid CDX + SPN2 Engine: pre-check candidates against Wayback CDX so already-archived
            // URLs complete in milliseconds without spending SPN2 slots or daily capture quota!
            var filteredReady = readyCandidates
            if (activeSettings.engineMode == ArchivingEngineMode.HYBRID_CDX_SPN2 &&
                !activeSettings.captureScreenshot &&
                now >= stateMutex.withLock { state.cdxBackoffUntilMs }
            ) {
                filteredReady = runHybridCdxPreFilter(
                    candidates = readyCandidates,
                    state = state,
                    stateMutex = stateMutex
                )
                if (filteredReady.isEmpty()) {
                    emitTelemetryAndNotification(state, stateMutex, telemetryMutex, userGapMs, activeSettings, powerProfile)
                    continue
                }
            }

            // Parallel Burst Slot-Filler + Domain-Interleaving Scheduler:
            // Picks distinct hosts across the parallel burst so origin WAFs/429s never choke throughput.
            val roomLeft = (snap.effectiveCeiling - snap.trackedCount).coerceAtLeast(1)
            val burstLimit = stateMutex.withLock {
                val avail = state.serverAvailableSlots
                when {
                    activeSettings.captureOutlinks -> 1
                    activeSettings.engineMode == ArchivingEngineMode.STEALTH_SAFE -> 1
                    state.consecutiveRateLimits > 0 || state.consecutiveSlotWaits > 0 -> 1
                    activeSettings.cooldownSeconds == 0 -> {
                        val slotCap = if (avail != null && avail > 0) avail else powerProfile.maxBurstCap
                        minOf(powerProfile.maxBurstCap, roomLeft, slotCap).coerceAtLeast(1)
                    }
                    activeSettings.smartAutoPace && avail != null && avail >= 2 -> {
                        minOf(min(2, powerProfile.maxBurstCap), roomLeft, avail).coerceAtLeast(1)
                    }
                    else -> 1
                }
            }

            val selectedCandidates = if (activeSettings.domainInterleaving && burstLimit > 1) {
                pickDomainInterleavedBatch(filteredReady, burstLimit)
            } else {
                filteredReady.take(burstLimit)
            }
            val existingMap = repository.getByIds(selectedCandidates.map { it.id })
            val dispatchBatch = selectedCandidates.filter { it.id in existingMap }
            if (dispatchBatch.isEmpty()) continue

            dispatchBatch.forEach { repository.markSubmitting(it.id) }
            stateMutex.withLock {
                state.isSubmittingNow = true
                state.latestSubmittedUrl = dispatchBatch.last().originalUrl
            }
            emitTelemetryAndNotification(state, stateMutex, telemetryMutex, userGapMs, activeSettings, powerProfile)

            val creds = credentialsStore.current()
            val resultsWithCandidates = if (dispatchBatch.size == 1) {
                val single = dispatchBatch.first()
                listOf(
                    single to apiClient.submitUrl(
                        url = single.originalUrl,
                        credentials = creds,
                        captureOutlinks = activeSettings.captureOutlinks,
                        skipFirstArchive = activeSettings.skipFirstArchive,
                        skipRecentlyArchived = activeSettings.skipRecentlyArchived,
                        captureScreenshot = activeSettings.captureScreenshot,
                        delayWbAvailability = activeSettings.delayWbAvailability,
                        captureErrorPages = activeSettings.captureErrorPages
                    )
                )
            } else {
                coroutineScope {
                    dispatchBatch.map { item ->
                        async {
                            item to apiClient.submitUrl(
                                url = item.originalUrl,
                                credentials = creds,
                                captureOutlinks = activeSettings.captureOutlinks,
                                skipFirstArchive = activeSettings.skipFirstArchive,
                                skipRecentlyArchived = activeSettings.skipRecentlyArchived,
                                captureScreenshot = activeSettings.captureScreenshot,
                                delayWbAvailability = activeSettings.delayWbAvailability,
                                captureErrorPages = activeSettings.captureErrorPages
                            )
                        }
                    }.awaitAll()
                }
            }

            val afterSubmitMs = System.currentTimeMillis()
            stateMutex.withLock {
                state.isSubmittingNow = false
                state.lastSubmitAtMs = afterSubmitMs
            }

            val burstHasRateLimit = resultsWithCandidates.any { it.second is Spn2SubmitResult.RateLimited }
            val burstHasSlotLimit = resultsWithCandidates.any { it.second is Spn2SubmitResult.SessionLimitReached }

            for ((candidate, submitResult) in resultsWithCandidates) {
                handleSubmitOutcome(
                    state = state,
                    stateMutex = stateMutex,
                    stopResult = stopResult,
                    updaterWake = updaterWake,
                    candidate = candidate,
                    submitResult = submitResult,
                    afterSubmitMs = afterSubmitMs,
                    activeSettings = activeSettings,
                    userGapMs = userGapMs,
                    minAllowedGapMs = minAllowedGapMs,
                    effectiveGapMs = snap.effectiveGapMs,
                    burstHasRateLimit = burstHasRateLimit,
                    burstHasSlotLimit = burstHasSlotLimit
                )
            }

            emitTelemetryAndNotification(state, stateMutex, telemetryMutex, userGapMs, activeSettings, powerProfile)
        }
    }

    private suspend fun handleSubmitOutcome(
        state: PipelineState,
        stateMutex: Mutex,
        stopResult: AtomicReference<Result?>,
        updaterWake: Channel<Unit>,
        candidate: ArchiveItemEntity,
        submitResult: Spn2SubmitResult,
        afterSubmitMs: Long,
        activeSettings: BatchSettings,
        userGapMs: Long,
        minAllowedGapMs: Long,
        effectiveGapMs: Long,
        burstHasRateLimit: Boolean,
        burstHasSlotLimit: Boolean
    ) {
        val repository = container.archiveRepository
        val apiClient = container.spn2ApiClient
        val settingsStore = container.settingsStore

        when (submitResult) {
            is Spn2SubmitResult.Accepted -> {
                stateMutex.withLock {
                    if (!burstHasRateLimit) {
                        state.consecutiveRateLimits = 0
                        state.consecutiveCleanSubmits++
                        // Rapidly recover back to full speed after any brief 429 cooldown
                        if (state.consecutiveCleanSubmits >= CLEAN_SUBMITS_FOR_SPEEDUP) {
                            state.consecutiveCleanSubmits = 0
                            if (state.learnedMinGapMs > minAllowedGapMs) {
                                state.learnedMinGapMs = (state.learnedMinGapMs - 600L)
                                    .coerceAtLeast(minAllowedGapMs)
                            }
                        }
                    }
                    if (!burstHasSlotLimit) {
                        state.consecutiveSlotWaits = 0
                    }
                    state.serverAvailableSlots = state.serverAvailableSlots?.let { (it - 1).coerceAtLeast(0) }

                    val nextGapMs = if (activeSettings.smartAutoPace) {
                        maxOf(userGapMs, state.learnedMinGapMs)
                    } else {
                        userGapMs
                    }
                    state.nextAllowedSubmitAtMs = maxOf(state.nextAllowedSubmitAtMs, afterSubmitMs + nextGapMs)
                }

                if (repository.exists(candidate.id)) {
                    if (isStopped || settingsStore.current().isPaused) {
                        repository.saveJobIdQueued(candidate.id, submitResult.jobId)
                    } else {
                        repository.markProcessing(candidate.id, submitResult.jobId)
                        stateMutex.withLock {
                            state.trackedJobs.add(
                                TrackedJob(
                                    itemId = candidate.id,
                                    originalUrl = candidate.originalUrl,
                                    jobId = submitResult.jobId,
                                    startedAtMs = afterSubmitMs,
                                    nextPollAtMs = afterSubmitMs + INITIAL_POLL_DELAY_MS
                                )
                            )
                        }
                        updaterWake.trySend(Unit)
                    }
                }
            }

            is Spn2SubmitResult.AlreadyCapturedRecently -> {
                stateMutex.withLock {
                    if (!burstHasRateLimit) state.consecutiveRateLimits = 0
                    if (!burstHasSlotLimit) state.consecutiveSlotWaits = 0
                    state.retryAttemptsByItem.remove(candidate.id)
                    state.itemNotBeforeMs.remove(candidate.id)
                    state.nextAllowedSubmitAtMs = maxOf(
                        state.nextAllowedSubmitAtMs,
                        afterSubmitMs + min(userGapMs, 600L)
                    )
                }
                val minMs = afterSubmitMs - RECENT_SNAPSHOT_WINDOW_MS
                val existing = apiClient.checkRecentWaybackSnapshot(candidate.originalUrl, minMs)
                if (repository.exists(candidate.id)) {
                    if (existing != null) {
                        repository.markArchived(candidate.id, existing.snapshotUrl, existing.timestamp)
                    } else {
                        repository.markArchived(
                            id = candidate.id,
                            snapshotUrl = "https://web.archive.org/web/${candidate.originalUrl}",
                            timestamp = ""
                        )
                    }
                    stateMutex.withLock { recordCompletion(state.completedTimestampsMs) }
                }
            }

            // Server slots momentarily full — NOT a rate limit!
            // Keep full speed, wait just 2–2.5s, and wake as soon as a server slot frees up!
            is Spn2SubmitResult.SessionLimitReached -> {
                if (repository.exists(candidate.id)) {
                    repository.resetItemToQueued(candidate.id)
                }
                stateMutex.withLock {
                    state.consecutiveSlotWaits++
                    state.serverAvailableSlots = 0
                    state.lastSlotCheckAtMs = 0L // Ask updater to refresh live free slots ASAP
                    val briskWaitMs = min(2_000L + (state.consecutiveSlotWaits - 1) * 500L, MAX_SLOT_WAIT_MS)
                    state.nextAllowedSubmitAtMs = maxOf(state.nextAllowedSubmitAtMs, afterSubmitMs + briskWaitMs)
                }
                updaterWake.trySend(Unit)
            }

            // True HTTP 429 rate limit: never fail the link — put straight back to QUEUED
            // and apply crisp adaptive cooldown before resuming!
            is Spn2SubmitResult.RateLimited -> {
                if (repository.exists(candidate.id)) {
                    repository.resetItemToQueued(candidate.id)
                }
                stateMutex.withLock {
                    state.consecutiveRateLimits++
                    state.consecutiveCleanSubmits = 0
                    state.learnedMinGapMs = ((maxOf(state.learnedMinGapMs, effectiveGapMs) * 1.35).toLong() + 400L)
                        .coerceIn(SMART_RATE_LIMIT_FLOOR_MS, SMART_MAX_LEARNED_GAP_MS)
                    val backoffSec = if (submitResult.retryAfterSeconds != null && submitResult.retryAfterSeconds > 0) {
                        submitResult.retryAfterSeconds.coerceIn(4, MAX_BACKOFF_SECONDS)
                    } else {
                        min(7 * state.consecutiveRateLimits, 30)
                    }
                    state.nextAllowedSubmitAtMs = maxOf(
                        state.nextAllowedSubmitAtMs,
                        afterSubmitMs + backoffSec * 1_000L
                    )
                }
            }

            is Spn2SubmitResult.DailyLimitReached -> {
                if (repository.exists(candidate.id)) repository.resetItemToQueued(candidate.id)
                settingsStore.setPaused(true)
                stopResult.compareAndSet(
                    null,
                    Result.failure(
                        Data.Builder().putString(KEY_ERROR_MESSAGE, submitResult.message).build()
                    )
                )
            }

            is Spn2SubmitResult.AuthError -> {
                if (repository.exists(candidate.id)) repository.resetItemToQueued(candidate.id)
                settingsStore.setPaused(true)
                stopResult.compareAndSet(
                    null,
                    Result.failure(
                        Data.Builder().putString(KEY_ERROR_MESSAGE, submitResult.message).build()
                    )
                )
            }

            is Spn2SubmitResult.TransientFailure -> {
                if (!hasValidatedInternet()) {
                    if (repository.exists(candidate.id)) repository.resetItemToQueued(candidate.id)
                    stopResult.compareAndSet(null, Result.retry())
                    return
                }
                stateMutex.withLock {
                    state.nextAllowedSubmitAtMs = maxOf(state.nextAllowedSubmitAtMs, afterSubmitMs + 1_500L)
                    if (activeSettings.domainInterleaving) {
                        extractHost(candidate.originalUrl)?.let { host ->
                            state.hostNotBeforeMs[host] = afterSubmitMs + HOST_ERROR_COOLDOWN_MS
                        }
                    }
                }
                scheduleItemRetryOrFail(
                    itemId = candidate.id,
                    reason = submitResult.message,
                    state = state,
                    stateMutex = stateMutex
                )
            }

            // Permanent failure (anti-archiving blocker, robots.txt, blocked host, 403/404).
            is Spn2SubmitResult.PermanentFailure -> {
                stateMutex.withLock {
                    state.retryAttemptsByItem.remove(candidate.id)
                    state.itemNotBeforeMs.remove(candidate.id)
                    state.nextAllowedSubmitAtMs = maxOf(
                        state.nextAllowedSubmitAtMs,
                        afterSubmitMs + min(userGapMs, 500L)
                    )
                }
                if (repository.exists(candidate.id)) {
                    repository.markFailed(candidate.id, submitResult.message)
                }
            }
        }
    }

    /**
     * Independent background status + live slot updater lane:
     * - Refreshes live SPN2 free slot count asynchronously (~every 5s, or immediately when
     *   slots were full) and wakes the submitter the instant a slot frees up!
     * - Batches status checks (25 jobs per POST /save/status request) so completed links
     *   update quickly into ARCHIVED or FAILED.
     */
    private suspend fun runStatusUpdaterLoop(
        state: PipelineState,
        stateMutex: Mutex,
        telemetryMutex: Mutex,
        stopResult: AtomicReference<Result?>,
        submitterDone: AtomicBoolean,
        updaterWake: Channel<Unit>,
        submitterWake: Channel<Unit>
    ) {
        val repository = container.archiveRepository
        val apiClient = container.spn2ApiClient
        val credentialsStore = container.credentialsStore
        val settingsStore = container.settingsStore

        while (!isStopped && stopResult.get() == null) {
            val activeSettings = settingsStore.current()
            if (activeSettings.isPaused) return

            if (pruneDeletedTrackedJobs(state, stateMutex)) {
                submitterWake.trySend(Unit)
            }

            if (!hasInternetCapability()) {
                stopResult.compareAndSet(null, Result.retry())
                return
            }

            val powerProfile = resolvePowerProfile(activeSettings)

            // 1. Background live free-slot refresh (non-blocking & battery-adaptive!)
            val nowForSlots = System.currentTimeMillis()
            val (needsSlotRefresh, trackedCountNow) = stateMutex.withLock {
                val interval = if (state.consecutiveSlotWaits > 0 || (state.serverAvailableSlots ?: 1) <= 0) {
                    powerProfile.slotProbeFastMs
                } else {
                    powerProfile.slotProbeSteadyMs
                }
                val stale = (nowForSlots - state.lastSlotCheckAtMs) >= interval
                Pair(stale, state.trackedJobs.size)
            }
            if (needsSlotRefresh && (!submitterDone.get() || trackedCountNow > 0)) {
                val slotStatus = apiClient.getUserSlotStatus(credentialsStore.current())
                val checkedAt = System.currentTimeMillis()
                if (slotStatus != null) {
                    if (slotStatus.dailyCaptures != null &&
                        slotStatus.dailyCapturesLimit != null &&
                        slotStatus.dailyCapturesLimit > 0 &&
                        slotStatus.dailyCaptures >= slotStatus.dailyCapturesLimit
                    ) {
                        settingsStore.setPaused(true)
                        stopResult.compareAndSet(
                            null,
                            Result.failure(
                                Data.Builder()
                                    .putString(
                                        KEY_ERROR_MESSAGE,
                                        "Archive.org daily capture limit reached. Try again after quota resets."
                                    )
                                    .build()
                            )
                        )
                        return
                    }
                    val wokeSubmitter = stateMutex.withLock {
                        state.lastSlotCheckAtMs = checkedAt
                        val avail = slotStatus.available
                        state.serverAvailableSlots = avail
                        if (avail != null && avail > 0 && state.consecutiveSlotWaits > 0) {
                            state.consecutiveSlotWaits = 0
                            // Free slot confirmed right now! Clear slot-wait timer immediately.
                            if (state.consecutiveRateLimits == 0) {
                                state.nextAllowedSubmitAtMs = min(state.nextAllowedSubmitAtMs, checkedAt)
                            }
                            true
                        } else {
                            avail != null && avail > 0
                        }
                    }
                    if (wokeSubmitter) {
                        submitterWake.trySend(Unit)
                    }
                } else {
                    stateMutex.withLock { state.lastSlotCheckAtMs = checkedAt }
                }
            }

            val trackedSnapshot = stateMutex.withLock { state.trackedJobs.toList() }
            if (trackedSnapshot.isEmpty()) {
                if (submitterDone.get()) {
                    val queuedLeft = repository.countByStatus(ArchiveStatus.QUEUED)
                    if (queuedLeft == 0) return
                }
                withTimeoutOrNull(1_200L) { updaterWake.receive() }
                continue
            }

            val captureOutlinks = activeSettings.captureOutlinks
            val maxPollDurationMs = if (captureOutlinks) MAX_POLL_DURATION_OUTLINKS_MS else MAX_POLL_DURATION_MS
            val midFlightRecoveryMs = if (captureOutlinks) MID_FLIGHT_RECOVERY_OUTLINKS_MS else MID_FLIGHT_RECOVERY_MS
            val pollNow = System.currentTimeMillis()
            var freedAnyJob = false

            // 2. Final recovery + timeout cleanup for jobs exceeding max duration
            val timedOut = trackedSnapshot.filter { pollNow - it.startedAtMs >= maxPollDurationMs }
            for (job in timedOut) {
                if (isStopped || stopResult.get() != null) return
                val recovered = apiClient.checkRecentWaybackSnapshot(
                    url = job.originalUrl,
                    minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
                )
                removeTrackedJob(state, stateMutex, job.jobId)
                freedAnyJob = true
                if (recovered != null) {
                    clearItemRetryTracking(state, stateMutex, job.itemId)
                    if (repository.exists(job.itemId)) {
                        repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
                    }
                    stateMutex.withLock { recordCompletion(state.completedTimestampsMs) }
                } else {
                    val timeoutLabel = if (captureOutlinks) "3.5 min" else "2 min"
                    scheduleItemRetryOrFail(
                        itemId = job.itemId,
                        reason = "Wayback did not finish within $timeoutLabel (${job.jobId})",
                        state = state,
                        stateMutex = stateMutex
                    )
                }
            }

            // 3. Mid-flight Wayback Availability recovery (45s): detect snapshots already saved on Wayback
            val slowJobs = stateMutex.withLock {
                state.trackedJobs.filter {
                    !it.checkedMidFlightRecovery && (pollNow - it.startedAtMs) >= midFlightRecoveryMs
                }.also { list -> list.forEach { it.checkedMidFlightRecovery = true } }
            }
            for (job in slowJobs) {
                if (isStopped || stopResult.get() != null) return
                val recovered = apiClient.checkRecentWaybackSnapshot(
                    url = job.originalUrl,
                    minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
                )
                if (recovered != null) {
                    removeTrackedJob(state, stateMutex, job.jobId)
                    clearItemRetryTracking(state, stateMutex, job.itemId)
                    freedAnyJob = true
                    if (repository.exists(job.itemId)) {
                        repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
                    }
                    stateMutex.withLock { recordCompletion(state.completedTimestampsMs) }
                }
            }

            // 4. Batch-poll all due jobs in 1 HTTP call (chunks of 25)
            val dueJobs = stateMutex.withLock {
                val nowCheck = System.currentTimeMillis()
                val hasDue = state.trackedJobs.any { nowCheck >= it.nextPollAtMs }
                if (hasDue) {
                    state.trackedJobs.filter { nowCheck + POLL_COALESCE_WINDOW_MS >= it.nextPollAtMs }
                } else {
                    emptyList()
                }
            }

            if (dueJobs.isNotEmpty() && !isStopped && stopResult.get() == null) {
                val creds = credentialsStore.current()
                val userGapMs = activeSettings.cooldownSeconds * 1_000L
                val effectiveGapMs = stateMutex.withLock { maxOf(userGapMs, state.learnedMinGapMs) }

                for (chunk in dueJobs.chunked(POLL_BATCH_CHUNK_SIZE)) {
                    if (isStopped || stopResult.get() != null) return
                    val jobMap = LinkedHashMap<String, String>(chunk.size)
                    chunk.forEach { jobMap[it.jobId] = it.originalUrl }

                    val batchResults = apiClient.pollJobStatusesBatch(
                        jobIdsToOriginalUrl = jobMap,
                        credentials = creds
                    )

                    val allTransient = batchResults.values.isNotEmpty() &&
                        batchResults.values.all { it is Spn2PollResult.TransientFailure }
                    if (allTransient && !hasValidatedInternet()) {
                        stopResult.compareAndSet(null, Result.retry())
                        return
                    }

                    val completedNowMs = System.currentTimeMillis()
                    for (job in chunk) {
                        if (isStopped || stopResult.get() != null) return
                        val pollResult = batchResults[job.jobId]
                            ?: Spn2PollResult.TransientFailure("SPN2 status omitted job ${job.jobId}")
                        val removed = applyPollOutcome(
                            state = state,
                            stateMutex = stateMutex,
                            job = job,
                            pollResult = pollResult,
                            completedNowMs = completedNowMs,
                            effectiveGapMs = effectiveGapMs,
                            powerProfile = powerProfile
                        )
                        if (removed) freedAnyJob = true
                    }
                }
            }

            if (freedAnyJob) {
                submitterWake.trySend(Unit)
            }

            emitTelemetryAndNotification(
                state = state,
                stateMutex = stateMutex,
                telemetryMutex = telemetryMutex,
                userGapMs = activeSettings.cooldownSeconds * 1_000L,
                activeSettings = activeSettings,
                powerProfile = powerProfile
            )

            val nextPollAt = stateMutex.withLock {
                state.trackedJobs.minOfOrNull { it.nextPollAtMs }
            }
            val sleepMs = if (nextPollAt != null) {
                (nextPollAt - System.currentTimeMillis()).coerceIn(300L, powerProfile.pollSteadyMs)
            } else {
                powerProfile.idleSleepCapMs.coerceAtMost(2_500L)
            }
            withTimeoutOrNull(sleepMs) { updaterWake.receive() }
        }
    }

    private suspend fun applyPollOutcome(
        state: PipelineState,
        stateMutex: Mutex,
        job: TrackedJob,
        pollResult: Spn2PollResult,
        completedNowMs: Long,
        effectiveGapMs: Long,
        powerProfile: PowerProfile
    ): Boolean {
        val repository = container.archiveRepository

        return when (pollResult) {
            is Spn2PollResult.Pending -> {
                stateMutex.withLock {
                    job.consecutiveTransientErrors = 0
                    job.pollRateLimits = 0
                    job.embedsCaptured = pollResult.embedsCount + pollResult.outlinksCount
                    val elapsed = completedNowMs - job.startedAtMs
                    val interval = if (elapsed < FAST_POLL_WINDOW_MS) {
                        powerProfile.pollFastMs
                    } else {
                        powerProfile.pollSteadyMs
                    }
                    job.nextPollAtMs = completedNowMs + interval
                }
                false
            }

            is Spn2PollResult.Success -> {
                removeTrackedJob(state, stateMutex, job.jobId)
                clearItemRetryTracking(state, stateMutex, job.itemId)
                if (repository.exists(job.itemId)) {
                    repository.markArchived(
                        id = job.itemId,
                        snapshotUrl = pollResult.snapshotUrl,
                        timestamp = pollResult.timestamp,
                        screenshotUrl = pollResult.screenshotUrl
                    )
                }
                stateMutex.withLock {
                    recordCompletion(state.completedTimestampsMs)
                    state.consecutiveRateLimits = 0
                    state.consecutiveSlotWaits = 0
                    // Request a fresh server slot probe instead of inflating slots without bound
                    if ((state.serverAvailableSlots ?: 0) <= 0) {
                        state.lastSlotCheckAtMs = 0L
                    }
                }
                true
            }

            is Spn2PollResult.RateLimited -> {
                stateMutex.withLock {
                    job.pollRateLimits++
                    val backoffSec = min(
                        (pollResult.retryAfterSeconds ?: 6) *
                            2.0.pow((job.pollRateLimits - 1).coerceAtMost(2)).toInt(),
                        30
                    )
                    job.nextPollAtMs = completedNowMs + backoffSec * 1_000L
                    state.learnedMinGapMs = ((maxOf(state.learnedMinGapMs, effectiveGapMs) * 1.15).toLong() + 200L)
                        .coerceIn(SMART_RATE_LIMIT_FLOOR_MS, SMART_MAX_LEARNED_GAP_MS)
                }
                false
            }

            is Spn2PollResult.TransientFailure -> {
                val shouldRecover = stateMutex.withLock {
                    job.consecutiveTransientErrors++
                    if (job.consecutiveTransientErrors >= MAX_CONSECUTIVE_POLL_TRANSIENT) {
                        true
                    } else {
                        job.nextPollAtMs = completedNowMs + TRANSIENT_POLL_RETRY_DELAY_MS
                        false
                    }
                }
                if (shouldRecover) {
                    recoverOrScheduleRetry(state, stateMutex, job, pollResult.message)
                    true
                } else {
                    false
                }
            }

            is Spn2PollResult.RetryableJobError -> {
                recoverOrScheduleRetry(state, stateMutex, job, pollResult.message)
                true
            }

            is Spn2PollResult.PermanentError -> {
                removeTrackedJob(state, stateMutex, job.jobId)
                clearItemRetryTracking(state, stateMutex, job.itemId)
                if (repository.exists(job.itemId)) {
                    repository.markFailed(job.itemId, pollResult.message)
                }
                true
            }
        }
    }

    private suspend fun recoverOrScheduleRetry(
        state: PipelineState,
        stateMutex: Mutex,
        job: TrackedJob,
        reason: String
    ) {
        val repository = container.archiveRepository
        val recovered = container.spn2ApiClient.checkRecentWaybackSnapshot(
            url = job.originalUrl,
            minTimestampUtcMs = job.startedAtMs - SNAPSHOT_CLOCK_SKEW_MS
        )
        removeTrackedJob(state, stateMutex, job.jobId)
        if (recovered != null) {
            clearItemRetryTracking(state, stateMutex, job.itemId)
            if (repository.exists(job.itemId)) {
                repository.markArchived(job.itemId, recovered.snapshotUrl, recovered.timestamp)
            }
            stateMutex.withLock { recordCompletion(state.completedTimestampsMs) }
        } else {
            scheduleItemRetryOrFail(
                itemId = job.itemId,
                reason = reason,
                state = state,
                stateMutex = stateMutex
            )
        }
    }

    private suspend fun removeTrackedJob(state: PipelineState, stateMutex: Mutex, jobId: String) {
        stateMutex.withLock {
            state.trackedJobs.removeAll { it.jobId == jobId }
        }
    }

    private suspend fun clearItemRetryTracking(state: PipelineState, stateMutex: Mutex, itemId: Long) {
        stateMutex.withLock {
            state.retryAttemptsByItem.remove(itemId)
            state.itemNotBeforeMs.remove(itemId)
        }
    }

    private fun computeTrackedCeiling(settings: BatchSettings): Int {
        if (settings.captureOutlinks) {
            return min(settings.maxConcurrency, MAX_OUTLINKS_TRACKED).coerceAtLeast(1)
        }
        return if (settings.smartAutoPace) {
            maxOf(settings.maxConcurrency, SMART_TRACKED_CEILING).coerceAtMost(HARD_MAX_TRACKED)
        } else {
            settings.maxConcurrency.coerceIn(BatchSettings.MIN_CONCURRENCY, BatchSettings.MAX_CONCURRENCY)
        }
    }

    private suspend fun restoreResumableJobs(
        state: PipelineState,
        stateMutex: Mutex,
        initialCap: Int
    ) {
        val repository = container.archiveRepository
        val initialQueued = repository.getQueuedBatch(limit = initialCap.coerceAtLeast(20))
        val bootNow = System.currentTimeMillis()
        for (candidate in initialQueued) {
            val currentSize = stateMutex.withLock { state.trackedJobs.size }
            if (currentSize >= initialCap) break
            val existingJobId = candidate.jobId?.takeIf { it.isNotBlank() } ?: continue
            val ageMs = bootNow - candidate.updatedAt
            if (ageMs in 0L..RESUMABLE_JOB_MAX_AGE_MS) {
                repository.markResumedProcessing(candidate.id, existingJobId)
                stateMutex.withLock {
                    state.trackedJobs.add(
                        TrackedJob(
                            itemId = candidate.id,
                            originalUrl = candidate.originalUrl,
                            jobId = existingJobId,
                            startedAtMs = candidate.updatedAt,
                            nextPollAtMs = bootNow + 1_000L
                        )
                    )
                }
            }
        }
    }

    private suspend fun preserveTrackedJobs(state: PipelineState, stateMutex: Mutex) {
        val repository = container.archiveRepository
        val jobs = stateMutex.withLock { state.trackedJobs.toList() }
        for (job in jobs) {
            if (repository.exists(job.itemId)) {
                repository.preserveJobAndRequeue(job.itemId)
            }
        }
    }

    private suspend fun pruneDeletedTrackedJobs(state: PipelineState, stateMutex: Mutex): Boolean {
        val repository = container.archiveRepository
        val snapshot = stateMutex.withLock { state.trackedJobs.toList() }
        if (snapshot.isEmpty()) return false
        val toRemove = mutableListOf<TrackedJob>()
        val terminalIds = mutableListOf<Long>()

        // Single batch SQLite query instead of N individual queries per loop tick
        val dbItems = repository.getByIds(snapshot.map { it.itemId })

        for (job in snapshot) {
            val dbItem = dbItems[job.itemId]
            val stillTrackingSameJob = dbItem != null &&
                dbItem.status == ArchiveStatus.PROCESSING &&
                dbItem.jobId == job.jobId
            if (!stillTrackingSameJob) {
                toRemove.add(job)
                if (dbItem == null || dbItem.status == ArchiveStatus.ARCHIVED || dbItem.status == ArchiveStatus.FAILED) {
                    terminalIds.add(job.itemId)
                }
            }
        }

        if (toRemove.isNotEmpty()) {
            stateMutex.withLock {
                val removeJobIds = toRemove.mapTo(HashSet()) { it.jobId }
                state.trackedJobs.removeAll { it.jobId in removeJobIds }
                terminalIds.forEach { id ->
                    state.retryAttemptsByItem.remove(id)
                    state.itemNotBeforeMs.remove(id)
                }
            }
            return true
        }
        return false
    }

    private suspend fun handlePausedExit(state: PipelineState, stateMutex: Mutex): Result {
        val repository = container.archiveRepository
        preserveTrackedJobs(state, stateMutex)
        val doneNow = repository.countByStatus(ArchiveStatus.ARCHIVED) +
            repository.countByStatus(ArchiveStatus.FAILED)
        val learnedGap = stateMutex.withLock { state.learnedMinGapMs }
        emitProgress(
            phase = PHASE_PAUSED,
            currentUrl = "",
            currentIndex = 0,
            activeJobCount = 0,
            availableSlots = -1,
            completed = doneNow,
            total = repository.countAll(),
            cooldownUntilMs = 0L,
            processingStartedMs = 0L,
            embedsCaptured = 0,
            urlsPerMinute = 0f,
            effectivePaceMs = learnedGap,
            statusDetail = "Batch paused"
        )
        return Result.success()
    }

    private suspend fun emitTelemetryAndNotification(
        state: PipelineState,
        stateMutex: Mutex,
        telemetryMutex: Mutex,
        userGapMs: Long,
        activeSettings: BatchSettings,
        powerProfile: PowerProfile
    ) {
        telemetryMutex.withLock {
            val repository = container.archiveRepository
            val totalCount = repository.countAll()
            val completedCount = repository.countByStatus(ArchiveStatus.ARCHIVED) +
                repository.countByStatus(ArchiveStatus.FAILED)
            val currentIndex = (completedCount + 1).coerceAtMost(totalCount.coerceAtLeast(1))
            val now = System.currentTimeMillis()

            val snap = stateMutex.withLock {
                val liveRate = calculateUrlsPerMinute(state.completedTimestampsMs, state.batchStartedMs, now)
                if (now - state.lastSparklineSampleMs >= SPARKLINE_SAMPLE_INTERVAL_MS || state.throughputHistory.isEmpty()) {
                    state.lastSparklineSampleMs = now
                    state.throughputHistory.addLast(liveRate)
                    while (state.throughputHistory.size > MAX_SPARKLINE_SAMPLES) {
                        state.throughputHistory.removeFirst()
                    }
                }
                val primaryJob = state.trackedJobs.minByOrNull { it.startedAtMs }
                TelemetrySnapshot(
                    trackedCount = state.trackedJobs.size,
                    availableSlots = state.serverAvailableSlots ?: -1,
                    primaryJobUrl = primaryJob?.originalUrl ?: state.latestSubmittedUrl,
                    primaryJobId = primaryJob?.jobId,
                    primaryStartedAtMs = primaryJob?.startedAtMs ?: 0L,
                    totalEmbeds = state.trackedJobs.sumOf { it.embedsCaptured },
                    liveRate = liveRate,
                    throughputSamples = state.throughputHistory.toFloatArray(),
                    currentPaceMs = maxOf(userGapMs, state.learnedMinGapMs),
                    consecutiveRateLimits = state.consecutiveRateLimits,
                    consecutiveSlotWaits = state.consecutiveSlotWaits,
                    nextAllowedSubmitAtMs = state.nextAllowedSubmitAtMs,
                    isSubmittingNow = state.isSubmittingNow,
                    cdxSkippedCount = state.cdxSkippedCount
                )
            }

            val ecoTag = if (powerProfile.isEcoActive) " · Eco" else ""
            val (phase, cooldownUntil, statusDetail, subtitle) = when {
                snap.consecutiveRateLimits > 0 && snap.nextAllowedSubmitAtMs > now -> {
                    val sec = ((snap.nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                    Quad(
                        PHASE_RATE_LIMITED,
                        snap.nextAllowedSubmitAtMs,
                        "Rate limited · resuming in ${sec}s",
                        "HTTP 429 cooldown · ${sec}s"
                    )
                }
                snap.consecutiveSlotWaits > 0 && snap.nextAllowedSubmitAtMs > now -> {
                    val sec = ((snap.nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                    val updating = if (snap.trackedCount > 0) " · ${snap.trackedCount} updating" else ""
                    Quad(
                        PHASE_WAITING_SLOT,
                        snap.nextAllowedSubmitAtMs,
                        "Slots busy · checking in ${sec}s$updating",
                        "Waiting for open SPN2 slot (${sec}s)$ecoTag"
                    )
                }
                snap.isSubmittingNow -> {
                    val trackedNote = if (snap.trackedCount > 0) " · ${snap.trackedCount} updating" else ""
                    Quad(
                        PHASE_SUBMITTING,
                        0L,
                        "Submitting #$currentIndex/$totalCount$trackedNote",
                        "${activeSettings.engineMode.shortLabel}$ecoTag · ${shortHostPath(snap.primaryJobUrl)}"
                    )
                }
                snap.trackedCount > 0 -> {
                    Quad(
                        PHASE_PROCESSING,
                        if (snap.nextAllowedSubmitAtMs > now) snap.nextAllowedSubmitAtMs else 0L,
                        "${snap.trackedCount} submitted · updating",
                        "${activeSettings.engineMode.shortLabel}$ecoTag · ${snap.trackedCount} updating · #$currentIndex/$totalCount"
                    )
                }
                snap.nextAllowedSubmitAtMs > now -> {
                    val sec = ((snap.nextAllowedSubmitAtMs - now + 500L) / 1_000L).coerceAtLeast(1L)
                    Quad(
                        PHASE_COOLDOWN,
                        snap.nextAllowedSubmitAtMs,
                        "Next link in ${sec}s",
                        "${activeSettings.engineMode.shortLabel}$ecoTag · next in ${sec}s"
                    )
                }
                else -> {
                    Quad(
                        PHASE_SUBMITTING,
                        0L,
                        "Preparing #$currentIndex/$totalCount",
                        "${activeSettings.engineMode.shortLabel}$ecoTag · #$currentIndex of $totalCount"
                    )
                }
            }

            val progressSig = "$phase|$completedCount|$totalCount|${snap.trackedCount}|${snap.availableSlots}|${snap.primaryJobId}|${snap.currentPaceMs}|${snap.cdxSkippedCount}|${powerProfile.isEcoActive}"
            val shouldEmitProgress = stateMutex.withLock {
                if (progressSig != state.lastProgressSignature || (now - state.lastProgressTimeMs) >= powerProfile.progressMinRefreshMs) {
                    state.lastProgressSignature = progressSig
                    state.lastProgressTimeMs = now
                    true
                } else {
                    false
                }
            }

            if (shouldEmitProgress) {
                emitProgress(
                    phase = phase,
                    currentUrl = snap.primaryJobUrl,
                    currentIndex = currentIndex,
                    activeJobCount = snap.trackedCount,
                    availableSlots = snap.availableSlots,
                    completed = completedCount,
                    total = totalCount,
                    cooldownUntilMs = cooldownUntil,
                    processingStartedMs = snap.primaryStartedAtMs,
                    embedsCaptured = snap.totalEmbeds,
                    urlsPerMinute = snap.liveRate,
                    throughputSamples = snap.throughputSamples,
                    effectivePaceMs = snap.currentPaceMs,
                    engineModeId = activeSettings.engineMode.id,
                    ecoModeActive = powerProfile.isEcoActive,
                    cdxSkippedCount = snap.cdxSkippedCount,
                    statusDetail = statusDetail
                )
            }

            val notifSig = "$phase|$completedCount|$totalCount|${snap.trackedCount}|${snap.availableSlots}|${powerProfile.isEcoActive}"
            val shouldEmitNotif = stateMutex.withLock {
                if (notifSig != state.lastNotifSignature || (now - state.lastNotifTimeMs) >= powerProfile.notifMinRefreshMs) {
                    state.lastNotifSignature = notifSig
                    state.lastNotifTimeMs = now
                    true
                } else {
                    false
                }
            }

            if (shouldEmitNotif) {
                setForeground(
                    createForegroundInfo(
                        title = "Archiving $completedCount of $totalCount…",
                        subtitle = subtitle,
                        completed = completedCount,
                        total = totalCount,
                        indeterminate = totalCount <= 0
                    )
                )
            }
        }
    }

    private suspend fun finishBatchAndNotify(state: PipelineState, stateMutex: Mutex): Result {
        val repository = container.archiveRepository
        val finalTotal = repository.countAll()
        val finalArchived = repository.countByStatus(ArchiveStatus.ARCHIVED)
        val finalFailed = repository.countByStatus(ArchiveStatus.FAILED)
        val learnedGap = stateMutex.withLock { state.learnedMinGapMs }

        emitProgress(
            phase = PHASE_COMPLETED,
            currentUrl = "",
            currentIndex = finalTotal,
            activeJobCount = 0,
            availableSlots = -1,
            completed = finalArchived + finalFailed,
            total = finalTotal,
            cooldownUntilMs = 0L,
            processingStartedMs = 0L,
            embedsCaptured = 0,
            urlsPerMinute = 0f,
            effectivePaceMs = learnedGap,
            statusDetail = "Done · $finalArchived archived, $finalFailed failed"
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
        state: PipelineState,
        stateMutex: Mutex
    ) {
        val repository = container.archiveRepository
        if (!repository.exists(itemId)) {
            clearItemRetryTracking(state, stateMutex, itemId)
            return
        }
        val attemptsUsed = stateMutex.withLock {
            val next = (state.retryAttemptsByItem[itemId] ?: 0) + 1
            state.retryAttemptsByItem[itemId] = next
            next
        }

        if (attemptsUsed < MAX_ITEM_ATTEMPTS) {
            repository.resetItemToQueued(itemId)
            val delaySec = min(5 * attemptsUsed, 20)
            stateMutex.withLock {
                state.itemNotBeforeMs[itemId] = System.currentTimeMillis() + delaySec * 1_000L
            }
        } else {
            clearItemRetryTracking(state, stateMutex, itemId)
            repository.markFailed(itemId, reason)
        }
    }

    private fun resolvePowerProfile(settings: BatchSettings): PowerProfile {
        val powerManager = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isScreenOn = powerManager?.isInteractive ?: true
        val isOsPowerSave = powerManager?.isPowerSaveMode ?: false
        val isCharging = isDeviceCharging()

        val useEco = when (settings.powerMode) {
            BatteryPowerMode.MAX_PERFORMANCE -> false
            BatteryPowerMode.ULTRA_SAVER -> true
            BatteryPowerMode.ADAPTIVE_ECO -> (!isScreenOn && !isCharging) || isOsPowerSave
        }

        val maxBurst = when {
            settings.powerMode == BatteryPowerMode.ULTRA_SAVER -> 2
            useEco -> 2
            settings.engineMode == ArchivingEngineMode.TURBO_BURST -> MAX_PARALLEL_BURST_TURBO
            else -> MAX_PARALLEL_BURST
        }

        return if (useEco) {
            PowerProfile(
                isEcoActive = true,
                pollFastMs = ECO_FAST_POLL_INTERVAL_MS,
                pollSteadyMs = ECO_STEADY_POLL_INTERVAL_MS,
                slotProbeFastMs = ECO_FAST_SLOT_PROBE_MS,
                slotProbeSteadyMs = ECO_STEADY_SLOT_PROBE_MS,
                progressMinRefreshMs = ECO_PROGRESS_REFRESH_MS,
                notifMinRefreshMs = ECO_NOTIF_REFRESH_MS,
                idleSleepCapMs = ECO_IDLE_SLEEP_CAP_MS,
                maxBurstCap = maxBurst
            )
        } else {
            PowerProfile(
                isEcoActive = false,
                pollFastMs = FAST_POLL_INTERVAL_MS,
                pollSteadyMs = STEADY_POLL_INTERVAL_MS,
                slotProbeFastMs = FAST_SLOT_PROBE_INTERVAL_MS,
                slotProbeSteadyMs = STEADY_SLOT_PROBE_INTERVAL_MS,
                progressMinRefreshMs = MIN_PROGRESS_REFRESH_MS,
                notifMinRefreshMs = MIN_NOTIF_REFRESH_MS,
                idleSleepCapMs = 1_500L,
                maxBurstCap = maxBurst
            )
        }
    }

    private fun isDeviceCharging(): Boolean {
        val batteryIntent = runCatching {
            applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return false
        val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    /**
     * Picks up to [limit] candidates prioritizing distinct domains so parallel SPN2 bursts
     * never hammer a single origin host simultaneously (dramatically reducing origin WAF/429s).
     */
    private fun pickDomainInterleavedBatch(
        candidates: List<ArchiveItemEntity>,
        limit: Int
    ): List<ArchiveItemEntity> {
        if (candidates.size <= 1 || limit <= 1) return candidates.take(limit)
        val picked = ArrayList<ArchiveItemEntity>(limit)
        val usedHosts = HashSet<String>()
        val remainder = ArrayList<ArchiveItemEntity>()

        for (item in candidates) {
            if (picked.size >= limit) break
            val host = extractHost(item.originalUrl)
            if (host != null && usedHosts.add(host)) {
                picked.add(item)
            } else {
                remainder.add(item)
            }
        }
        for (item in remainder) {
            if (picked.size >= limit) break
            picked.add(item)
        }
        return picked
    }

    /**
     * Hybrid CDX + SPN2 Pre-Filter: checks up to 3 unchecked items at the head of the queue
     * against Wayback CDX. Already-archived URLs complete immediately with their live Wayback
     * snapshot URL without spending an SPN2 slot or daily capture quota!
     */
    private suspend fun runHybridCdxPreFilter(
        candidates: List<ArchiveItemEntity>,
        state: PipelineState,
        stateMutex: Mutex
    ): List<ArchiveItemEntity> {
        val repository = container.archiveRepository
        val cdxClient = container.cdxApiClient
        val toProbe = stateMutex.withLock {
            candidates.filter { it.id !in state.cdxCheckedIds }.take(3)
        }
        if (toProbe.isEmpty()) return candidates

        val skippedIds = HashSet<Long>()
        for (item in toProbe) {
            if (isStopped) break
            val result = cdxClient.lookupSingle(item.originalUrl)
            stateMutex.withLock { state.cdxCheckedIds.add(item.id) }
            when (result) {
                is CdxLookupResult.Archived -> {
                    val snapshot = result.snapshotUrl
                    if (snapshot.isNotBlank() && repository.exists(item.id)) {
                        repository.markArchived(
                            id = item.id,
                            snapshotUrl = snapshot,
                            timestamp = result.latestTimestamp
                        )
                        skippedIds.add(item.id)
                        stateMutex.withLock {
                            state.cdxSkippedCount++
                            recordCompletion(state.completedTimestampsMs)
                        }
                    }
                }
                is CdxLookupResult.NotArchived -> Unit
                is CdxLookupResult.Error -> {
                    if (result.message.contains("429") || result.message.contains("rate", ignoreCase = true)) {
                        stateMutex.withLock {
                            state.cdxBackoffUntilMs = System.currentTimeMillis() + 30_000L
                        }
                        break
                    }
                }
            }
        }
        return if (skippedIds.isEmpty()) candidates else candidates.filterNot { it.id in skippedIds }
    }

    /**
     * Runs a single end-of-batch automatic recovery pass for transient failures (network hiccups,
     * timeouts, 5xx) while leaving permanent origin blocks (robots.txt, 403, 404) alone.
     */
    private suspend fun maybeQueueTransientAutoRecovery(
        activeSettings: BatchSettings,
        state: PipelineState,
        stateMutex: Mutex
    ): Int {
        if (!activeSettings.autoRetryFailedOnce) return 0
        val alreadyRan = stateMutex.withLock {
            if (state.autoRecoveryPassRan) true else {
                state.autoRecoveryPassRan = true
                false
            }
        }
        if (alreadyRan) return 0

        val repository = container.archiveRepository
        val retryable = repository.getRetryableFailedBatch(maxRetries = 1, limit = 60)
            .filter { item -> isLikelyTransientError(item.errorMessage) }
        if (retryable.isEmpty()) return 0

        var requeued = 0
        for (item in retryable) {
            repository.resetItemToQueued(item.id)
            requeued++
        }
        return requeued
    }

    private fun isLikelyTransientError(error: String?): Boolean {
        if (error.isNullOrBlank()) return false
        val lower = error.lowercase()
        val permanentMarkers = listOf("robots.txt", "blocked", "403", "404", "410", "excluded", "invalid url")
        if (permanentMarkers.any { lower.contains(it) }) return false
        val transientMarkers = listOf("timeout", "did not finish", "500", "502", "503", "504", "network", "connection", "rate", "429", "reset")
        return transientMarkers.any { lower.contains(it) }
    }

    private fun extractHost(url: String): String? =
        url.toHttpUrlOrNull()?.host?.lowercase()?.removePrefix("www.")

    private data class SubmitSnapshot(
        val trackedCount: Int,
        val effectiveCeiling: Int,
        val nextAllowedMs: Long,
        val effectiveGapMs: Long,
        val activeIds: Set<Long>,
        val notBeforeSnapshot: Map<Long, Long>,
        val hostNotBeforeSnapshot: Map<String, Long>
    )

    private data class TelemetrySnapshot(
        val trackedCount: Int,
        val availableSlots: Int,
        val primaryJobUrl: String,
        val primaryJobId: String?,
        val primaryStartedAtMs: Long,
        val totalEmbeds: Int,
        val liveRate: Float,
        val throughputSamples: FloatArray,
        val currentPaceMs: Long,
        val consecutiveRateLimits: Int,
        val consecutiveSlotWaits: Int,
        val nextAllowedSubmitAtMs: Long,
        val isSubmittingNow: Boolean,
        val cdxSkippedCount: Int
    )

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
        availableSlots: Int,
        completed: Int,
        total: Int,
        cooldownUntilMs: Long,
        processingStartedMs: Long,
        embedsCaptured: Int,
        urlsPerMinute: Float,
        throughputSamples: FloatArray = floatArrayOf(),
        effectivePaceMs: Long,
        engineModeId: String = "",
        ecoModeActive: Boolean = false,
        cdxSkippedCount: Int = 0,
        statusDetail: String
    ) {
        setProgress(
            Data.Builder()
                .putString(KEY_PHASE, phase)
                .putString(KEY_CURRENT_URL, currentUrl)
                .putInt(KEY_CURRENT_INDEX, currentIndex)
                .putInt(KEY_ACTIVE_JOB_COUNT, activeJobCount)
                .putInt(KEY_AVAILABLE_SLOTS, availableSlots)
                .putInt(KEY_COMPLETED_COUNT, completed)
                .putInt(KEY_TOTAL_COUNT, total)
                .putLong(KEY_COOLDOWN_UNTIL_MS, cooldownUntilMs)
                .putLong(KEY_PROCESSING_STARTED_MS, processingStartedMs)
                .putInt(KEY_EMBEDS_CAPTURED, embedsCaptured)
                .putFloat(KEY_URLS_PER_MINUTE, urlsPerMinute)
                .putFloatArray(KEY_THROUGHPUT_SAMPLES, throughputSamples)
                .putLong(KEY_EFFECTIVE_PACE_MS, effectivePaceMs)
                .putString(KEY_ENGINE_MODE, engineModeId)
                .putBoolean(KEY_ECO_MODE_ACTIVE, ecoModeActive)
                .putInt(KEY_CDX_SKIPPED_COUNT, cdxSkippedCount)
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
        val pausePendingIntent = createControlPendingIntent(BatchControlReceiver.ACTION_PAUSE_BATCH, 101)
        val cancelPendingIntent = createControlPendingIntent(BatchControlReceiver.ACTION_CANCEL_BATCH, 102)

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
            .addAction(0, "Pause", pausePendingIntent)
            .addAction(0, "Cancel", cancelPendingIntent)
            .build()

        return ForegroundInfo(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun createControlPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(applicationContext, BatchControlReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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
            "$archived archived · $failed failed · Open History to retry failed links"
        } else {
            "All $archived URLs archived · Open History for snapshots"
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
        const val KEY_AVAILABLE_SLOTS = "available_slots"
        const val KEY_COMPLETED_COUNT = "completed_count"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_COOLDOWN_UNTIL_MS = "cooldown_until_ms"
        const val KEY_PROCESSING_STARTED_MS = "processing_started_ms"
        const val KEY_EMBEDS_CAPTURED = "embeds_captured"
        const val KEY_URLS_PER_MINUTE = "urls_per_minute"
        const val KEY_THROUGHPUT_SAMPLES = "throughput_samples"
        const val KEY_EFFECTIVE_PACE_MS = "effective_pace_ms"
        const val KEY_ENGINE_MODE = "engine_mode"
        const val KEY_ECO_MODE_ACTIVE = "eco_mode_active"
        const val KEY_CDX_SKIPPED_COUNT = "cdx_skipped_count"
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

        private const val POLL_BATCH_CHUNK_SIZE = 25
        private const val INITIAL_POLL_DELAY_MS = 1_800L
        private const val FAST_POLL_INTERVAL_MS = 2_200L
        private const val STEADY_POLL_INTERVAL_MS = 4_000L
        private const val ECO_FAST_POLL_INTERVAL_MS = 5_500L
        private const val ECO_STEADY_POLL_INTERVAL_MS = 9_500L
        private const val POLL_COALESCE_WINDOW_MS = 1_100L
        private const val FAST_POLL_WINDOW_MS = 25_000L
        private const val MID_FLIGHT_RECOVERY_MS = 40_000L
        private const val MID_FLIGHT_RECOVERY_OUTLINKS_MS = 110_000L
        private const val MAX_POLL_DURATION_MS = 120_000L
        private const val MAX_POLL_DURATION_OUTLINKS_MS = 210_000L
        private const val TRANSIENT_POLL_RETRY_DELAY_MS = 3_000L
        private const val MIN_NOTIF_REFRESH_MS = 4_000L
        private const val ECO_NOTIF_REFRESH_MS = 12_000L
        private const val MIN_PROGRESS_REFRESH_MS = 1_000L
        private const val ECO_PROGRESS_REFRESH_MS = 6_000L
        private const val ECO_IDLE_SLEEP_CAP_MS = 4_500L
        private const val THROUGHPUT_WINDOW_MS = 180_000L
        private const val SPARKLINE_SAMPLE_INTERVAL_MS = 8_000L
        private const val MAX_SPARKLINE_SAMPLES = 16

        // Background live slot probing (never delays submission!)
        private const val FAST_SLOT_PROBE_INTERVAL_MS = 1_800L
        private const val STEADY_SLOT_PROBE_INTERVAL_MS = 5_000L
        private const val ECO_FAST_SLOT_PROBE_MS = 4_500L
        private const val ECO_STEADY_SLOT_PROBE_MS = 13_000L
        private const val MAX_SLOT_WAIT_MS = 2_500L
        private const val MAX_PARALLEL_BURST = 3
        private const val MAX_PARALLEL_BURST_TURBO = 4
        private const val HOST_ERROR_COOLDOWN_MS = 18_000L

        // Generous local tracking buffer: open SPN2 server slots are filled immediately
        // even before earlier `/save/status` polls report completion!
        private const val SMART_TRACKED_CEILING = 28
        private const val HARD_MAX_TRACKED = 48
        private const val MAX_OUTLINKS_TRACKED = 4

        // Fast zero-waste submission pacing (backs off ONLY on real HTTP 429)
        private const val SMART_INITIAL_GAP_MS = 350L
        private const val SMART_FLOOR_GAP_MS = 200L
        private const val SMART_RATE_LIMIT_FLOOR_MS = 1_800L
        private const val SMART_MAX_LEARNED_GAP_MS = 7_000L
        private const val CLEAN_SUBMITS_FOR_SPEEDUP = 3

        private const val MAX_CONSECUTIVE_POLL_TRANSIENT = 4
        private const val MAX_ITEM_ATTEMPTS = 4
        private const val MAX_BACKOFF_SECONDS = 35
        private const val RESUMABLE_JOB_MAX_AGE_MS = 4 * 60 * 1_000L
        private const val RECENT_SNAPSHOT_WINDOW_MS = 90 * 60 * 1_000L
        private const val SNAPSHOT_CLOCK_SKEW_MS = 2 * 60 * 1_000L
    }
}
