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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.LiveStatusStrip
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.SideModeRail
import com.example.ui.components.ThumbControlDock
import com.example.ui.components.ToolsView
import com.example.ui.components.TopHeaderBar
import com.example.ui.theme.WaybackTheme
import com.example.worker.BatchArchiveWorker
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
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
        enabled = uiState.isQueueSelectionMode ||
            uiState.isHistorySelectionMode ||
            uiState.activeTab == AppTab.HISTORY ||
            uiState.activeTab == AppTab.TOOLS
    ) {
        when {
            uiState.isQueueSelectionMode -> viewModel.exitQueueSelectionMode()
            uiState.isHistorySelectionMode -> viewModel.exitHistorySelectionMode()
            else -> viewModel.selectTab(AppTab.ARCHIVE)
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

    val exportCdxUnarchivedTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val txt = viewModel.getUnarchivedCdxUrlsText()
                if (txt.isBlank()) {
                    viewModel.notifyMessage("No unarchived URLs to export.")
                    return@launch
                }
                val ok = writeTextToUri(context, uri, txt)
                val count = txt.lineSequence().count { it.isNotBlank() }
                viewModel.notifyMessage(
                    message = if (ok) "Exported $count unarchived URL${if (count == 1) "" else "s"} to TXT" else "Failed to write TXT file",
                    isSuccess = ok
                )
            }
        }
    }

    val exportCdxCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.buildCdxExportCsv()
                val ok = writeTextToUri(context, uri, csv)
                viewModel.notifyMessage(
                    message = if (ok) "Exported CDX report to CSV" else "Failed to write CSV file",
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

    val handleCopyUnarchivedCdx: () -> Unit = {
        val text = viewModel.getUnarchivedCdxUrlsText()
        if (text.isBlank()) {
            viewModel.notifyMessage("No unarchived URLs to copy.")
        } else {
            copyToClipboard(context, text)
            val count = text.lineSequence().count { it.isNotBlank() }
            viewModel.notifyMessage(
                message = "Copied $count unarchived URL${if (count == 1) "" else "s"} to clipboard",
                isSuccess = true
            )
        }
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

    val handlePasteHarvesterClipboard: () -> Unit = {
        val pasted = readFromClipboard(context)
        if (!pasted.isNullOrBlank()) {
            viewModel.onHarvesterUrlChanged(pasted.trim())
        } else {
            viewModel.notifyMessage("Clipboard is empty.")
        }
    }

    val handleCopyHarvestedUrls: () -> Unit = {
        val text = viewModel.getHarvestedUrlsText()
        if (text.isBlank()) {
            viewModel.notifyMessage("No harvested URLs to copy.")
        } else {
            copyToClipboard(context, text)
            val count = text.lineSequence().count { it.isNotBlank() }
            viewModel.notifyMessage(
                message = "Copied $count harvested URL${if (count == 1) "" else "s"} to clipboard",
                isSuccess = true
            )
        }
    }

    val handleOpenUrl: (String) -> Unit = { url ->
        val opened = openExternalUrl(context, url)
        if (!opened) {
            viewModel.notifyMessage("No browser found to open link.")
        }
    }

    val handleShareUrl: (String) -> Unit = { url ->
        val shared = shareExternalText(context, url)
        if (!shared) {
            copyToClipboard(context, url)
            viewModel.notifyMessage("Copied to clipboard", isSuccess = true)
        }
    }

    val launchImportFile: () -> Unit = {
        importDocumentLauncher.launch(
            arrayOf(
                "text/*",
                "application/csv",
                "application/octet-stream"
            )
        )
    }

    val handleCopyAllSavedSnapshots: () -> Unit = {
        val text = viewModel.getSavedSnapshotsText()
        if (text.isBlank()) {
            viewModel.notifyMessage("No archived snapshot links to copy yet.")
        } else {
            copyToClipboard(context, text)
            val count = text.lineSequence().count { it.isNotBlank() }
            viewModel.notifyMessage(
                message = "Copied $count saved Wayback link${if (count == 1) "" else "s"}",
                isSuccess = true
            )
        }
    }

    val isWarningGlow = uiState.isBatchActive && (
        uiState.workStatus.phase == BatchArchiveWorker.PHASE_RATE_LIMITED ||
            uiState.workStatus.phase == BatchArchiveWorker.PHASE_WAITING_SLOT ||
            uiState.workStatus.phase == BatchArchiveWorker.PHASE_WAITING_NETWORK
        )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isLandscapeOrWide = maxWidth >= 600.dp && maxWidth > maxHeight

        // Subtle atmospheric OLED top prism wash (pure #000000 everywhere below)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val primaryGlow = when {
                isWarningGlow -> ext.amberAccent.copy(alpha = 0.12f)
                uiState.isBatchActive -> ext.cyanAccent.copy(alpha = 0.14f)
                else -> ext.indigoAccent.copy(alpha = 0.10f)
            }
            val secondaryGlow = when {
                isWarningGlow -> ext.amberAccent.copy(alpha = 0.05f)
                uiState.isBatchActive -> ext.emeraldAccent.copy(alpha = 0.09f)
                else -> ext.cyanAccent.copy(alpha = 0.07f)
            }
            val r1 = size.width * 0.78f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.20f, -r1 * 0.25f),
                    radius = r1
                ),
                radius = r1,
                center = Offset(size.width * 0.20f, -r1 * 0.25f)
            )
            val r2 = size.width * 0.68f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.88f, -r2 * 0.20f),
                    radius = r2
                ),
                radius = r2,
                center = Offset(size.width * 0.88f, -r2 * 0.20f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isLandscapeOrWide) Modifier.displayCutoutPadding() else Modifier)
        ) {
            if (isLandscapeOrWide) {
                SideModeRail(
                    activeTab = uiState.activeTab,
                    pendingCount = uiState.queuedCount + uiState.workingCount,
                    totalHistoryCount = uiState.totalCount,
                    isWorking = uiState.isBatchActive || uiState.workingCount > 0,
                    onSelectTab = viewModel::selectTab
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!isLandscapeOrWide) Modifier.widthIn(max = 680.dp) else Modifier),
                    containerColor = Color.Transparent,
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
                            compact = isLandscapeOrWide
                        )
                    },
                    bottomBar = {
                        if (!isLandscapeOrWide) {
                            BottomModeSwitcher(
                                activeTab = uiState.activeTab,
                                pendingCount = uiState.queuedCount + uiState.workingCount,
                                totalHistoryCount = uiState.totalCount,
                                isWorking = uiState.isBatchActive || uiState.workingCount > 0,
                                onSelectTab = viewModel::selectTab
                            )
                        }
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
                                        isLandscape = isLandscapeOrWide,
                                        onJumpToHistoryFilter = viewModel::openHistoryWithFilter,
                                        onItemClick = viewModel::openItemDetail,
                                        onItemLongPress = viewModel::enterQueueSelectionMode,
                                        onToggleQueueSelection = viewModel::toggleQueueSelection,
                                        onEnterQueueSelectionMode = { viewModel.enterQueueSelectionMode(null) },
                                        onSelectAllQueue = viewModel::selectAllQueueItems,
                                        onExitQueueSelectionMode = viewModel::exitQueueSelectionMode,
                                        onDeleteSelectedQueue = viewModel::deleteSelectedQueueItems,
                                        onClearAllQueue = viewModel::clearAllQueueItems,
                                        onCopySnapshot = handleCopyUrl,
                                        onOpenSnapshot = handleOpenUrl,
                                        onCopyJobId = handleCopyJobId,
                                        onRetryItem = viewModel::retrySingleItem,
                                        onRemoveItem = viewModel::removeItem,
                                        onInputTextChanged = viewModel::onInputTextChanged,
                                        onPasteClipboard = handlePasteClipboard,
                                        onAddUrls = viewModel::addDetectedUrlsToQueue,
                                        onImportFile = launchImportFile,
                                        onOpenToolsCdx = {
                                            viewModel.selectToolsSubTab(ToolsSubTab.CDX_CHECKER)
                                            viewModel.selectTab(AppTab.TOOLS)
                                        },
                                        onOpenSettings = viewModel::openSettingsSheet,
                                        onToggleCaptureScreenshot = viewModel::setCaptureScreenshot,
                                        onToggleCaptureOutlinks = viewModel::setCaptureOutlinks,
                                        onToggleStripTracking = viewModel::setStripTrackingParams,
                                        onToggleDelayWbAvailability = viewModel::setDelayWbAvailability,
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
                                        onCopyJobId = handleCopyJobId,
                                        onToggleDomainFilter = viewModel::onToggleHistoryDomainFilter,
                                        isLandscape = isLandscapeOrWide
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
                                        onCopyUnarchivedCdx = handleCopyUnarchivedCdx,
                                        onExportUnarchivedCdxTxt = {
                                            exportCdxUnarchivedTxtLauncher.launch("wayback-unarchived-${exportTimestamp()}.txt")
                                        },
                                        onExportCdxCsv = {
                                            exportCdxCsvLauncher.launch("wayback-cdx-${exportTimestamp()}.csv")
                                        },
                                        onRetryCdxErrors = viewModel::retryCdxErrors,
                                        onClearCdxResults = viewModel::clearCdxResults,
                                        onHarvesterUrlChanged = viewModel::onHarvesterUrlChanged,
                                        onPasteHarvesterClipboard = handlePasteHarvesterClipboard,
                                        onHarvesterSameDomainChanged = viewModel::onHarvesterSameDomainChanged,
                                        onHarvesterPathFilterChanged = viewModel::onHarvesterPathFilterChanged,
                                        onRunLinkHarvest = viewModel::runLinkHarvest,
                                        onCancelLinkHarvest = viewModel::cancelLinkHarvest,
                                        onQueueHarvestedUrls = viewModel::queueHarvestedUrls,
                                        onSendHarvestedToCdx = viewModel::sendHarvestedToCdx,
                                        onCopyHarvestedUrls = handleCopyHarvestedUrls,
                                        onClearHarvesterResults = viewModel::clearHarvesterResults,
                                        onRefreshLiveServer = viewModel::refreshLiveServerOverview,
                                        onManualJobIdChanged = viewModel::onManualJobIdChanged,
                                        onLookupManualJob = viewModel::lookupManualServerJob,
                                        onOpenCredentials = viewModel::openCredentialsSheet,
                                        onCopyUrl = handleCopyUrl,
                                        onOpenUrl = handleOpenUrl,
                                        onCopyJobId = handleCopyJobId,
                                        isLandscape = isLandscapeOrWide
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val detailItem = uiState.selectedDetailItem
    if (detailItem != null) {
        ItemDetailBottomSheet(
            item = detailItem,
            position = uiState.itemPositions[detailItem.id] ?: 0,
            totalCount = uiState.totalCount,
            onDismiss = viewModel::dismissItemDetail,
            onCopyUrl = handleCopyUrl,
            onOpenUrl = handleOpenUrl,
            onShareUrl = handleShareUrl,
            onRetryItem = viewModel::retrySingleItem,
            onRemoveItem = viewModel::removeItem,
            onCopyJobId = handleCopyJobId,
            onInspectCdx = viewModel::inspectUrlInCdx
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
            onEngineModeChanged = viewModel::setEngineMode,
            onPowerModeChanged = viewModel::setPowerMode,
            onDomainInterleavingChanged = viewModel::setDomainInterleaving,
            onAutoRetryFailedOnceChanged = viewModel::setAutoRetryFailedOnce,
            onCooldownChanged = viewModel::setCooldownSeconds,
            onConcurrencyChanged = viewModel::setMaxConcurrency,
            onApplySpeedPreset = viewModel::applySpeedPreset,
            onSmartAutoPaceChanged = viewModel::setSmartAutoPace,
            onCaptureScreenshotChanged = viewModel::setCaptureScreenshot,
            onDelayWbAvailabilityChanged = viewModel::setDelayWbAvailability,
            onCaptureErrorPagesChanged = viewModel::setCaptureErrorPages,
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
            onCopyAllSaved = {
                viewModel.dismissExportSheet()
                handleCopyAllSavedSnapshots()
            },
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
    isLandscape: Boolean,
    onJumpToHistoryFilter: (HistoryFilter) -> Unit,
    onItemClick: (Long) -> Unit,
    onItemLongPress: (Long) -> Unit,
    onToggleQueueSelection: (Long) -> Unit,
    onEnterQueueSelectionMode: () -> Unit,
    onSelectAllQueue: () -> Unit,
    onExitQueueSelectionMode: () -> Unit,
    onDeleteSelectedQueue: () -> Unit,
    onClearAllQueue: () -> Unit,
    onCopySnapshot: (String) -> Unit,
    onOpenSnapshot: (String) -> Unit,
    onCopyJobId: (String) -> Unit,
    onRetryItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onInputTextChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onAddUrls: () -> Unit,
    onImportFile: () -> Unit,
    onOpenToolsCdx: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleCaptureScreenshot: (Boolean) -> Unit,
    onToggleCaptureOutlinks: (Boolean) -> Unit,
    onToggleStripTracking: (Boolean) -> Unit,
    onToggleDelayWbAvailability: (Boolean) -> Unit,
    onStartBatch: () -> Unit,
    onPauseBatch: () -> Unit,
    onResumeBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onRetryFailed: () -> Unit
) {
    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left scrollable controls pane (Status strip + Input & Transport Dock)
            Column(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.totalCount > 0) {
                    LiveStatusStrip(
                        uiState = uiState,
                        onJumpToHistoryFilter = onJumpToHistoryFilter
                    )
                }

                ArchiveDockOrSelectionBar(
                    uiState = uiState,
                    horizontalPadding = 0.dp,
                    onExitQueueSelectionMode = onExitQueueSelectionMode,
                    onDeleteSelectedQueue = onDeleteSelectedQueue,
                    onInputTextChanged = onInputTextChanged,
                    onPasteClipboard = onPasteClipboard,
                    onAddUrls = onAddUrls,
                    onImportFile = onImportFile,
                    onOpenSettings = onOpenSettings,
                    onToggleCaptureScreenshot = onToggleCaptureScreenshot,
                    onToggleCaptureOutlinks = onToggleCaptureOutlinks,
                    onToggleStripTracking = onToggleStripTracking,
                    onToggleDelayWbAvailability = onToggleDelayWbAvailability,
                    onStartBatch = onStartBatch,
                    onPauseBatch = onPauseBatch,
                    onResumeBatch = onResumeBatch,
                    onCancelBatch = onCancelBatch,
                    onRetryFailed = onRetryFailed
                )
            }

            // Right full-height Queue pane
            Column(
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxHeight()
            ) {
                AnimatedVisibility(
                    visible = uiState.activeQueueItems.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    AnimatedContent(
                        targetState = uiState.isQueueSelectionMode,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "queue_command_bar_land",
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) { selecting ->
                        if (selecting) {
                            QueueSelectionHeaderBar(
                                selectedCount = uiState.selectedQueueIds.size,
                                totalQueueCount = uiState.activeQueueItems.size,
                                onSelectAll = onSelectAllQueue,
                                onExit = onExitQueueSelectionMode
                            )
                        } else {
                            QueueQuickActionBar(
                                queueCount = uiState.activeQueueItems.size,
                                workingCount = uiState.workingCount,
                                onEnterSelectMode = onEnterQueueSelectionMode,
                                onClearAllQueue = onClearAllQueue
                            )
                        }
                    }
                }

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
                            compact = true,
                            onPasteClipboard = onPasteClipboard,
                            onImportFile = onImportFile,
                            onOpenToolsCdx = onOpenToolsCdx,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("archive_queue_list"),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            items(
                                items = uiState.activeQueueItems,
                                key = { it.id },
                                contentType = { "archive_card" }
                            ) { item ->
                                val isSelected = item.id in uiState.selectedQueueIds
                                ArchiveQueueCard(
                                    item = item,
                                    position = uiState.itemPositions[item.id] ?: 0,
                                    totalCount = uiState.totalCount,
                                    onCardClick = {
                                        if (uiState.isQueueSelectionMode) {
                                            onToggleQueueSelection(item.id)
                                        } else {
                                            onItemClick(item.id)
                                        }
                                    },
                                    onCardLongPress = {
                                        if (uiState.isQueueSelectionMode) {
                                            onToggleQueueSelection(item.id)
                                        } else {
                                            onItemLongPress(item.id)
                                        }
                                    },
                                    selectionMode = uiState.isQueueSelectionMode,
                                    isSelected = isSelected,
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
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Sleek single-strip live batch HUD (only visible once URLs exist)
            AnimatedVisibility(
                visible = uiState.totalCount > 0,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                LiveStatusStrip(
                    uiState = uiState,
                    onJumpToHistoryFilter = onJumpToHistoryFilter,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Queue Command Bar: single-click Clear Queue + Multi-Select Delete
            AnimatedVisibility(
                visible = uiState.activeQueueItems.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                AnimatedContent(
                    targetState = uiState.isQueueSelectionMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "queue_command_bar",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                ) { selecting ->
                    if (selecting) {
                        QueueSelectionHeaderBar(
                            selectedCount = uiState.selectedQueueIds.size,
                            totalQueueCount = uiState.activeQueueItems.size,
                            onSelectAll = onSelectAllQueue,
                            onExit = onExitQueueSelectionMode
                        )
                    } else {
                        QueueQuickActionBar(
                            queueCount = uiState.activeQueueItems.size,
                            workingCount = uiState.workingCount,
                            onEnterSelectMode = onEnterQueueSelectionMode,
                            onClearAllQueue = onClearAllQueue
                        )
                    }
                }
            }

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
                        compact = false,
                        onPasteClipboard = onPasteClipboard,
                        onImportFile = onImportFile,
                        onOpenToolsCdx = onOpenToolsCdx,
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
                            top = 4.dp,
                            bottom = 10.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(
                            items = uiState.activeQueueItems,
                            key = { it.id },
                            contentType = { "archive_card" }
                        ) { item ->
                            val isSelected = item.id in uiState.selectedQueueIds
                            ArchiveQueueCard(
                                item = item,
                                position = uiState.itemPositions[item.id] ?: 0,
                                totalCount = uiState.totalCount,
                                onCardClick = {
                                    if (uiState.isQueueSelectionMode) {
                                        onToggleQueueSelection(item.id)
                                    } else {
                                        onItemClick(item.id)
                                    }
                                },
                                onCardLongPress = {
                                    if (uiState.isQueueSelectionMode) {
                                        onToggleQueueSelection(item.id)
                                    } else {
                                        onItemLongPress(item.id)
                                    }
                                },
                                selectionMode = uiState.isQueueSelectionMode,
                                isSelected = isSelected,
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

            ArchiveDockOrSelectionBar(
                uiState = uiState,
                horizontalPadding = 16.dp,
                onExitQueueSelectionMode = onExitQueueSelectionMode,
                onDeleteSelectedQueue = onDeleteSelectedQueue,
                onInputTextChanged = onInputTextChanged,
                onPasteClipboard = onPasteClipboard,
                onAddUrls = onAddUrls,
                onImportFile = onImportFile,
                onOpenSettings = onOpenSettings,
                onToggleCaptureScreenshot = onToggleCaptureScreenshot,
                onToggleCaptureOutlinks = onToggleCaptureOutlinks,
                onToggleStripTracking = onToggleStripTracking,
                onToggleDelayWbAvailability = onToggleDelayWbAvailability,
                onStartBatch = onStartBatch,
                onPauseBatch = onPauseBatch,
                onResumeBatch = onResumeBatch,
                onCancelBatch = onCancelBatch,
                onRetryFailed = onRetryFailed
            )
        }
    }
}

@Composable
private fun ArchiveDockOrSelectionBar(
    uiState: MainUiState,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onExitQueueSelectionMode: () -> Unit,
    onDeleteSelectedQueue: () -> Unit,
    onInputTextChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onAddUrls: () -> Unit,
    onImportFile: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleCaptureScreenshot: (Boolean) -> Unit,
    onToggleCaptureOutlinks: (Boolean) -> Unit,
    onToggleStripTracking: (Boolean) -> Unit,
    onToggleDelayWbAvailability: (Boolean) -> Unit,
    onStartBatch: () -> Unit,
    onPauseBatch: () -> Unit,
    onResumeBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onRetryFailed: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    AnimatedContent(
        targetState = uiState.isQueueSelectionMode,
        transitionSpec = {
            fadeIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) togetherWith fadeOut()
        },
        label = "archive_bottom_dock"
    ) { selecting ->
        if (selecting) {
            val count = uiState.selectedQueueIds.size
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding),
                shape = RoundedCornerShape(20.dp),
                color = ext.surfaceObsidian,
                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExitQueueSelectionMode()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("queue_cancel_select_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.hairlineBorderStrong)
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDeleteSelectedQueue()
                        },
                        enabled = count > 0,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("queue_delete_selected_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.coralError,
                            contentColor = Color.White,
                            disabledContainerColor = ext.surfaceElevated,
                            disabledContentColor = ext.textMuted
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (count > 0) "Delete $count Selected" else "Tap URLs to Select",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            ThumbControlDock(
                uiState = uiState,
                onInputTextChanged = onInputTextChanged,
                onPasteClipboard = onPasteClipboard,
                onAddUrls = onAddUrls,
                onImportFile = onImportFile,
                onOpenSettings = onOpenSettings,
                onToggleCaptureScreenshot = onToggleCaptureScreenshot,
                onToggleCaptureOutlinks = onToggleCaptureOutlinks,
                onToggleStripTracking = onToggleStripTracking,
                onToggleDelayWbAvailability = onToggleDelayWbAvailability,
                onStartBatch = onStartBatch,
                onPauseBatch = onPauseBatch,
                onResumeBatch = onResumeBatch,
                onCancelBatch = onCancelBatch,
                onRetryFailed = onRetryFailed,
                horizontalPadding = horizontalPadding
            )
        }
    }
}

@Composable
private fun QueueQuickActionBar(
    queueCount: Int,
    workingCount: Int,
    onEnterSelectMode: () -> Unit,
    onClearAllQueue: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (workingCount > 0) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(ext.cyanAccent)
                )
            }
            Text(
                text = if (workingCount > 0) {
                    "Queue · $queueCount ($workingCount live)"
                } else {
                    "Queue · $queueCount"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onEnterSelectMode()
                },
                shape = CircleShape,
                color = ext.surfaceGlass,
                border = BorderStroke(1.dp, ext.hairlineBorderStrong),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("queue_select_mode_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckBox,
                        contentDescription = "Select queue items",
                        tint = ext.cyanAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Select",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClearAllQueue()
                },
                shape = CircleShape,
                color = ext.coralErrorContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.36f)),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("queue_clear_all_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Delete all queued URLs",
                        tint = ext.coralError,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.coralError
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueSelectionHeaderBar(
    selectedCount: Int,
    totalQueueCount: Int,
    onSelectAll: () -> Unit,
    onExit: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val allSelected = totalQueueCount > 0 && selectedCount >= totalQueueCount

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_selection_context_bar"),
        shape = RoundedCornerShape(18.dp),
        color = ext.cyanContainer.copy(alpha = 0.50f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(ext.cyanAccent.copy(alpha = 0.65f), ext.cyanAccent.copy(alpha = 0.25f))
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$selectedCount of $totalQueueCount selected",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ext.cyanAccent
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAll()
                    },
                    shape = CircleShape,
                    color = ext.surfaceGlass,
                    border = BorderStroke(1.dp, ext.hairlineBorderStrong),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("queue_select_all_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (allSelected) "None" else "All",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExit()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit queue selection",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyQueueState(
    hasHistoryItems: Boolean,
    archivedCount: Int,
    failedCount: Int,
    compact: Boolean = false,
    onPasteClipboard: () -> Unit,
    onImportFile: () -> Unit,
    onOpenToolsCdx: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 6.dp else 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 124.dp else 172.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ext.cyanAccent.copy(alpha = 0.40f),
                        ext.specularEdge,
                        ext.violetAccent.copy(alpha = 0.30f)
                    )
                )
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = R.drawable.img_prism_vault_hero_1796111699396),
                    contentDescription = "Wayback obsidian prism artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.42f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.84f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ext.cyanContainer.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "SPN2 BURST ENGINE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.cyanAccent,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (hasHistoryItems) "Queue Clear" else stringResource(R.string.empty_queue_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (hasHistoryItems) {
                            "$archivedCount archived · $failedCount failed in History"
                        } else {
                            "Paste URLs or import a .txt list — burst archiving & screenshots ready"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Quick-start interactive tiles with 48dp touch height for comfortable 480 DPI thumb reach
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HeroQuickPill(
                icon = Icons.Rounded.ContentPaste,
                label = "Paste",
                accent = ext.cyanAccent,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPasteClipboard()
                },
                modifier = Modifier.weight(1f)
            )
            HeroQuickPill(
                icon = Icons.Rounded.FileUpload,
                label = "Import .txt",
                accent = ext.emeraldAccent,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onImportFile()
                },
                modifier = Modifier.weight(1f)
            )
            HeroQuickPill(
                icon = Icons.Rounded.TravelExplore,
                label = "CDX Check",
                accent = ext.violetAccent,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenToolsCdx()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HeroQuickPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(15.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(accent.copy(alpha = 0.42f), ext.hairlineBorder)
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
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

private fun shareExternalText(context: Context, text: String): Boolean {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, "Share Wayback Snapshot")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        context.startActivity(chooser)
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
