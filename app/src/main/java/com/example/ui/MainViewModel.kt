package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.ArchiveItemEntity
import com.example.data.local.CredentialsStore
import com.example.data.local.SettingsStore
import com.example.data.model.ArchiveStatus
import com.example.data.model.BatchSettings
import com.example.data.model.S3Credentials
import com.example.data.network.CdxApiClient
import com.example.data.network.CdxLookupResult
import com.example.data.network.CredentialsVerifyResult
import com.example.data.network.ServerLiveOverview
import com.example.data.network.ServerTaskSnapshot
import com.example.data.network.Spn2ApiClient
import com.example.data.repository.ArchiveRepository
import com.example.data.util.ExportFormatter
import com.example.data.util.UrlParser
import com.example.worker.BatchWorkCoordinator
import com.example.worker.BatchWorkStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    ARCHIVE,
    HISTORY,
    TOOLS
}

enum class ToolsSubTab(val label: String) {
    CDX_CHECKER("CDX Lookup"),
    SERVER_STATUS("SPN2 Server")
}

enum class CdxResultFilter(val label: String) {
    ALL("All"),
    ARCHIVED("Archived"),
    NOT_ARCHIVED("Not Archived"),
    ERRORS("Errors")
}

enum class HistoryFilter(val label: String) {
    ALL("All"),
    WORKING("Active"),
    SUCCESSFUL("Saved"),
    SCREENSHOTS("Shots"),
    FAILED("Failed"),
    QUEUED("Queued")
}

sealed interface KeyVerificationState {
    data object Idle : KeyVerificationState
    data object Verifying : KeyVerificationState
    data class Verified(val message: String) : KeyVerificationState
    data class Failed(val reason: String) : KeyVerificationState
}

sealed interface UiEvent {
    data class Snackbar(val message: String, val isSuccess: Boolean = false) : UiEvent
    data object BatchCompletedHaptic : UiEvent
}

data class ToolsUiState(
    val subTab: ToolsSubTab = ToolsSubTab.CDX_CHECKER,
    val cdxInputText: String = "",
    val cdxDetectedUrls: List<String> = emptyList(),
    val cdxIsChecking: Boolean = false,
    val cdxCheckedCount: Int = 0,
    val cdxTotalCount: Int = 0,
    val cdxResults: List<CdxLookupResult> = emptyList(),
    val cdxFilter: CdxResultFilter = CdxResultFilter.ALL,
    val serverIsLoading: Boolean = false,
    val serverOverview: ServerLiveOverview? = null,
    val serverSyncedCount: Int = 0,
    val manualJobIdInput: String = "",
    val manualJobLoading: Boolean = false,
    val manualJobResult: ServerTaskSnapshot? = null
) {
    val cdxArchivedCount: Int get() = cdxResults.count { it is CdxLookupResult.Archived }
    val cdxNotArchivedCount: Int get() = cdxResults.count { it is CdxLookupResult.NotArchived }
    val cdxErrorCount: Int get() = cdxResults.count { it is CdxLookupResult.Error }

    val filteredCdxResults: List<CdxLookupResult>
        get() = when (cdxFilter) {
            CdxResultFilter.ALL -> cdxResults
            CdxResultFilter.ARCHIVED -> cdxResults.filterIsInstance<CdxLookupResult.Archived>()
            CdxResultFilter.NOT_ARCHIVED -> cdxResults.filterIsInstance<CdxLookupResult.NotArchived>()
            CdxResultFilter.ERRORS -> cdxResults.filterIsInstance<CdxLookupResult.Error>()
        }
}

data class MainUiState(
    val activeTab: AppTab = AppTab.ARCHIVE,
    val allItems: List<ArchiveItemEntity> = emptyList(),
    val itemPositions: Map<Long, Int> = emptyMap(),
    val activeQueueItems: List<ArchiveItemEntity> = emptyList(),
    val historyItems: List<ArchiveItemEntity> = emptyList(),
    val selectedDetailItem: ArchiveItemEntity? = null,
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val historySearchQuery: String = "",
    val isQueueSelectionMode: Boolean = false,
    val selectedQueueIds: Set<Long> = emptySet(),
    val isHistorySelectionMode: Boolean = false,
    val selectedHistoryIds: Set<Long> = emptySet(),
    val olderThan24hCount: Int = 0,
    val olderBeyondLatest20Count: Int = 0,
    val inputText: String = "",
    val detectedInputUrls: List<String> = emptyList(),
    val cleanedTrackingCount: Int = 0,
    val credentials: S3Credentials = S3Credentials(),
    val settings: BatchSettings = BatchSettings(),
    val workStatus: BatchWorkStatus = BatchWorkStatus(),
    val tools: ToolsUiState = ToolsUiState(),
    val showCredentialsSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showExportSheet: Boolean = false,
    val showHistoryCleanSheet: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val verificationState: KeyVerificationState = KeyVerificationState.Idle
) {
    val totalCount: Int get() = allItems.size
    val queuedCount: Int get() = allItems.count { it.status == ArchiveStatus.QUEUED }
    val workingCount: Int get() = allItems.count {
        it.status == ArchiveStatus.SUBMITTING || it.status == ArchiveStatus.PROCESSING
    }
    val archivedCount: Int get() = allItems.count { it.status == ArchiveStatus.ARCHIVED }
    val screenshotCount: Int get() = allItems.count { !it.screenshotUrl.isNullOrBlank() }
    val failedCount: Int get() = allItems.count { it.status == ArchiveStatus.FAILED }
    val resolvedCount: Int get() = archivedCount + failedCount
    val hasPendingWork: Boolean get() = queuedCount > 0 || workingCount > 0
    val isBatchActive: Boolean get() = workStatus.isRunning || workStatus.isEnqueued
    val progressFraction: Float
        get() = if (totalCount == 0) 0f else (resolvedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    val progressPercent: Int
        get() = when {
            totalCount <= 0 -> 0
            resolvedCount >= totalCount -> 100
            else -> ((resolvedCount * 100) / totalCount).coerceIn(0, 99)
        }
}

private data class LocalEditorState(
    val activeTab: AppTab = AppTab.ARCHIVE,
    val inputText: String = "",
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val historySearchQuery: String = "",
    val isQueueSelectionMode: Boolean = false,
    val selectedQueueIds: Set<Long> = emptySet(),
    val isHistorySelectionMode: Boolean = false,
    val selectedHistoryIds: Set<Long> = emptySet(),
    val selectedDetailItemId: Long? = null,
    val showCredentialsSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showExportSheet: Boolean = false,
    val showHistoryCleanSheet: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val verificationState: KeyVerificationState = KeyVerificationState.Idle
)

class MainViewModel(
    private val repository: ArchiveRepository,
    private val credentialsStore: CredentialsStore,
    private val settingsStore: SettingsStore,
    private val apiClient: Spn2ApiClient,
    private val cdxApiClient: CdxApiClient,
    private val workCoordinator: BatchWorkCoordinator
) : ViewModel() {

    private val localState = MutableStateFlow(
        LocalEditorState(
            showCredentialsSheet = !credentialsStore.current().isConfigured
        )
    )
    private val toolsState = MutableStateFlow(ToolsUiState())

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var cdxCheckJob: Job? = null
    private var wasRunningPreviously = false
    private var cancelledByUser = false
    private var lastReportedWorkerError: String? = null

    private val coreFlow = combine(
        repository.allItems,
        credentialsStore.credentials,
        settingsStore.settings,
        workCoordinator.workStatus,
        localState
    ) { items, credentials, settings, workStatus, editor ->
        CoreSnapshot(items, credentials, settings, workStatus, editor)
    }

    val uiState: StateFlow<MainUiState> = combine(
        coreFlow,
        toolsState
    ) { core, tools ->
        val items = core.items
        val credentials = core.credentials
        val settings = core.settings
        val workStatus = core.workStatus
        val editor = core.editor

        val chronological = items.sortedWith(compareBy<ArchiveItemEntity> { it.createdAt }.thenBy { it.id })
        val positionMap = HashMap<Long, Int>(chronological.size)
        chronological.forEachIndexed { idx, entity ->
            positionMap[entity.id] = idx + 1
        }

        val activeQueue = chronological
            .filter {
                it.status == ArchiveStatus.SUBMITTING ||
                    it.status == ArchiveStatus.PROCESSING ||
                    it.status == ArchiveStatus.QUEUED
            }
            .sortedWith(
                compareBy<ArchiveItemEntity> { item ->
                    when (item.status) {
                        ArchiveStatus.PROCESSING -> 0
                        ArchiveStatus.SUBMITTING -> 1
                        ArchiveStatus.QUEUED -> 2
                        else -> 3
                    }
                }.thenBy { positionMap[it.id] ?: Int.MAX_VALUE }
            )

        val query = editor.historySearchQuery.trim()
        val historyFiltered = items
            .asSequence()
            .filter { item ->
                when (editor.historyFilter) {
                    HistoryFilter.ALL -> true
                    HistoryFilter.WORKING ->
                        item.status == ArchiveStatus.SUBMITTING || item.status == ArchiveStatus.PROCESSING
                    HistoryFilter.SUCCESSFUL -> item.status == ArchiveStatus.ARCHIVED
                    HistoryFilter.SCREENSHOTS -> !item.screenshotUrl.isNullOrBlank()
                    HistoryFilter.FAILED -> item.status == ArchiveStatus.FAILED
                    HistoryFilter.QUEUED -> item.status == ArchiveStatus.QUEUED
                }
            }
            .filter { item ->
                if (query.isEmpty()) {
                    true
                } else {
                    val posLabel = "#${positionMap[item.id] ?: 0}"
                    item.originalUrl.contains(query, ignoreCase = true) ||
                        item.snapshotUrl.orEmpty().contains(query, ignoreCase = true) ||
                        item.errorMessage.orEmpty().contains(query, ignoreCase = true) ||
                        item.jobId.orEmpty().contains(query, ignoreCase = true) ||
                        posLabel.contains(query, ignoreCase = true)
                }
            }
            .sortedWith(
                compareBy<ArchiveItemEntity> { item ->
                    when (item.status) {
                        ArchiveStatus.PROCESSING -> 0
                        ArchiveStatus.SUBMITTING -> 1
                        else -> 2
                    }
                }.thenByDescending { it.updatedAt }
            )
            .toList()

        val validSelectableIds = items.mapTo(HashSet()) { it.id }
        val sanitizedHistorySelection = editor.selectedHistoryIds.intersect(validSelectableIds)
        val validQueueIds = activeQueue.mapTo(HashSet()) { it.id }
        val sanitizedQueueSelection = editor.selectedQueueIds.intersect(validQueueIds)

        val now = System.currentTimeMillis()
        val cutoff24h = now - HOURS_24_MS
        val finishedItems = items.filter {
            it.status == ArchiveStatus.ARCHIVED || it.status == ArchiveStatus.FAILED
        }
        val older24hCount = finishedItems.count { it.updatedAt < cutoff24h }
        val olderBeyond20Count = (finishedItems.size - KEEP_LATEST_DEFAULT).coerceAtLeast(0)

        val parsedInput = UrlParser.extractUrlsDetailed(
            rawText = editor.inputText,
            stripTrackingParams = settings.stripTrackingParams
        )

        val selectedItem = editor.selectedDetailItemId?.let { targetId ->
            items.firstOrNull { it.id == targetId }
        }

        MainUiState(
            activeTab = editor.activeTab,
            allItems = items,
            itemPositions = positionMap,
            activeQueueItems = activeQueue,
            historyItems = historyFiltered,
            selectedDetailItem = selectedItem,
            historyFilter = editor.historyFilter,
            historySearchQuery = editor.historySearchQuery,
            isQueueSelectionMode = editor.isQueueSelectionMode && activeQueue.isNotEmpty(),
            selectedQueueIds = sanitizedQueueSelection,
            isHistorySelectionMode = editor.isHistorySelectionMode && items.isNotEmpty(),
            selectedHistoryIds = sanitizedHistorySelection,
            olderThan24hCount = older24hCount,
            olderBeyondLatest20Count = olderBeyond20Count,
            inputText = editor.inputText,
            detectedInputUrls = parsedInput.urls,
            cleanedTrackingCount = parsedInput.cleanedTrackingCount,
            credentials = credentials,
            settings = settings,
            workStatus = workStatus,
            tools = tools,
            showCredentialsSheet = editor.showCredentialsSheet,
            showSettingsSheet = editor.showSettingsSheet,
            showExportSheet = editor.showExportSheet,
            showHistoryCleanSheet = editor.showHistoryCleanSheet,
            showClearHistoryDialog = editor.showClearHistoryDialog,
            verificationState = editor.verificationState
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(
            credentials = credentialsStore.current(),
            showCredentialsSheet = !credentialsStore.current().isConfigured
        )
    )

    private data class CoreSnapshot(
        val items: List<ArchiveItemEntity>,
        val credentials: S3Credentials,
        val settings: BatchSettings,
        val workStatus: BatchWorkStatus,
        val editor: LocalEditorState
    )

    init {
        reconcileStartupState()
        observeWorkerCompletion()
    }

    /**
     * Prevents stale/orphaned state after process kill, reinstall, or unexpected OS termination.
     * Also auto-ensures pending unpaused work stays scheduled if the OS ever dropped it.
     */
    private fun reconcileStartupState() {
        viewModelScope.launch {
            workCoordinator.pruneFinishedWork()
            val workerActive = workCoordinator.isWorkActive()
            if (!workerActive) {
                repository.resetInFlightToQueued()
                val queued = repository.countByStatus(ArchiveStatus.QUEUED)
                if (queued == 0 && settingsStore.current().isPaused) {
                    settingsStore.setPaused(false)
                }
            }
        }
    }

    private fun observeWorkerCompletion() {
        viewModelScope.launch {
            workCoordinator.workStatus.collect { status ->
                val currentlyRunning = status.isRunning
                if (wasRunningPreviously && !currentlyRunning) {
                    if (!status.isEnqueued) {
                        // Guarantee zero orphaned SUBMITTING/PROCESSING rows after stop, cancel, or finish
                        repository.resetInFlightToQueued()
                    }
                    val err = status.lastError
                    if (!err.isNullOrBlank() && err != lastReportedWorkerError) {
                        lastReportedWorkerError = err
                        _events.emit(UiEvent.Snackbar(err))
                    } else if (!status.isEnqueued && !cancelledByUser && !settingsStore.current().isPaused) {
                        val queuedLeft = repository.countByStatus(ArchiveStatus.QUEUED)
                        val archived = repository.countByStatus(ArchiveStatus.ARCHIVED)
                        if (queuedLeft == 0 && archived > 0) {
                            _events.emit(UiEvent.BatchCompletedHaptic)
                            _events.emit(
                                UiEvent.Snackbar(
                                    message = "Batch complete · $archived saved",
                                    isSuccess = true
                                )
                            )
                        }
                    }
                    cancelledByUser = false
                }
                if (currentlyRunning) {
                    lastReportedWorkerError = null
                    cancelledByUser = false
                }
                wasRunningPreviously = currentlyRunning
            }
        }
    }

    fun selectTab(tab: AppTab) {
        localState.update {
            it.copy(
                activeTab = tab,
                isQueueSelectionMode = if (tab != AppTab.ARCHIVE) false else it.isQueueSelectionMode,
                selectedQueueIds = if (tab != AppTab.ARCHIVE) emptySet() else it.selectedQueueIds,
                isHistorySelectionMode = if (tab != AppTab.HISTORY) false else it.isHistorySelectionMode,
                selectedHistoryIds = if (tab != AppTab.HISTORY) emptySet() else it.selectedHistoryIds
            )
        }
        if (tab == AppTab.TOOLS &&
            toolsState.value.subTab == ToolsSubTab.SERVER_STATUS &&
            toolsState.value.serverOverview == null &&
            !toolsState.value.serverIsLoading &&
            credentialsStore.current().isConfigured
        ) {
            refreshLiveServerOverview()
        }
    }

    // ------------------------------------------------------------------
    // Tools: Official CDX Lookup & Live SPN2 Server Monitor
    // ------------------------------------------------------------------

    fun selectToolsSubTab(subTab: ToolsSubTab) {
        toolsState.update { it.copy(subTab = subTab) }
        if (subTab == ToolsSubTab.SERVER_STATUS &&
            toolsState.value.serverOverview == null &&
            !toolsState.value.serverIsLoading &&
            credentialsStore.current().isConfigured
        ) {
            refreshLiveServerOverview()
        }
    }

    fun onCdxInputChanged(text: String) {
        val urls = UrlParser.extractUrls(text, stripTrackingParams = false)
        toolsState.update {
            it.copy(
                cdxInputText = text,
                cdxDetectedUrls = urls
            )
        }
    }

    fun importCdxFileText(content: String) {
        val urls = UrlParser.extractUrls(content, stripTrackingParams = false)
        if (urls.isEmpty()) {
            notifyMessage("No valid http:// or https:// URLs found in file.")
            return
        }
        toolsState.update {
            it.copy(
                cdxInputText = urls.joinToString("\n"),
                cdxDetectedUrls = urls
            )
        }
        notifyMessage("Loaded ${urls.size} URL${if (urls.size == 1) "" else "s"} into CDX checker", isSuccess = true)
    }

    fun loadQueueIntoCdx() {
        val pendingUrls = uiState.value.activeQueueItems.map { it.originalUrl }
        if (pendingUrls.isEmpty()) {
            notifyMessage("Queue is empty — paste links or import a .txt file.")
            return
        }
        toolsState.update {
            it.copy(
                cdxInputText = pendingUrls.joinToString("\n"),
                cdxDetectedUrls = pendingUrls
            )
        }
        notifyMessage("Loaded ${pendingUrls.size} queued URL${if (pendingUrls.size == 1) "" else "s"} into CDX checker")
    }

    fun runCdxCheck() {
        val urls = toolsState.value.cdxDetectedUrls
        if (urls.isEmpty()) {
            notifyMessage("Paste one or more valid URLs to check on Wayback CDX.")
            return
        }
        cdxCheckJob?.cancel()
        toolsState.update {
            it.copy(
                cdxIsChecking = true,
                cdxCheckedCount = 0,
                cdxTotalCount = urls.size,
                cdxResults = emptyList(),
                cdxFilter = CdxResultFilter.ALL
            )
        }

        cdxCheckJob = viewModelScope.launch {
            try {
                val resultsLock = Any()
                val collected = ArrayList<CdxLookupResult>(urls.size)
                val finalResults = cdxApiClient.lookupBatch(
                    urls = urls,
                    maxConcurrency = 2
                ) { completed, total, latest ->
                    val snapshot = synchronized(resultsLock) {
                        collected.add(latest)
                        collected.toList()
                    }
                    toolsState.update {
                        it.copy(
                            cdxCheckedCount = completed,
                            cdxTotalCount = total,
                            cdxResults = snapshot
                        )
                    }
                }
                toolsState.update {
                    it.copy(
                        cdxIsChecking = false,
                        cdxCheckedCount = finalResults.size,
                        cdxTotalCount = urls.size,
                        cdxResults = finalResults
                    )
                }
                val archived = finalResults.count { it is CdxLookupResult.Archived }
                val notArchived = finalResults.count { it is CdxLookupResult.NotArchived }
                _events.emit(
                    UiEvent.Snackbar(
                        message = "CDX check done · $archived archived, $notArchived not archived",
                        isSuccess = true
                    )
                )
            } catch (_: CancellationException) {
                toolsState.update { it.copy(cdxIsChecking = false) }
            } catch (e: Exception) {
                toolsState.update { it.copy(cdxIsChecking = false) }
                _events.emit(UiEvent.Snackbar(e.localizedMessage ?: "CDX lookup failed"))
            }
        }
    }

    fun cancelCdxCheck() {
        cdxCheckJob?.cancel()
        toolsState.update { it.copy(cdxIsChecking = false) }
        notifyMessage("CDX check stopped")
    }

    fun onCdxFilterSelected(filter: CdxResultFilter) {
        toolsState.update { it.copy(cdxFilter = filter) }
    }

    fun clearCdxResults() {
        cdxCheckJob?.cancel()
        toolsState.update {
            it.copy(
                cdxIsChecking = false,
                cdxCheckedCount = 0,
                cdxTotalCount = 0,
                cdxResults = emptyList(),
                cdxFilter = CdxResultFilter.ALL
            )
        }
    }

    fun queueUnarchivedFromCdx() {
        val unarchivedUrls = toolsState.value.cdxResults
            .filterIsInstance<CdxLookupResult.NotArchived>()
            .map { it.queryUrl }

        if (unarchivedUrls.isEmpty()) {
            notifyMessage("No unarchived URLs to add.")
            return
        }

        viewModelScope.launch {
            val result = repository.enqueueUrls(unarchivedUrls)
            val msg = when {
                result.addedCount > 0 && result.duplicateCount > 0 ->
                    "Queued ${result.addedCount} unarchived URLs (${result.duplicateCount} already saved)"
                result.addedCount > 0 ->
                    "Queued ${result.addedCount} unarchived URL${if (result.addedCount == 1) "" else "s"}"
                else ->
                    "All ${result.duplicateCount} unarchived URLs are already in your queue"
            }
            localState.update { it.copy(activeTab = AppTab.ARCHIVE) }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = result.addedCount > 0))
        }
    }

    fun getUnarchivedCdxUrlsText(): String {
        return toolsState.value.cdxResults
            .filterIsInstance<CdxLookupResult.NotArchived>()
            .joinToString("\n") { it.queryUrl }
    }

    fun buildCdxExportCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("url,status,http_status,latest_date,snapshot_url,error")
        toolsState.value.cdxResults.forEach { result ->
            when (result) {
                is CdxLookupResult.Archived -> sb.appendLine(
                    listOf(
                        result.queryUrl,
                        "ARCHIVED",
                        result.httpStatusCode,
                        result.formattedDate,
                        result.snapshotUrl,
                        ""
                    ).joinToString(",") { csvEscape(it) }
                )
                is CdxLookupResult.NotArchived -> sb.appendLine(
                    listOf(result.queryUrl, "NOT_ARCHIVED", "", "", "", "")
                        .joinToString(",") { csvEscape(it) }
                )
                is CdxLookupResult.Error -> sb.appendLine(
                    listOf(result.queryUrl, "ERROR", "", "", "", result.message)
                        .joinToString(",") { csvEscape(it) }
                )
            }
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    fun retryCdxErrors() {
        val currentResults = toolsState.value.cdxResults
        val errorUrls = currentResults.filterIsInstance<CdxLookupResult.Error>().map { it.queryUrl }
        if (errorUrls.isEmpty()) {
            notifyMessage("No CDX errors to retry.")
            return
        }
        val keptResults = currentResults.filterNot { it is CdxLookupResult.Error }
        cdxCheckJob?.cancel()
        toolsState.update {
            it.copy(
                cdxIsChecking = true,
                cdxCheckedCount = 0,
                cdxTotalCount = errorUrls.size,
                cdxResults = keptResults
            )
        }
        cdxCheckJob = viewModelScope.launch {
            try {
                val resultsLock = Any()
                val merged = ArrayList<CdxLookupResult>(keptResults.size + errorUrls.size).apply {
                    addAll(keptResults)
                }
                val retried = cdxApiClient.lookupBatch(
                    urls = errorUrls,
                    maxConcurrency = 2
                ) { completed, total, latest ->
                    val snapshot = synchronized(resultsLock) {
                        merged.add(latest)
                        merged.toList()
                    }
                    toolsState.update {
                        it.copy(
                            cdxCheckedCount = completed,
                            cdxTotalCount = total,
                            cdxResults = snapshot
                        )
                    }
                }
                val finalCombined = keptResults + retried
                toolsState.update {
                    it.copy(
                        cdxIsChecking = false,
                        cdxCheckedCount = retried.size,
                        cdxTotalCount = errorUrls.size,
                        cdxResults = finalCombined,
                        cdxFilter = if (finalCombined.none { r -> r is CdxLookupResult.Error } && it.cdxFilter == CdxResultFilter.ERRORS) {
                            CdxResultFilter.ALL
                        } else {
                            it.cdxFilter
                        }
                    )
                }
                val remainingErr = retried.count { it is CdxLookupResult.Error }
                _events.emit(
                    UiEvent.Snackbar(
                        message = if (remainingErr == 0) "All ${errorUrls.size} retried cleanly" else "Retry finished · $remainingErr error${if (remainingErr == 1) "" else "s"} left",
                        isSuccess = remainingErr == 0
                    )
                )
            } catch (_: CancellationException) {
                toolsState.update { it.copy(cdxIsChecking = false) }
            } catch (e: Exception) {
                toolsState.update { it.copy(cdxIsChecking = false) }
                _events.emit(UiEvent.Snackbar(e.localizedMessage ?: "CDX retry failed"))
            }
        }
    }

    fun refreshLiveServerOverview() {
        val creds = credentialsStore.current()
        if (!creds.isConfigured) {
            openCredentialsSheet()
            notifyMessage("Configure your Archive.org S3 keys to query live SPN2 server tasks.")
            return
        }

        viewModelScope.launch {
            toolsState.update { it.copy(serverIsLoading = true) }
            val recentItems = repository.getRecentItemsWithJobId(limit = 30)
            val jobMap = LinkedHashMap<String, String>(recentItems.size)
            recentItems.forEach { entity ->
                val jid = entity.jobId?.takeIf { it.isNotBlank() }
                if (jid != null) {
                    jobMap[jid] = entity.originalUrl
                }
            }

            val overview = apiClient.fetchLiveServerOverview(
                recentJobIdsToUrl = jobMap,
                credentials = creds
            )

            // Auto-sync any server-completed snapshots directly into local History
            var syncedTotal = 0
            overview.recentTasks
                .filter { it.status == "success" && !it.snapshotUrl.isNullOrBlank() }
                .forEach { task ->
                    syncedTotal += repository.syncCompletedServerJob(
                        jobId = task.jobId,
                        snapshotUrl = task.snapshotUrl.orEmpty(),
                        timestamp = task.timestamp.orEmpty(),
                        screenshotUrl = task.screenshotUrl
                    )
                }

            toolsState.update {
                it.copy(
                    serverIsLoading = false,
                    serverOverview = overview,
                    serverSyncedCount = syncedTotal
                )
            }

            if (syncedTotal > 0) {
                _events.emit(
                    UiEvent.Snackbar(
                        message = "Synced $syncedTotal completed server snapshot${if (syncedTotal == 1) "" else "s"} into History",
                        isSuccess = true
                    )
                )
            }
        }
    }

    fun onManualJobIdChanged(jobId: String) {
        toolsState.update { it.copy(manualJobIdInput = jobId) }
    }

    fun lookupManualServerJob() {
        val jobId = toolsState.value.manualJobIdInput.trim()
        if (jobId.isEmpty()) {
            notifyMessage("Enter an SPN2 job ID (e.g., spn2-...).")
            return
        }
        val creds = credentialsStore.current()
        if (!creds.isConfigured) {
            openCredentialsSheet()
            notifyMessage("Set your S3 keys first to inspect SPN2 job IDs.")
            return
        }

        viewModelScope.launch {
            toolsState.update { it.copy(manualJobLoading = true) }
            val snapshot = apiClient.lookupSingleServerJob(jobId, creds)
            if (snapshot != null && snapshot.status == "success" && !snapshot.snapshotUrl.isNullOrBlank()) {
                repository.syncCompletedServerJob(
                    jobId = snapshot.jobId,
                    snapshotUrl = snapshot.snapshotUrl,
                    timestamp = snapshot.timestamp.orEmpty(),
                    screenshotUrl = snapshot.screenshotUrl
                )
            }
            toolsState.update {
                it.copy(
                    manualJobLoading = false,
                    manualJobResult = snapshot
                )
            }
            if (snapshot == null) {
                notifyMessage("No server status returned for job ID $jobId.")
            }
        }
    }

    // ------------------------------------------------------------------
    // History Filters, Search & Multi-Select Bulk Deletion
    // ------------------------------------------------------------------

    fun openHistoryWithFilter(filter: HistoryFilter) {
        localState.update {
            it.copy(
                activeTab = AppTab.HISTORY,
                historyFilter = filter,
                isHistorySelectionMode = false,
                selectedHistoryIds = emptySet()
            )
        }
    }

    fun onHistoryFilterSelected(filter: HistoryFilter) {
        localState.update { it.copy(historyFilter = filter) }
    }

    fun onHistorySearchChanged(query: String) {
        localState.update { it.copy(historySearchQuery = query) }
    }

    // ------------------------------------------------------------------
    // Archive Home Queue Multi-Select & Single-Click Clear
    // ------------------------------------------------------------------

    fun enterQueueSelectionMode(initialItemId: Long? = null) {
        if (uiState.value.activeQueueItems.isEmpty()) return
        localState.update { state ->
            val nextSet = if (initialItemId != null) setOf(initialItemId) else state.selectedQueueIds
            state.copy(
                isQueueSelectionMode = true,
                selectedQueueIds = nextSet
            )
        }
    }

    fun toggleQueueSelection(itemId: Long) {
        if (uiState.value.activeQueueItems.none { it.id == itemId }) return
        localState.update { state ->
            val updated = if (itemId in state.selectedQueueIds) {
                state.selectedQueueIds - itemId
            } else {
                state.selectedQueueIds + itemId
            }
            state.copy(
                isQueueSelectionMode = true,
                selectedQueueIds = updated
            )
        }
    }

    fun selectAllQueueItems() {
        val queueIds = uiState.value.activeQueueItems.mapTo(HashSet()) { it.id }
        localState.update { state ->
            val allAlreadySelected = queueIds.isNotEmpty() && queueIds.all { it in state.selectedQueueIds }
            state.copy(
                isQueueSelectionMode = true,
                selectedQueueIds = if (allAlreadySelected) emptySet() else queueIds
            )
        }
    }

    fun exitQueueSelectionMode() {
        localState.update {
            it.copy(
                isQueueSelectionMode = false,
                selectedQueueIds = emptySet()
            )
        }
    }

    fun deleteSelectedQueueItems() {
        val idsToDelete = uiState.value.selectedQueueIds
        if (idsToDelete.isEmpty()) {
            notifyMessage("Select at least one queued URL first.")
            return
        }
        viewModelScope.launch {
            val deleted = repository.deleteByIds(idsToDelete)
            val remainingPending = repository.countByStatus(ArchiveStatus.QUEUED) +
                repository.countByStatus(ArchiveStatus.SUBMITTING) +
                repository.countByStatus(ArchiveStatus.PROCESSING)
            if (remainingPending == 0 && uiState.value.isBatchActive) {
                cancelledByUser = true
                settingsStore.setPaused(false)
                workCoordinator.cancel()
            }
            localState.update {
                it.copy(
                    isQueueSelectionMode = false,
                    selectedQueueIds = emptySet(),
                    selectedDetailItemId = if (it.selectedDetailItemId in idsToDelete) null else it.selectedDetailItemId
                )
            }
            _events.emit(
                UiEvent.Snackbar(
                    message = "Deleted $deleted queued URL${if (deleted == 1) "" else "s"}",
                    isSuccess = deleted > 0
                )
            )
        }
    }

    fun clearAllQueueItems() {
        viewModelScope.launch {
            if (uiState.value.isBatchActive) {
                cancelledByUser = true
                workCoordinator.cancel()
            }
            settingsStore.setPaused(false)
            val removed = repository.deleteAllQueueItems()
            localState.update {
                it.copy(
                    isQueueSelectionMode = false,
                    selectedQueueIds = emptySet()
                )
            }
            val msg = if (removed > 0) {
                "Cleared $removed queued URL${if (removed == 1) "" else "s"}"
            } else {
                "Queue is already empty."
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = removed > 0))
        }
    }

    fun enterHistorySelectionMode(initialItemId: Long? = null) {
        localState.update { state ->
            val nextSet = if (initialItemId != null) setOf(initialItemId) else state.selectedHistoryIds
            state.copy(
                isHistorySelectionMode = true,
                selectedHistoryIds = nextSet,
                showHistoryCleanSheet = false
            )
        }
    }

    fun toggleHistorySelection(itemId: Long) {
        if (uiState.value.allItems.none { it.id == itemId }) return
        localState.update { state ->
            val updated = if (itemId in state.selectedHistoryIds) {
                state.selectedHistoryIds - itemId
            } else {
                state.selectedHistoryIds + itemId
            }
            state.copy(
                isHistorySelectionMode = true,
                selectedHistoryIds = updated
            )
        }
    }

    fun selectAllVisibleHistory() {
        val visibleSelectable = uiState.value.historyItems.mapTo(HashSet()) { it.id }

        localState.update { state ->
            val allAlreadySelected = visibleSelectable.isNotEmpty() &&
                visibleSelectable.all { it in state.selectedHistoryIds }
            state.copy(
                isHistorySelectionMode = true,
                selectedHistoryIds = if (allAlreadySelected) emptySet() else visibleSelectable
            )
        }
    }

    fun selectOlderHistoryItems() {
        val finishedNewestFirst = uiState.value.allItems
            .filter { it.status == ArchiveStatus.ARCHIVED || it.status == ArchiveStatus.FAILED }
            .sortedWith(compareByDescending<ArchiveItemEntity> { it.updatedAt }.thenByDescending { it.id })

        val olderIds = finishedNewestFirst
            .drop(KEEP_LATEST_DEFAULT)
            .mapTo(HashSet()) { it.id }

        if (olderIds.isEmpty()) {
            val allFinishedIds = finishedNewestFirst.mapTo(HashSet()) { it.id }
            if (allFinishedIds.isEmpty()) {
                notifyMessage("No finished older entries to select.")
                return
            }
            localState.update {
                it.copy(isHistorySelectionMode = true, selectedHistoryIds = allFinishedIds)
            }
        } else {
            localState.update {
                it.copy(isHistorySelectionMode = true, selectedHistoryIds = olderIds)
            }
        }
    }

    fun exitHistorySelectionMode() {
        localState.update {
            it.copy(
                isHistorySelectionMode = false,
                selectedHistoryIds = emptySet()
            )
        }
    }

    fun deleteSelectedHistoryItems() {
        val idsToDelete = uiState.value.selectedHistoryIds
        if (idsToDelete.isEmpty()) {
            notifyMessage("Select at least one entry first.")
            return
        }
        viewModelScope.launch {
            val deleted = repository.deleteByIds(idsToDelete)
            val remainingPending = repository.countByStatus(ArchiveStatus.QUEUED) +
                repository.countByStatus(ArchiveStatus.SUBMITTING) +
                repository.countByStatus(ArchiveStatus.PROCESSING)
            if (remainingPending == 0 && uiState.value.isBatchActive) {
                cancelledByUser = true
                settingsStore.setPaused(false)
                workCoordinator.cancel()
            }
            localState.update {
                it.copy(
                    isHistorySelectionMode = false,
                    selectedHistoryIds = emptySet(),
                    selectedDetailItemId = if (it.selectedDetailItemId in idsToDelete) null else it.selectedDetailItemId
                )
            }
            _events.emit(
                UiEvent.Snackbar(
                    message = "Deleted $deleted selected record${if (deleted == 1) "" else "s"}",
                    isSuccess = deleted > 0
                )
            )
        }
    }

    fun openHistoryCleanSheet() {
        if (uiState.value.allItems.isEmpty()) {
            notifyMessage("History is already empty.")
            return
        }
        localState.update { it.copy(showHistoryCleanSheet = true) }
    }

    fun dismissHistoryCleanSheet() {
        localState.update { it.copy(showHistoryCleanSheet = false) }
    }

    fun deleteOlderKeepingLatest(keepLatest: Int = KEEP_LATEST_DEFAULT) {
        viewModelScope.launch {
            localState.update { it.copy(showHistoryCleanSheet = false) }
            val removed = repository.deleteOlderFinishedKeepingLatest(keepLatest)
            val msg = if (removed > 0) {
                "Deleted $removed older record${if (removed == 1) "" else "s"} (kept newest $keepLatest)"
            } else {
                "No older finished records beyond newest $keepLatest."
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = removed > 0))
        }
    }

    fun deleteOlderThanHours(hours: Int) {
        viewModelScope.launch {
            localState.update { it.copy(showHistoryCleanSheet = false) }
            val cutoff = System.currentTimeMillis() - hours * 3_600_000L
            val removed = repository.deleteOlderFinished(cutoff)
            val label = if (hours >= 24) "${hours / 24}d" else "${hours}h"
            val msg = if (removed > 0) {
                "Deleted $removed record${if (removed == 1) "" else "s"} older than $label"
            } else {
                "No finished records older than $label."
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = removed > 0))
        }
    }

    fun deleteFailedItems() {
        viewModelScope.launch {
            localState.update { it.copy(showHistoryCleanSheet = false) }
            val removed = repository.deleteFailed()
            val msg = if (removed > 0) {
                "Deleted $removed failed record${if (removed == 1) "" else "s"}"
            } else {
                "No failed records to delete."
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = removed > 0))
        }
    }

    fun openItemDetail(itemId: Long) {
        localState.update { it.copy(selectedDetailItemId = itemId) }
    }

    fun dismissItemDetail() {
        localState.update { it.copy(selectedDetailItemId = null) }
    }

    fun onInputTextChanged(text: String) {
        localState.update { it.copy(inputText = text) }
    }

    fun addDetectedUrlsToQueue() {
        viewModelScope.launch {
            val stripTracking = settingsStore.current().stripTrackingParams
            val parsed = UrlParser.extractUrlsDetailed(localState.value.inputText, stripTracking)
            if (parsed.urls.isEmpty()) {
                _events.emit(UiEvent.Snackbar("No valid http:// or https:// URLs detected."))
                return@launch
            }

            val result = repository.enqueueUrls(parsed.urls)
            localState.update { it.copy(inputText = "") }
            val trackingNote = if (stripTracking && parsed.cleanedTrackingCount > 0) {
                " · ${parsed.cleanedTrackingCount} cleaned"
            } else {
                ""
            }
            val message = when {
                result.addedCount > 0 && result.duplicateCount > 0 ->
                    "Saved ${result.addedCount} URLs (${result.duplicateCount} duplicates skipped)$trackingNote"
                result.addedCount > 0 ->
                    "Saved ${result.addedCount} URL${if (result.addedCount == 1) "" else "s"} to queue$trackingNote"
                else ->
                    "All ${result.duplicateCount} URLs are already saved"
            }
            _events.emit(UiEvent.Snackbar(message, isSuccess = result.addedCount > 0))
        }
    }

    fun onSharedTextReceived(sharedText: String) {
        viewModelScope.launch {
            val stripTracking = settingsStore.current().stripTrackingParams
            val extracted = UrlParser.extractUrls(sharedText, stripTracking)
            if (extracted.isEmpty()) {
                _events.emit(UiEvent.Snackbar("Shared text contained no valid http/https links."))
                return@launch
            }
            val result = repository.enqueueUrls(extracted)
            localState.update { it.copy(activeTab = AppTab.ARCHIVE) }
            val msg = if (result.addedCount > 0) {
                "Saved ${result.addedCount} shared URL${if (result.addedCount == 1) "" else "s"} to queue"
            } else {
                "Shared URL already saved"
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = result.addedCount > 0))
        }
    }

    fun importUrlsFromFileText(content: String) {
        viewModelScope.launch {
            val stripTracking = settingsStore.current().stripTrackingParams
            val parsed = UrlParser.extractUrlsDetailed(content, stripTracking)
            if (parsed.urls.isEmpty()) {
                _events.emit(UiEvent.Snackbar("No valid http:// or https:// URLs found in file."))
                return@launch
            }
            val result = repository.enqueueUrls(parsed.urls)
            val trackingNote = if (stripTracking && parsed.cleanedTrackingCount > 0) {
                " · ${parsed.cleanedTrackingCount} cleaned"
            } else {
                ""
            }
            val msg = when {
                result.addedCount > 0 && result.duplicateCount > 0 ->
                    "Imported & saved ${result.addedCount} URLs (${result.duplicateCount} duplicates skipped)$trackingNote"
                result.addedCount > 0 ->
                    "Imported & saved ${result.addedCount} URL${if (result.addedCount == 1) "" else "s"}$trackingNote"
                else ->
                    "All ${parsed.urls.size} URLs from file were already saved"
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = result.addedCount > 0))
        }
    }

    suspend fun buildExportCsv(): String = ExportFormatter.toCsv(repository.getAllSnapshot())

    suspend fun buildExportText(): String = ExportFormatter.toPlainText(repository.getAllSnapshot())

    fun getSavedSnapshotsText(): String {
        return uiState.value.allItems
            .filter { it.status == ArchiveStatus.ARCHIVED && !it.snapshotUrl.isNullOrBlank() }
            .joinToString("\n") { it.snapshotUrl.orEmpty() }
    }

    fun startBatch() {
        viewModelScope.launch {
            if (!credentialsStore.current().isConfigured) {
                openCredentialsSheet()
                _events.emit(UiEvent.Snackbar("Add your Archive.org S3 keys before starting."))
                return@launch
            }
            val pending = repository.countByStatus(ArchiveStatus.QUEUED) +
                repository.countByStatus(ArchiveStatus.SUBMITTING) +
                repository.countByStatus(ArchiveStatus.PROCESSING)
            if (pending == 0) {
                _events.emit(UiEvent.Snackbar("No queued URLs to archive."))
                return@launch
            }
            cancelledByUser = false
            settingsStore.setPaused(false)
            workCoordinator.startOrResumeSmart()
        }
    }

    fun pauseBatch() {
        viewModelScope.launch {
            settingsStore.setPaused(true)
            val status = uiState.value.workStatus
            if (!status.isRunning && status.isEnqueued) {
                cancelledByUser = true
                workCoordinator.cancel()
            }
            _events.emit(UiEvent.Snackbar("Pausing batch…"))
        }
    }

    fun cancelBatch() {
        viewModelScope.launch {
            cancelledByUser = true
            settingsStore.setPaused(false)
            workCoordinator.cancel()
            repository.resetInFlightToQueued()
            _events.emit(UiEvent.Snackbar("Batch stopped. Saved queue preserved."))
        }
    }

    fun retryFailed() {
        viewModelScope.launch {
            val resetCount = repository.resetFailedToQueued()
            if (resetCount == 0) {
                _events.emit(UiEvent.Snackbar("No failed URLs to retry."))
                return@launch
            }
            _events.emit(UiEvent.Snackbar("Re-queued $resetCount failed URL${if (resetCount == 1) "" else "s"}"))
            if (credentialsStore.current().isConfigured && !uiState.value.isBatchActive) {
                cancelledByUser = false
                settingsStore.setPaused(false)
                workCoordinator.startOrResumeSmart()
            }
        }
    }

    fun retrySingleItem(id: Long) {
        viewModelScope.launch {
            repository.resetItemToQueued(id)
            if (credentialsStore.current().isConfigured &&
                !uiState.value.isBatchActive &&
                !settingsStore.current().isPaused
            ) {
                cancelledByUser = false
                workCoordinator.startOrResumeSmart()
                _events.emit(UiEvent.Snackbar("Retrying URL now…"))
            } else {
                _events.emit(UiEvent.Snackbar("Moved back to queue"))
            }
        }
    }

    fun removeItem(id: Long) {
        viewModelScope.launch {
            localState.update { state ->
                state.copy(
                    selectedDetailItemId = if (state.selectedDetailItemId == id) null else state.selectedDetailItemId,
                    selectedQueueIds = state.selectedQueueIds - id,
                    selectedHistoryIds = state.selectedHistoryIds - id
                )
            }
            repository.deleteById(id)
            val remainingPending = repository.countByStatus(ArchiveStatus.QUEUED) +
                repository.countByStatus(ArchiveStatus.SUBMITTING) +
                repository.countByStatus(ArchiveStatus.PROCESSING)
            if (remainingPending == 0 && uiState.value.isBatchActive) {
                cancelledByUser = true
                settingsStore.setPaused(false)
                workCoordinator.cancel()
            }
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            localState.update { it.copy(showHistoryCleanSheet = false) }
            val removed = repository.deleteCompleted()
            if (removed > 0) {
                _events.emit(UiEvent.Snackbar("Cleared $removed saved record${if (removed == 1) "" else "s"}", isSuccess = true))
            } else {
                _events.emit(UiEvent.Snackbar("No saved records to clear."))
            }
        }
    }

    fun requestClearAllHistory() {
        localState.update {
            it.copy(
                showHistoryCleanSheet = false,
                showClearHistoryDialog = true
            )
        }
    }

    fun dismissClearAllHistory() {
        localState.update { it.copy(showClearHistoryDialog = false) }
    }

    fun confirmClearAllHistory() {
        viewModelScope.launch {
            cancelledByUser = true
            workCoordinator.cancel()
            settingsStore.setPaused(false)
            repository.clearAll()
            localState.update {
                it.copy(
                    showClearHistoryDialog = false,
                    showHistoryCleanSheet = false,
                    isHistorySelectionMode = false,
                    selectedHistoryIds = emptySet(),
                    selectedDetailItemId = null
                )
            }
            _events.emit(UiEvent.Snackbar("All history cleared"))
        }
    }

    fun openCredentialsSheet() {
        localState.update {
            it.copy(
                showCredentialsSheet = true,
                verificationState = KeyVerificationState.Idle
            )
        }
    }

    fun dismissCredentialsSheet() {
        localState.update {
            it.copy(
                showCredentialsSheet = false,
                verificationState = KeyVerificationState.Idle
            )
        }
    }

    fun verifyCredentials(accessKey: String, secretKey: String) {
        viewModelScope.launch {
            localState.update { it.copy(verificationState = KeyVerificationState.Verifying) }
            val candidate = S3Credentials(accessKey = accessKey.trim(), secretKey = secretKey.trim())
            when (val result = apiClient.verifyCredentials(candidate)) {
                is CredentialsVerifyResult.Valid -> {
                    localState.update {
                        it.copy(verificationState = KeyVerificationState.Verified(result.summary))
                    }
                }
                is CredentialsVerifyResult.Invalid -> {
                    localState.update {
                        it.copy(verificationState = KeyVerificationState.Failed(result.reason))
                    }
                }
            }
        }
    }

    fun saveCredentials(accessKey: String, secretKey: String) {
        val candidate = S3Credentials(accessKey = accessKey.trim(), secretKey = secretKey.trim())
        if (!candidate.hasValidFormat) {
            localState.update {
                it.copy(
                    verificationState = KeyVerificationState.Failed(
                        "Keys must be 8–128 alphanumeric characters (letters, digits, '-', '_')."
                    )
                )
            }
            return
        }
        credentialsStore.save(candidate.accessKey, candidate.secretKey)
        localState.update {
            it.copy(
                showCredentialsSheet = false,
                verificationState = KeyVerificationState.Idle
            )
        }
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar("S3 keys encrypted & saved", isSuccess = true))
        }
    }

    fun clearCredentials() {
        credentialsStore.clear()
        localState.update { it.copy(verificationState = KeyVerificationState.Idle) }
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar("Stored S3 keys cleared"))
        }
    }

    fun openSettingsSheet() {
        localState.update { it.copy(showSettingsSheet = true) }
    }

    fun dismissSettingsSheet() {
        localState.update { it.copy(showSettingsSheet = false) }
    }

    fun setCooldownSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsStore.setCooldownSeconds(seconds)
        }
    }

    fun setMaxConcurrency(lanes: Int) {
        viewModelScope.launch {
            settingsStore.setMaxConcurrency(lanes)
        }
    }

    fun applySpeedPreset(cooldownSeconds: Int, maxConcurrency: Int, smartAutoPace: Boolean = true) {
        viewModelScope.launch {
            settingsStore.setSpeedPreset(cooldownSeconds, maxConcurrency, smartAutoPace)
        }
    }

    fun setSmartAutoPace(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setSmartAutoPace(enabled)
        }
    }

    fun setCaptureScreenshot(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setCaptureScreenshot(enabled)
        }
    }

    fun setDelayWbAvailability(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setDelayWbAvailability(enabled)
        }
    }

    fun setCaptureErrorPages(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setCaptureErrorPages(enabled)
        }
    }

    fun setCaptureOutlinks(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setCaptureOutlinks(enabled)
        }
    }

    fun setSkipFirstArchive(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setSkipFirstArchive(enabled)
        }
    }

    fun setSkipRecentlyArchived(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setSkipRecentlyArchived(enabled)
        }
    }

    fun setStripTrackingParams(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setStripTrackingParams(enabled)
        }
    }

    fun openExportSheet() {
        if (uiState.value.allItems.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("History is empty — nothing to export yet."))
            }
            return
        }
        localState.update { it.copy(showExportSheet = true) }
    }

    fun dismissExportSheet() {
        localState.update { it.copy(showExportSheet = false) }
    }

    fun notifyMessage(message: String, isSuccess: Boolean = false) {
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar(message, isSuccess = isSuccess))
        }
    }

    companion object {
        private const val HOURS_24_MS = 24 * 3_600_000L
        const val KEEP_LATEST_DEFAULT = 20
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = container.archiveRepository,
                credentialsStore = container.credentialsStore,
                settingsStore = container.settingsStore,
                apiClient = container.spn2ApiClient,
                cdxApiClient = container.cdxApiClient,
                workCoordinator = container.batchWorkCoordinator
            ) as T
        }
    }
}
