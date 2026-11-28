package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.ArchiveQueueCard
import com.example.ui.components.BottomModeSwitcher
import com.example.ui.components.CredentialsBottomSheet
import com.example.ui.components.ExportFormatSheet
import com.example.ui.components.HistoryManageSheet
import com.example.ui.components.HistoryView
import com.example.ui.components.ItemDetailBottomSheet
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.ThumbControlDock
import com.example.ui.components.ToolsView
import com.example.ui.components.TopHeaderBar
import com.example.ui.theme.WaybackTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_IMPORT_BYTES = 20 * 1024 * 1024
private const val ARCHIVE_S3_PORTAL_URL = "https://archive.org/account/s3.php"

@Composable
fun WaybackBatchScreen(
    viewModel: MainViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = WaybackTheme.extendedColors

    BackHandler(
        enabled = uiState.isHistorySelectionMode ||
            uiState.activeTab == AppTab.HISTORY ||
            uiState.activeTab == AppTab.TOOLS
    ) {
        if (uiState.isHistorySelectionMode) {
            viewModel.exitHistorySelectionMode()
        } else {
            viewModel.selectTab(AppTab.ARCHIVE)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short
                    )
                }
                UiEvent.BatchCompletedHaptic -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startBatch()
    }

    val startBatchWithNotificationCheck: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            viewModel.startBatch()
        } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Universal SAF picker for .txt, .csv, and plain text files on Samsung One UI 7 My Files
    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val content = readTextFromUri(context, uri)
                if (content != null) {
                    viewModel.importUrlsFromFileText(content)
                } else {
                    viewModel.notifyMessage("Unable to read selected text file.")
                }
            }
        }
    }

    val importCdxDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val content = readTextFromUri(context, uri)
                if (content != null) {
                    viewModel.importCdxFileText(content)
                } else {
                    viewModel.notifyMessage("Unable to read selected text file.")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.buildExportCsv()
                val ok = writeTextToUri(context, uri, csv)
                viewModel.notifyMessage(
                    message = if (ok) "Exported history to CSV" else "Failed to write CSV file",
                    isSuccess = ok
                )
            }
        }
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val txt = viewModel.buildExportText()
                val ok = writeTextToUri(context, uri, txt)
                viewModel.notifyMessage(
                    message = if (ok) "Exported history to TXT" else "Failed to write TXT file",
                    isSuccess = ok
                )
            }
        }
    }

    val handleCopyUrl: (String) -> Unit = { url ->
        copyToClipboard(context, url)
        viewModel.notifyMessage("Copied to clipboard", isSuccess = true)
    }

    val handleCopyJobId: (String) -> Unit = { jobId ->
        copyToClipboard(context, jobId)
        val preview = if (jobId.length > 22) "${jobId.take(22)}…" else jobId
        viewModel.notifyMessage("Copied Job ID: $preview", isSuccess = true)
    }

    val handlePasteClipboard: () -> Unit = {
        val pasted = readFromClipboard(context)
        if (!pasted.isNullOrBlank()) {
            viewModel.onInputTextChanged(pasted)
        } else {
            viewModel.notifyMessage("Clipboard is empty.")
        }
    }

    val handlePasteCdxClipboard: () -> Unit = {
        val pasted = readFromClipboard(context)
        if (!pasted.isNullOrBlank()) {
            viewModel.onCdxInputChanged(pasted)
        } else {
            viewModel.notifyMessage("Clipboard is empty.")
        }
    }

    val handleOpenUrl: (String) -> Unit = { url ->
        val opened = openExternalUrl(context, url)
        if (!opened) {
            viewModel.notifyMessage("No browser found to open link.")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ext.surfaceElevated,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            topBar = {
                TopHeaderBar(
                    uiState = uiState,
                    onOpenCredentials = viewModel::openCredentialsSheet,
                    onOpenSettings = viewModel::openSettingsSheet,
                    onJumpToHistoryFilter = viewModel::openHistoryWithFilter
                )
            },
            bottomBar = {
                BottomModeSwitcher(
                    activeTab = uiState.activeTab,
                    pendingCount = uiState.queuedCount + uiState.workingCount,
                    totalHistoryCount = uiState.totalCount,
                    isWorking = uiState.isBatchActive || uiState.workingCount > 0,
                    onSelectTab = viewModel::selectTab
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            ) {
                AnimatedContent(
                    targetState = uiState.activeTab,
                    transitionSpec = {
                        fadeIn(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) togetherWith fadeOut()
                    },
                    label = "primary_tab_content"
                ) { tab ->
                    when (tab) {
                        AppTab.ARCHIVE -> {
                            ArchiveWorkspaceView(
                                uiState = uiState,
                                onItemClick = viewModel::openItemDetail,
                                onCopySnapshot = handleCopyUrl,
                                onOpenSnapshot = handleOpenUrl,
                                onCopyJobId = handleCopyJobId,
                                onRetryItem = viewModel::retrySingleItem,
                                onRemoveItem = viewModel::removeItem,
                                onInputTextChanged = viewModel::onInputTextChanged,
                                onPasteClipboard = handlePasteClipboard,
                                onAddUrls = viewModel::addDetectedUrlsToQueue,
                                onImportFile = {
                                    importDocumentLauncher.launch(
                                        arrayOf(
                                            "text/*",
                                            "application/csv",
                                            "application/octet-stream"
                                        )
                                    )
                                },
                                onOpenSettings = viewModel::openSettingsSheet,
                                onStartBatch = startBatchWithNotificationCheck,
                                onPauseBatch = viewModel::pauseBatch,
                                onResumeBatch = startBatchWithNotificationCheck,
                                onCancelBatch = viewModel::cancelBatch,
                                onRetryFailed = viewModel::retryFailed
                            )
                        }

                        AppTab.HISTORY -> {
                            HistoryView(
                                uiState = uiState,
                                onSelectFilter = viewModel::onHistoryFilterSelected,
                                onSearchChanged = viewModel::onHistorySearchChanged,
                                onItemClick = viewModel::openItemDetail,
                                onItemLongPress = viewModel::enterHistorySelectionMode,
                                onToggleSelection = viewModel::toggleHistorySelection,
                                onEnterSelectionMode = { viewModel.enterHistorySelectionMode(null) },
                                onSelectAllVisible = viewModel::selectAllVisibleHistory,
                                onSelectOlder = viewModel::selectOlderHistoryItems,
                                onExitSelectionMode = viewModel::exitHistorySelectionMode,
                                onDeleteSelected = viewModel::deleteSelectedHistoryItems,
                                onCopySnapshot = handleCopyUrl,
                                onOpenSnapshot = handleOpenUrl,
                                onRetryItem = viewModel::retrySingleItem,
                                onRemoveItem = viewModel::removeItem,
                                onRetryAllFailed = viewModel::retryFailed,
                                onExportResults = viewModel::openExportSheet,
                                onOpenCleanSheet = viewModel::openHistoryCleanSheet,
                                onCopyJobId = handleCopyJobId
                            )
                        }

                        AppTab.TOOLS -> {
                            ToolsView(
                                uiState = uiState,
                                onSelectSubTab = viewModel::selectToolsSubTab,
                                onCdxInputChanged = viewModel::onCdxInputChanged,
                                onPasteCdxClipboard = handlePasteCdxClipboard,
                                onImportCdxFile = {
                                    importCdxDocumentLauncher.launch(
                                        arrayOf(
                                            "text/*",
                                            "application/csv",
                                            "application/octet-stream"
                                        )
                                    )
                                },
                                onLoadQueueIntoCdx = viewModel::loadQueueIntoCdx,
                                onRunCdxCheck = viewModel::runCdxCheck,
                                onCancelCdxCheck = viewModel::cancelCdxCheck,
                                onCdxFilterSelected = viewModel::onCdxFilterSelected,
                                onQueueUnarchivedFromCdx = viewModel::queueUnarchivedFromCdx,
                                onClearCdxResults = viewModel::clearCdxResults,
                                onRefreshLiveServer = viewModel::refreshLiveServerOverview,
                                onManualJobIdChanged = viewModel::onManualJobIdChanged,
                                onLookupManualJob = viewModel::lookupManualServerJob,
                                onOpenCredentials = viewModel::openCredentialsSheet,
                                onCopyUrl = handleCopyUrl,
                                onOpenUrl = handleOpenUrl,
                                onCopyJobId = handleCopyJobId
                            )
                        }
                    }
                }
            }
        }
    }

    // Tap-to-inspect Item Detail Sheet
    val detailItem = uiState.selectedDetailItem
    if (detailItem != null) {
        ItemDetailBottomSheet(
            item = detailItem,
            position = uiState.itemPositions[detailItem.id] ?: 0,
            totalCount = uiState.totalCount,
            onDismiss = viewModel::dismissItemDetail,
            onCopyUrl = handleCopyUrl,
            onOpenUrl = handleOpenUrl,
            onRetryItem = viewModel::retrySingleItem,
            onRemoveItem = viewModel::removeItem,
            onCopyJobId = handleCopyJobId
        )
    }

    if (uiState.showCredentialsSheet) {
        CredentialsBottomSheet(
            currentCredentials = uiState.credentials,
            verificationState = uiState.verificationState,
            onDismiss = viewModel::dismissCredentialsSheet,
            onVerify = viewModel::verifyCredentials,
            onSave = viewModel::saveCredentials,
            onClear = viewModel::clearCredentials,
            onOpenS3Portal = { openExternalUrl(context, ARCHIVE_S3_PORTAL_URL) }
        )
    }

    if (uiState.showSettingsSheet) {
        SettingsBottomSheet(
            settings = uiState.settings,
            onDismiss = viewModel::dismissSettingsSheet,
            onCooldownChanged = viewModel::setCooldownSeconds,
            onConcurrencyChanged = viewModel::setMaxConcurrency,
            onApplySpeedPreset = viewModel::applySpeedPreset,
            onSmartAutoPaceChanged = viewModel::setSmartAutoPace,
            onStripTrackingParamsChanged = viewModel::setStripTrackingParams,
            onCaptureOutlinksChanged = viewModel::setCaptureOutlinks,
            onSkipFirstArchiveChanged = viewModel::setSkipFirstArchive,
            onSkipRecentlyArchivedChanged = viewModel::setSkipRecentlyArchived
        )
    }

    if (uiState.showHistoryCleanSheet) {
        HistoryManageSheet(
            totalCount = uiState.totalCount,
            archivedCount = uiState.archivedCount,
            failedCount = uiState.failedCount,
            olderThan24hCount = uiState.olderThan24hCount,
            olderBeyondLatest20Count = uiState.olderBeyondLatest20Count,
            onDismiss = viewModel::dismissHistoryCleanSheet,
            onEnterManualSelect = { viewModel.enterHistorySelectionMode(null) },
            onDeleteOlderKeepingLatest = { viewModel.deleteOlderKeepingLatest() },
            onDeleteOlderThan24h = { viewModel.deleteOlderThanHours(24) },
            onDeleteSavedOnly = viewModel::clearCompleted,
            onDeleteFailedOnly = viewModel::deleteFailedItems,
            onRequestClearAll = viewModel::requestClearAllHistory
        )
    }

    if (uiState.showExportSheet) {
        ExportFormatSheet(
            totalCount = uiState.totalCount,
            archivedCount = uiState.archivedCount,
            onDismiss = viewModel::dismissExportSheet,
            onExportCsv = {
                viewModel.dismissExportSheet()
                exportCsvLauncher.launch("wayback-batch-${exportTimestamp()}.csv")
            },
            onExportTxt = {
                viewModel.dismissExportSheet()
                exportTxtLauncher.launch("wayback-batch-${exportTimestamp()}.txt")
            }
        )
    }

    if (uiState.showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClearAllHistory,
            containerColor = ext.surfaceObsidian,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Clear all history?",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = "This stops any active batch and removes all ${uiState.totalCount} saved records from local storage. Export first if you want a backup.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmClearAllHistory,
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text(
                        text = "Clear All",
                        color = ext.coralError
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissClearAllHistory) {
                    Text(
                        text = "Cancel",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )
    }
}

@Composable
private fun ArchiveWorkspaceView(
    uiState: MainUiState,
    onItemClick: (Long) -> Unit,
    onCopySnapshot: (String) -> Unit,
    onOpenSnapshot: (String) -> Unit,
    onCopyJobId: (String) -> Unit,
    onRetryItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onInputTextChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onAddUrls: () -> Unit,
    onImportFile: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartBatch: () -> Unit,
    onPauseBatch: () -> Unit,
    onResumeBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onRetryFailed: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (uiState.activeQueueItems.isEmpty()) {
                EmptyQueueState(
                    hasHistoryItems = uiState.totalCount > 0,
                    archivedCount = uiState.archivedCount,
                    failedCount = uiState.failedCount,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("archive_queue_list"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = uiState.activeQueueItems,
                        key = { it.id }
                    ) { item ->
                        ArchiveQueueCard(
                            item = item,
                            position = uiState.itemPositions[item.id] ?: 0,
                            totalCount = uiState.totalCount,
                            onCardClick = { onItemClick(item.id) },
                            onCopySnapshot = onCopySnapshot,
                            onOpenSnapshot = onOpenSnapshot,
                            onRetryItem = onRetryItem,
                            onRemoveItem = onRemoveItem,
                            onCopyJobId = onCopyJobId,
                            activeWorkStatus = uiState.workStatus,
                            modifier = Modifier.animateItem(
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        )
                    }
                }
            }
        }

        ThumbControlDock(
            uiState = uiState,
            onInputTextChanged = onInputTextChanged,
            onPasteClipboard = onPasteClipboard,
            onAddUrls = onAddUrls,
            onImportFile = onImportFile,
            onOpenSettings = onOpenSettings,
            onStartBatch = onStartBatch,
            onPauseBatch = onPauseBatch,
            onResumeBatch = onResumeBatch,
            onCancelBatch = onCancelBatch,
            onRetryFailed = onRetryFailed
        )
    }
}

@Composable
private fun EmptyQueueState(
    hasHistoryItems: Boolean,
    archivedCount: Int,
    failedCount: Int,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors

    Column(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, ext.hairlineBorder)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = R.drawable.img_archive_vault_1795825104661),
                    contentDescription = "Wayback archive vault artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
                                )
                            )
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = if (hasHistoryItems) "Queue Clear" else stringResource(R.string.empty_queue_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = if (hasHistoryItems) {
                "$archivedCount saved and $failedCount failed in History. Paste links or import a .txt file below."
            } else {
                stringResource(R.string.empty_queue_body)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Wayback URL", text))
}

private fun readFromClipboard(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
}

private fun openExternalUrl(context: Context, url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return false
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

/**
 * Decodes .txt / .csv files seamlessly across UTF-8 (with or without BOM),
 * UTF-16LE, and UTF-16BE (common on Windows Notepad & Bengali text editors).
 */
private suspend fun readTextFromUri(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readNBytes(MAX_IMPORT_BYTES)
                decodeTextWithBomDetection(bytes)
            }
        }.getOrNull()
    }

private fun decodeTextWithBomDetection(bytes: ByteArray): String {
    if (bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    ) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2) {
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
        }
        if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
        }
    }
    return String(bytes, Charsets.UTF_8)
}

private suspend fun writeTextToUri(context: Context, uri: Uri, content: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

private fun exportTimestamp(): String {
    return SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
}
