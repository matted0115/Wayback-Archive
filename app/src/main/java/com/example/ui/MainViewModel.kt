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
import com.example.data.network.CredentialsVerifyResult
import com.example.data.network.Spn2ApiClient
import com.example.data.repository.ArchiveRepository
import com.example.data.util.ExportFormatter
import com.example.data.util.UrlParser
import com.example.worker.BatchWorkCoordinator
import com.example.worker.BatchWorkStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    ARCHIVE,
    HISTORY
}

enum class HistoryFilter(val label: String) {
    ALL("All"),
    WORKING("Working"),
    SUCCESSFUL("Saved"),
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

data class MainUiState(
    val activeTab: AppTab = AppTab.ARCHIVE,
    val allItems: List<ArchiveItemEntity> = emptyList(),
    val itemPositions: Map<Long, Int> = emptyMap(),
    val activeQueueItems: List<ArchiveItemEntity> = emptyList(),
    val historyItems: List<ArchiveItemEntity> = emptyList(),
    val selectedDetailItem: ArchiveItemEntity? = null,
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val historySearchQuery: String = "",
    val inputText: String = "",
    val detectedInputUrls: List<String> = emptyList(),
    val cleanedTrackingCount: Int = 0,
    val credentials: S3Credentials = S3Credentials(),
    val settings: BatchSettings = BatchSettings(),
    val workStatus: BatchWorkStatus = BatchWorkStatus(),
    val showCredentialsSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showExportSheet: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val verificationState: KeyVerificationState = KeyVerificationState.Idle
) {
    val totalCount: Int get() = allItems.size
    val queuedCount: Int get() = allItems.count { it.status == ArchiveStatus.QUEUED }
    val workingCount: Int get() = allItems.count {
        it.status == ArchiveStatus.SUBMITTING || it.status == ArchiveStatus.PROCESSING
    }
    val archivedCount: Int get() = allItems.count { it.status == ArchiveStatus.ARCHIVED }
    val failedCount: Int get() = allItems.count { it.status == ArchiveStatus.FAILED }
    val resolvedCount: Int get() = archivedCount + failedCount
    val hasPendingWork: Boolean get() = queuedCount > 0 || workingCount > 0
    val isBatchActive: Boolean get() = workStatus.isRunning || workStatus.isEnqueued
    val progressFraction: Float
        get() = if (totalCount == 0) 0f else (resolvedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

private data class LocalEditorState(
    val activeTab: AppTab = AppTab.ARCHIVE,
    val inputText: String = "",
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val historySearchQuery: String = "",
    val selectedDetailItemId: Long? = null,
    val showCredentialsSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showExportSheet: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val verificationState: KeyVerificationState = KeyVerificationState.Idle
)

class MainViewModel(
    private val repository: ArchiveRepository,
    private val credentialsStore: CredentialsStore,
    private val settingsStore: SettingsStore,
    private val apiClient: Spn2ApiClient,
    private val workCoordinator: BatchWorkCoordinator
) : ViewModel() {

    private val localState = MutableStateFlow(
        LocalEditorState(
            showCredentialsSheet = !credentialsStore.current().isConfigured
        )
    )

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var wasRunningPreviously = false
    private var cancelledByUser = false
    private var lastReportedWorkerError: String? = null

    val uiState: StateFlow<MainUiState> = combine(
        repository.allItems,
        credentialsStore.credentials,
        settingsStore.settings,
        workCoordinator.workStatus,
        localState
    ) { items, credentials, settings, workStatus, editor ->
        // Compute stable 1-based queue position from chronological insertion order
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
            inputText = editor.inputText,
            detectedInputUrls = parsedInput.urls,
            cleanedTrackingCount = parsedInput.cleanedTrackingCount,
            credentials = credentials,
            settings = settings,
            workStatus = workStatus,
            showCredentialsSheet = editor.showCredentialsSheet,
            showSettingsSheet = editor.showSettingsSheet,
            showExportSheet = editor.showExportSheet,
            showClearHistoryDialog = editor.showClearHistoryDialog,
            verificationState = editor.verificationState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(
            credentials = credentialsStore.current(),
            showCredentialsSheet = !credentialsStore.current().isConfigured
        )
    )

    init {
        observeWorkerCompletion()
    }

    private fun observeWorkerCompletion() {
        viewModelScope.launch {
            workCoordinator.workStatus.collect { status ->
                val currentlyRunning = status.isRunning
                if (wasRunningPreviously && !currentlyRunning) {
                    val err = status.lastError
                    if (!err.isNullOrBlank() && err != lastReportedWorkerError) {
                        lastReportedWorkerError = err
                        _events.emit(UiEvent.Snackbar(err))
                    } else if (!cancelledByUser && !settingsStore.current().isPaused) {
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
        localState.update { it.copy(activeTab = tab) }
    }

    fun openHistoryWithFilter(filter: HistoryFilter) {
        localState.update { it.copy(activeTab = AppTab.HISTORY, historyFilter = filter) }
    }

    fun onHistoryFilterSelected(filter: HistoryFilter) {
        localState.update { it.copy(historyFilter = filter) }
    }

    fun onHistorySearchChanged(query: String) {
        localState.update { it.copy(historySearchQuery = query) }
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
            workCoordinator.startOrResume()
        }
    }

    fun pauseBatch() {
        viewModelScope.launch {
            settingsStore.setPaused(true)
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
                workCoordinator.startOrResume()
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
                workCoordinator.startOrResume()
                _events.emit(UiEvent.Snackbar("Retrying URL now…"))
            } else {
                _events.emit(UiEvent.Snackbar("Moved back to queue"))
            }
        }
    }

    fun removeItem(id: Long) {
        viewModelScope.launch {
            if (localState.value.selectedDetailItemId == id) {
                localState.update { it.copy(selectedDetailItemId = null) }
            }
            repository.deleteById(id)
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            val removed = repository.deleteCompleted()
            if (removed > 0) {
                _events.emit(UiEvent.Snackbar("Cleared $removed saved record${if (removed == 1) "" else "s"}"))
            }
        }
    }

    fun requestClearAllHistory() {
        localState.update { it.copy(showClearHistoryDialog = true) }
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
                    selectedDetailItemId = null
                )
            }
            _events.emit(UiEvent.Snackbar("History cleared"))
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

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = container.archiveRepository,
                credentialsStore = container.credentialsStore,
                settingsStore = container.settingsStore,
                apiClient = container.spn2ApiClient,
                workCoordinator = container.batchWorkCoordinator
            ) as T
        }
    }
}
