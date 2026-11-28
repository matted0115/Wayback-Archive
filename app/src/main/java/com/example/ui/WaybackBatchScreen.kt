package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.ui.components.CredentialsBottomSheet
import com.example.ui.components.ExportFormatSheet
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.ThumbControlDock
import com.example.ui.components.TopHeaderBar
import com.example.ui.theme.WaybackTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_IMPORT_BYTES = 5 * 1024 * 1024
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

    // Observe one-shot snackbars & batch completion haptics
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

    // Android 15 runtime POST_NOTIFICATIONS launcher before launching Foreground Service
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

    // Import .txt or .csv via Storage Access Framework (zero storage permissions needed)
    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val content = readTextFromUri(context, uri)
                if (content != null) {
                    viewModel.importUrlsFromFileText(content)
                } else {
                    viewModel.notifyMessage("Unable to read selected file.")
                }
            }
        }
    }

    // Export .csv via SAF CreateDocument
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.buildExportCsv()
                val ok = writeTextToUri(context, uri, csv)
                viewModel.notifyMessage(
                    message = if (ok) "Exported archive results to CSV" else "Failed to write CSV file",
                    isSuccess = ok
                )
            }
        }
    }

    // Export .txt via SAF CreateDocument
    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val txt = viewModel.buildExportText()
                val ok = writeTextToUri(context, uri, txt)
                viewModel.notifyMessage(
                    message = if (ok) "Exported archive results to TXT" else "Failed to write TXT file",
                    isSuccess = ok
                )
            }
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
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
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
                    onOpenSettings = viewModel::openSettingsSheet
                )
            },
            bottomBar = {
                ThumbControlDock(
                    uiState = uiState,
                    onInputTextChanged = viewModel::onInputTextChanged,
                    onAddUrls = viewModel::addDetectedUrlsToQueue,
                    onImportFile = {
                        importDocumentLauncher.launch(
                            arrayOf(
                                "text/plain",
                                "text/csv",
                                "text/comma-separated-values",
                                "application/csv"
                            )
                        )
                    },
                    onExportResults = viewModel::openExportSheet,
                    onOpenSettings = viewModel::openSettingsSheet,
                    onStartBatch = startBatchWithNotificationCheck,
                    onPauseBatch = viewModel::pauseBatch,
                    onResumeBatch = startBatchWithNotificationCheck,
                    onCancelBatch = viewModel::cancelBatch,
                    onRetryFailed = viewModel::retryFailed
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = uiState.totalCount == 0,
                    transitionSpec = {
                        fadeIn(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) togetherWith fadeOut()
                    },
                    label = "queue_content_state",
                    modifier = Modifier.weight(1f)
                ) { isEmpty ->
                    if (isEmpty) {
                        EmptyQueueState(
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            QueueFilterStrip(
                                selectedFilter = uiState.selectedFilter,
                                archivedCount = uiState.archivedCount,
                                onSelectFilter = viewModel::onFilterSelected,
                                onClearCompleted = viewModel::clearCompleted
                            )

                            if (uiState.filteredItems.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No ${uiState.selectedFilter.label.lowercase()} URLs in queue.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = ext.textMuted
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("archive_queue_list"),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 6.dp,
                                        bottom = 16.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(
                                        items = uiState.filteredItems,
                                        key = { it.id }
                                    ) { item ->
                                        ArchiveQueueCard(
                                            item = item,
                                            onCopySnapshot = { snapshotUrl ->
                                                copyToClipboard(context, snapshotUrl)
                                                viewModel.notifyMessage(
                                                    "Snapshot link copied to clipboard",
                                                    isSuccess = true
                                                )
                                            },
                                            onOpenSnapshot = { snapshotUrl ->
                                                val opened = openExternalUrl(context, snapshotUrl)
                                                if (!opened) {
                                                    viewModel.notifyMessage("No browser found to open link.")
                                                }
                                            },
                                            onRetryItem = viewModel::retrySingleItem,
                                            onRemoveItem = viewModel::removeItem,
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
            }
        }
    }

    // Credentials Setup / Management Bottom Sheet
    if (uiState.showCredentialsSheet) {
        CredentialsBottomSheet(
            currentCredentials = uiState.credentials,
            verificationState = uiState.verificationState,
            onDismiss = viewModel::dismissCredentialsSheet,
            onVerify = viewModel::verifyCredentials,
            onSave = viewModel::saveCredentials,
            onClear = viewModel::clearCredentials,
            onOpenS3Portal = {
                openExternalUrl(context, ARCHIVE_S3_PORTAL_URL)
            }
        )
    }

    // SPN2 Engine Options & Cooldown Slider Bottom Sheet
    if (uiState.showSettingsSheet) {
        SettingsBottomSheet(
            settings = uiState.settings,
            onDismiss = viewModel::dismissSettingsSheet,
            onCooldownChanged = viewModel::setCooldownSeconds,
            onCaptureOutlinksChanged = viewModel::setCaptureOutlinks,
            onSkipFirstArchiveChanged = viewModel::setSkipFirstArchive
        )
    }

    // Export Format Bottom Sheet (.csv / .txt)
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
}

@Composable
private fun QueueFilterStrip(
    selectedFilter: QueueFilter,
    archivedCount: Int,
    onSelectFilter: (QueueFilter) -> Unit,
    onClearCompleted: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(QueueFilter.entries) { filter ->
                val isSelected = filter == selectedFilter
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectFilter(filter)
                    },
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("filter_${filter.name.lowercase()}"),
                    shape = CircleShape,
                    color = if (isSelected) ext.cyanContainer else ext.surfaceObsidian,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) ext.cyanAccent.copy(alpha = 0.65f) else ext.hairlineBorder
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) ext.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (archivedCount > 0) {
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClearCompleted()
                },
                modifier = Modifier
                    .padding(start = 8.dp)
                    .height(38.dp)
                    .testTag("clear_done_button"),
                shape = CircleShape,
                color = ext.surfaceObsidian,
                border = BorderStroke(1.dp, ext.hairlineBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.clear_completed_action),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.clear_completed_action),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyQueueState(modifier: Modifier = Modifier) {
    val ext = WaybackTheme.extendedColors

    Column(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, ext.hairlineBorder)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = R.drawable.img_archive_vault_1795825104661),
                    contentDescription = "Wayback archive vault visual",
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
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
                                )
                            )
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = stringResource(R.string.empty_queue_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.empty_queue_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Wayback Snapshot URL", text))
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

private suspend fun readTextFromUri(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readNBytes(MAX_IMPORT_BYTES)
                bytes.toString(Charsets.UTF_8)
            }
        }.getOrNull()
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
