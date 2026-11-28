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

enum class QueueFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    ARCHIVED("Archived"),
    FAILED("Failed")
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
    val allItems: List<ArchiveItemEntity> = emptyList(),
    val filteredItems: List<ArchiveItemEntity> = emptyList(),
    val selectedFilter: QueueFilter = QueueFilter.ALL,
    val inputText: String = "",
    val detectedInputUrls: List<String> = emptyList(),
    val credentials: S3Credentials = S3Credentials(),
    val settings: BatchSettings = BatchSettings(),
    val workStatus: BatchWorkStatus = BatchWorkStatus(),
    val showCredentialsSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showExportSheet: Boolean = false,
    val verificationState: KeyVerificationState = KeyVerificationState.Idle
) {
    val totalCount: Int get() = allItems.size
    val queuedCount: Int get() = allItems.count { it.status == ArchiveStatus.QUEUED }
    val inFlightCount: Int get() = allItems.count {
        it.status == ArchiveStatus.SUBMITTING || it.status == ArchiveStatus.PROCESSING
    }
    val archivedCount: Int get() = allItems.count { it.status == ArchiveStatus.ARCHIVED }
    val failedCount: Int get() = allItems.count { it.status == ArchiveStatus.FAILED }
    val resolvedCount: Int get() = archivedCount + failedCount
    val hasPendingWork: Boolean get() = queuedCount > 0 || inFlightCount > 0
    val isBatchActive: Boolean get() = workStatus.isRunning || workStatus.isEnqueued
    val progressFraction: Float
        get() = if (totalCount == 0) 0f else (resolvedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

private data class LocalEditorState(
    val inputText: String = "",
    val selectedFilter: QueueFilter = QueueFilter.ALL,
    val showCredentialsSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showExportSheet: Boolean = false,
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
    private var lastReportedWorkerError: String? = null

    val uiState: StateFlow<MainUiState> = combine(
        repository.allItems,
        credentialsStore.credentials,
        settingsStore.settings,
        workCoordinator.workStatus,
        localState
    ) { items, credentials, settings, workStatus, editor ->
        val filtered = when (editor.selectedFilter) {
            QueueFilter.ALL -> items
            QueueFilter.ACTIVE -> items.filter {
                it.status == ArchiveStatus.QUEUED ||
                    it.status == ArchiveStatus.SUBMITTING ||
                    it.status == ArchiveStatus.PROCESSING
            }
            QueueFilter.ARCHIVED -> items.filter { it.status == ArchiveStatus.ARCHIVED }
            QueueFilter.FAILED -> items.filter { it.status == ArchiveStatus.FAILED }
        }

        val detected = UrlParser.extractUrls(editor.inputText)

        MainUiState(
            allItems = items,
            filteredItems = filtered,
            selectedFilter = editor.selectedFilter,
            inputText = editor.inputText,
            detectedInputUrls = detected,
            credentials = credentials,
            settings = settings,
            workStatus = workStatus,
            showCredentialsSheet = editor.showCredentialsSheet,
            showSettingsSheet = editor.showSettingsSheet,
            showExportSheet = editor.showExportSheet,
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
                    } else if (!settingsStore.current().isPaused) {
                        val queuedLeft = repository.countByStatus(ArchiveStatus.QUEUED)
                        val archived = repository.countByStatus(ArchiveStatus.ARCHIVED)
                        if (queuedLeft == 0 && archived > 0) {
                            _events.emit(UiEvent.BatchCompletedHaptic)
                            _events.emit(
                                UiEvent.Snackbar(
                                    message = "Batch complete · $archived snapshots archived",
                                    isSuccess = true
                                )
                            )
                        }
                    }
                }
                if (currentlyRunning) {
                    lastReportedWorkerError = null
                }
                wasRunningPreviously = currentlyRunning
            }
        }
    }

    fun onInputTextChanged(text: String) {
        localState.update { it.copy(inputText = text) }
    }

    fun onFilterSelected(filter: QueueFilter) {
        localState.update { it.copy(selectedFilter = filter) }
    }

    fun addDetectedUrlsToQueue() {
        val raw = localState.value.inputText
        val extracted = UrlParser.extractUrls(raw)
        if (extracted.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("No valid http:// or https:// URLs detected."))
            }
            return
        }

        viewModelScope.launch {
            val result = repository.enqueueUrls(extracted)
            localState.update { it.copy(inputText = "") }
            val message = when {
                result.addedCount > 0 && result.duplicateCount > 0 ->
                    "Added ${result.addedCount} URLs (${result.duplicateCount} duplicates skipped)"
                result.addedCount > 0 ->
                    "Added ${result.addedCount} URL${if (result.addedCount == 1) "" else "s"} to queue"
                else ->
                    "All ${result.duplicateCount} URLs are already in your queue"
            }
            _events.emit(UiEvent.Snackbar(message, isSuccess = result.addedCount > 0))
        }
    }

    fun onSharedTextReceived(sharedText: String) {
        val extracted = UrlParser.extractUrls(sharedText)
        if (extracted.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("Shared text contained no valid http/https links."))
            }
            return
        }
        viewModelScope.launch {
            val result = repository.enqueueUrls(extracted)
            val msg = if (result.addedCount > 0) {
                "Shared ${result.addedCount} URL${if (result.addedCount == 1) "" else "s"} into archive queue"
            } else {
                "Shared URL already in queue"
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = result.addedCount > 0))
        }
    }

    fun importUrlsFromFileText(content: String) {
        val extracted = UrlParser.extractUrls(content)
        if (extracted.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("No valid URLs found in the selected file."))
            }
            return
        }
        viewModelScope.launch {
            val result = repository.enqueueUrls(extracted)
            val msg = when {
                result.addedCount > 0 && result.duplicateCount > 0 ->
                    "Imported ${result.addedCount} URLs (${result.duplicateCount} duplicates skipped)"
                result.addedCount > 0 ->
                    "Imported ${result.addedCount} URL${if (result.addedCount == 1) "" else "s"}"
                else ->
                    "All imported URLs were already queued"
            }
            _events.emit(UiEvent.Snackbar(msg, isSuccess = result.addedCount > 0))
        }
    }

    suspend fun buildExportCsv(): String {
        val items = repository.getAllSnapshot()
        return ExportFormatter.toCsv(items)
    }

    suspend fun buildExportText(): String {
        val items = repository.getAllSnapshot()
        return ExportFormatter.toPlainText(items)
    }

    fun startBatch() {
        viewModelScope.launch {
            if (!credentialsStore.current().isConfigured) {
                openCredentialsSheet()
                _events.emit(UiEvent.Snackbar("Add your Archive.org S3 keys before starting."))
                return@launch
            }
            val queued = repository.countByStatus(ArchiveStatus.QUEUED)
            if (queued == 0) {
                _events.emit(UiEvent.Snackbar("No queued URLs to archive."))
                return@launch
            }
            settingsStore.setPaused(false)
            workCoordinator.startOrResume()
        }
    }

    fun pauseBatch() {
        viewModelScope.launch {
            settingsStore.setPaused(true)
            _events.emit(UiEvent.Snackbar("Pausing batch after current step…"))
        }
    }

    fun resumeBatch() {
        startBatch()
    }

    fun cancelBatch() {
        viewModelScope.launch {
            settingsStore.setPaused(false)
            workCoordinator.cancel()
            repository.resetInFlightToQueued()
            _events.emit(UiEvent.Snackbar("Batch cancelled. Queued URLs preserved."))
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
                settingsStore.setPaused(false)
                workCoordinator.startOrResume()
            }
        }
    }

    fun retrySingleItem(id: Long) {
        viewModelScope.launch {
            repository.resetItemToQueued(id)
            _events.emit(UiEvent.Snackbar("URL moved back to queue"))
        }
    }

    fun removeItem(id: Long) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            val removed = repository.deleteCompleted()
            if (removed > 0) {
                _events.emit(UiEvent.Snackbar("Cleared $removed archived snapshot${if (removed == 1) "" else "s"}"))
            }
        }
    }

    fun clearAllQueue() {
        viewModelScope.launch {
            workCoordinator.cancel()
            settingsStore.setPaused(false)
            repository.clearAll()
            _events.emit(UiEvent.Snackbar("Archive queue cleared"))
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
            _events.emit(UiEvent.Snackbar("S3 credentials encrypted & saved on-device", isSuccess = true))
        }
    }

    fun clearCredentials() {
        credentialsStore.clear()
        localState.update { it.copy(verificationState = KeyVerificationState.Idle) }
        viewModelScope.launch {
            _events.emit(UiEvent.Snackbar("Stored S3 credentials cleared"))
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

    fun openExportSheet() {
        if (uiState.value.allItems.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Snackbar("Queue is empty — nothing to export yet."))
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
