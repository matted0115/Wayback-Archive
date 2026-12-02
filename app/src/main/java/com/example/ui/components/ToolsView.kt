package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.CdxLookupResult
import com.example.data.network.ServerLiveOverview
import com.example.data.network.ServerTaskSnapshot
import com.example.ui.CdxResultFilter
import com.example.ui.MainUiState
import com.example.ui.ToolsSubTab
import com.example.ui.ToolsUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ToolsView(
    uiState: MainUiState,
    onSelectSubTab: (ToolsSubTab) -> Unit,
    onCdxInputChanged: (String) -> Unit,
    onPasteCdxClipboard: () -> Unit,
    onImportCdxFile: () -> Unit,
    onLoadQueueIntoCdx: () -> Unit,
    onRunCdxCheck: () -> Unit,
    onCancelCdxCheck: () -> Unit,
    onCdxFilterSelected: (CdxResultFilter) -> Unit,
    onQueueUnarchivedFromCdx: () -> Unit,
    onCopyUnarchivedCdx: () -> Unit,
    onExportUnarchivedCdxTxt: () -> Unit,
    onExportCdxCsv: () -> Unit,
    onRetryCdxErrors: () -> Unit,
    onClearCdxResults: () -> Unit,
    onHarvesterUrlChanged: (String) -> Unit,
    onPasteHarvesterClipboard: () -> Unit,
    onHarvesterSameDomainChanged: (Boolean) -> Unit,
    onHarvesterPathFilterChanged: (String) -> Unit,
    onRunLinkHarvest: () -> Unit,
    onCancelLinkHarvest: () -> Unit,
    onQueueHarvestedUrls: () -> Unit,
    onSendHarvestedToCdx: () -> Unit,
    onCopyHarvestedUrls: () -> Unit,
    onClearHarvesterResults: () -> Unit,
    onRefreshLiveServer: () -> Unit,
    onManualJobIdChanged: (String) -> Unit,
    onLookupManualJob: () -> Unit,
    onOpenCredentials: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopyJobId: (String) -> Unit = onCopyUrl,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val tools = uiState.tools

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Sub-mode switcher: CDX Check | Harvester | SPN2 Live
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp),
            shape = RoundedCornerShape(16.dp),
            color = ext.surfaceGlass,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ToolsSubTabPill(
                    icon = Icons.Rounded.TravelExplore,
                    label = ToolsSubTab.CDX_CHECKER.label,
                    selected = tools.subTab == ToolsSubTab.CDX_CHECKER,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSubTab(ToolsSubTab.CDX_CHECKER)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tools_subtab_cdx")
                )
                ToolsSubTabPill(
                    icon = Icons.Rounded.Hub,
                    label = ToolsSubTab.HARVESTER.label,
                    selected = tools.subTab == ToolsSubTab.HARVESTER,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSubTab(ToolsSubTab.HARVESTER)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tools_subtab_harvester")
                )
                ToolsSubTabPill(
                    icon = Icons.Rounded.Dns,
                    label = ToolsSubTab.SERVER_STATUS.label,
                    selected = tools.subTab == ToolsSubTab.SERVER_STATUS,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSubTab(ToolsSubTab.SERVER_STATUS)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tools_subtab_server")
                )
            }
        }

        AnimatedContent(
            targetState = tools.subTab,
            transitionSpec = {
                fadeIn(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) togetherWith fadeOut()
            },
            label = "tools_subtab_content",
            modifier = Modifier.weight(1f)
        ) { subTab ->
            when (subTab) {
                ToolsSubTab.CDX_CHECKER -> CdxCheckerPanel(
                    tools = tools,
                    hasQueuedItems = uiState.activeQueueItems.isNotEmpty(),
                    isLandscape = isLandscape,
                    onInputChanged = onCdxInputChanged,
                    onPasteClipboard = onPasteCdxClipboard,
                    onImportFile = onImportCdxFile,
                    onLoadQueue = onLoadQueueIntoCdx,
                    onRunCheck = onRunCdxCheck,
                    onCancelCheck = onCancelCdxCheck,
                    onFilterSelected = onCdxFilterSelected,
                    onQueueUnarchived = onQueueUnarchivedFromCdx,
                    onCopyUnarchived = onCopyUnarchivedCdx,
                    onExportUnarchivedTxt = onExportUnarchivedCdxTxt,
                    onExportCsv = onExportCdxCsv,
                    onRetryErrors = onRetryCdxErrors,
                    onClearResults = onClearCdxResults,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = onOpenUrl
                )

                ToolsSubTab.HARVESTER -> LinkHarvesterPanel(
                    tools = tools,
                    isLandscape = isLandscape,
                    onUrlChanged = onHarvesterUrlChanged,
                    onPasteClipboard = onPasteHarvesterClipboard,
                    onSameDomainChanged = onHarvesterSameDomainChanged,
                    onPathFilterChanged = onHarvesterPathFilterChanged,
                    onRunHarvest = onRunLinkHarvest,
                    onCancelHarvest = onCancelLinkHarvest,
                    onQueueHarvested = onQueueHarvestedUrls,
                    onSendToCdx = onSendHarvestedToCdx,
                    onCopyAll = onCopyHarvestedUrls,
                    onClearResults = onClearHarvesterResults,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = onOpenUrl
                )

                ToolsSubTab.SERVER_STATUS -> Spn2ServerPanel(
                    tools = tools,
                    isConfigured = uiState.credentials.isConfigured,
                    isLandscape = isLandscape,
                    onRefresh = onRefreshLiveServer,
                    onManualJobIdChanged = onManualJobIdChanged,
                    onLookupManualJob = onLookupManualJob,
                    onOpenCredentials = onOpenCredentials,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = onOpenUrl,
                    onCopyJobId = onCopyJobId
                )
            }
        }
    }
}

@Composable
private fun ToolsSubTabPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val bg by animateColorAsState(
        targetValue = if (selected) ext.cyanContainer else Color.Transparent,
        label = "subtab_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) ext.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "subtab_fg"
    )

    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = if (selected) BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.4f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CdxCheckerPanel(
    tools: ToolsUiState,
    hasQueuedItems: Boolean,
    isLandscape: Boolean,
    onInputChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onImportFile: () -> Unit,
    onLoadQueue: () -> Unit,
    onRunCheck: () -> Unit,
    onCancelCheck: () -> Unit,
    onFilterSelected: (CdxResultFilter) -> Unit,
    onQueueUnarchived: () -> Unit,
    onCopyUnarchived: () -> Unit,
    onExportUnarchivedTxt: () -> Unit,
    onExportCsv: () -> Unit,
    onRetryErrors: () -> Unit,
    onClearResults: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CdxInputCard(
                    tools = tools,
                    hasQueuedItems = hasQueuedItems,
                    onInputChanged = onInputChanged,
                    onPasteClipboard = onPasteClipboard,
                    onImportFile = onImportFile,
                    onLoadQueue = onLoadQueue,
                    onRunCheck = onRunCheck,
                    onCancelCheck = onCancelCheck
                )
                if (tools.cdxResults.isNotEmpty()) {
                    CdxSummaryControls(
                        tools = tools,
                        onFilterSelected = onFilterSelected,
                        onQueueUnarchived = onQueueUnarchived,
                        onCopyUnarchived = onCopyUnarchived,
                        onExportUnarchivedTxt = onExportUnarchivedTxt,
                        onExportCsv = onExportCsv,
                        onRetryErrors = onRetryErrors,
                        onClearResults = onClearResults
                    )
                }
            }

            if (tools.cdxResults.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ext.surfaceGlass,
                        border = BorderStroke(
                            1.dp,
                            Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
                        )
                    ) {
                        Text(
                            text = "Paste URLs on the left and tap Check Wayback CDX to inspect archive coverage.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        .testTag("cdx_checker_list"),
                    contentPadding = PaddingValues(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    itemsIndexed(
                        items = tools.filteredCdxResults,
                        key = { idx, it -> "${idx}_${it::class.simpleName}_${it.queryUrl}" }
                    ) { _, result ->
                        CdxResultCard(
                            result = result,
                            onCopyUrl = onCopyUrl,
                            onOpenUrl = onOpenUrl
                        )
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("cdx_checker_list"),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "cdx_input_card") {
            CdxInputCard(
                tools = tools,
                hasQueuedItems = hasQueuedItems,
                onInputChanged = onInputChanged,
                onPasteClipboard = onPasteClipboard,
                onImportFile = onImportFile,
                onLoadQueue = onLoadQueue,
                onRunCheck = onRunCheck,
                onCancelCheck = onCancelCheck
            )
        }

        if (tools.cdxResults.isNotEmpty()) {
            item(key = "cdx_summary") {
                CdxSummaryControls(
                    tools = tools,
                    onFilterSelected = onFilterSelected,
                    onQueueUnarchived = onQueueUnarchived,
                    onCopyUnarchived = onCopyUnarchived,
                    onExportUnarchivedTxt = onExportUnarchivedTxt,
                    onExportCsv = onExportCsv,
                    onRetryErrors = onRetryErrors,
                    onClearResults = onClearResults
                )
            }

            itemsIndexed(
                items = tools.filteredCdxResults,
                key = { idx, it -> "${idx}_${it::class.simpleName}_${it.queryUrl}" }
            ) { _, result ->
                CdxResultCard(
                    result = result,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = onOpenUrl
                )
            }
        }
    }
}

@Composable
private fun CdxInputCard(
    tools: ToolsUiState,
    hasQueuedItems: Boolean,
    onInputChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onImportFile: () -> Unit,
    onLoadQueue: () -> Unit,
    onRunCheck: () -> Unit,
    onCancelCheck: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
        )
    ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wayback CDX Availability Check",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Smart anti-429 paced lookup — check huge lists safely before archiving.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (tools.cdxDetectedUrls.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = ext.cyanContainer,
                                border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "${tools.cdxDetectedUrls.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.cyanAccent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = tools.cdxInputText,
                        onValueChange = onInputChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp, max = 120.dp)
                            .testTag("cdx_url_input"),
                        placeholder = {
                            Text(
                                text = "Paste URLs (one per line or comma-separated)…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textMuted
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            focusedBorderColor = ext.cyanAccent,
                            unfocusedBorderColor = ext.hairlineBorderStrong,
                            cursorColor = ext.cyanAccent
                        ),
                        trailingIcon = {
                            if (tools.cdxInputText.isNotEmpty()) {
                                IconButton(
                                    onClick = { onInputChanged("") },
                                    modifier = Modifier.testTag("cdx_clear_input_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear CDX input",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onPasteClipboard,
                                    modifier = Modifier.testTag("cdx_paste_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = "Paste URLs",
                                        tint = ext.cyanAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmallToolChip(
                            icon = Icons.Rounded.FileUpload,
                            label = "Import .txt",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onImportFile()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cdx_import_txt_button")
                        )
                        SmallToolChip(
                            icon = Icons.AutoMirrored.Rounded.ListAlt,
                            label = "Load Queue",
                            enabled = hasQueuedItems,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onLoadQueue()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cdx_load_queue_button")
                        )
                    }

                    if (tools.cdxIsChecking) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val pct = if (tools.cdxTotalCount > 0) {
                                (tools.cdxCheckedCount * 100 / tools.cdxTotalCount).coerceIn(0, 100)
                            } else {
                                0
                            }
                            val progress = if (tools.cdxTotalCount > 0) {
                                (tools.cdxCheckedCount.toFloat() / tools.cdxTotalCount.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ArchiveTelemetryRing(
                                    progress = progress,
                                    percentText = "$pct%",
                                    isActive = true,
                                    size = 48.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Scanning CDX index · ${tools.cdxCheckedCount}/${tools.cdxTotalCount}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.cyanAccent
                                    )
                                    ActiveCaptureShimmerBar(
                                        accentColor = ext.cyanAccent,
                                        secondaryColor = ext.emeraldAccent
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onCancelCheck()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("cdx_stop_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.coralError)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Stop Check",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRunCheck()
                            },
                            enabled = tools.cdxDetectedUrls.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cdx_run_check_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.cyanAccent,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = ext.surfaceElevated,
                                disabledContentColor = ext.textMuted
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (tools.cdxDetectedUrls.isNotEmpty()) {
                                    "Check ${tools.cdxDetectedUrls.size} URL${if (tools.cdxDetectedUrls.size == 1) "" else "s"} on CDX"
                                } else {
                                    "Check Wayback CDX"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
        }
    }
}

@Composable
private fun CdxSummaryControls(
    tools: ToolsUiState,
    onFilterSelected: (CdxResultFilter) -> Unit,
    onQueueUnarchived: () -> Unit,
    onCopyUnarchived: () -> Unit,
    onExportUnarchivedTxt: () -> Unit,
    onExportCsv: () -> Unit,
    onRetryErrors: () -> Unit,
    onClearResults: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Archived",
                            value = tools.cdxArchivedCount.toString(),
                            accent = ext.emeraldAccent,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Not Archived",
                            value = tools.cdxNotArchivedCount.toString(),
                            accent = ext.amberAccent,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Errors",
                            value = tools.cdxErrorCount.toString(),
                            accent = if (tools.cdxErrorCount > 0) ext.coralError else ext.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    AnimatedVisibility(
                        visible = tools.cdxNotArchivedCount > 0 && !tools.cdxIsChecking,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onQueueUnarchived()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("cdx_queue_unarchived_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.emeraldAccent,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Queue ${tools.cdxNotArchivedCount} Unarchived URL${if (tools.cdxNotArchivedCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // One-tap Copy & Export actions for Non-Archived URLs + full CSV report
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SmallToolChip(
                                    icon = Icons.Rounded.ContentCopy,
                                    label = "Copy Unarchived",
                                    accentColor = ext.cyanAccent,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCopyUnarchived()
                                    },
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .testTag("cdx_copy_unarchived_button")
                                )
                                SmallToolChip(
                                    icon = Icons.Rounded.FileDownload,
                                    label = "Export .txt",
                                    accentColor = ext.emeraldAccent,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onExportUnarchivedTxt()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cdx_export_unarchived_txt_button")
                                )
                                SmallToolChip(
                                    icon = Icons.Rounded.Description,
                                    label = "CSV",
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onExportCsv()
                                    },
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .testTag("cdx_export_csv_button")
                                )
                            }
                        }
                    }

                    // Full CSV export shortcut when all results are archived
                    AnimatedVisibility(
                        visible = tools.cdxNotArchivedCount == 0 && tools.cdxResults.isNotEmpty() && !tools.cdxIsChecking,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        SmallToolChip(
                            icon = Icons.Rounded.FileDownload,
                            label = "Export CDX Report (.csv)",
                            accentColor = ext.cyanAccent,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExportCsv()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cdx_export_csv_all_button")
                        )
                    }

                    // One-tap retry for any errored CDX lookups
                    AnimatedVisibility(
                        visible = tools.cdxErrorCount > 0 && !tools.cdxIsChecking,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRetryErrors()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("cdx_retry_errors_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ext.amberAccent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.amberAccent)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Retry ${tools.cdxErrorCount} Failed Lookup${if (tools.cdxErrorCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val visibleFilters = CdxResultFilter.entries.filter { f ->
                            f != CdxResultFilter.ERRORS || tools.cdxErrorCount > 0
                        }
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(visibleFilters) { filter ->
                                val selected = tools.cdxFilter == filter
                                val filterAccent = if (filter == CdxResultFilter.ERRORS) ext.coralError else ext.cyanAccent
                                val filterBg = if (filter == CdxResultFilter.ERRORS) ext.coralErrorContainer else ext.cyanContainer
                                Surface(
                                    onClick = { onFilterSelected(filter) },
                                    shape = CircleShape,
                                    color = if (selected) filterBg else ext.surfaceGlass,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) filterAccent.copy(alpha = 0.58f) else ext.hairlineBorderStrong
                                    ),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 13.dp)
                                    ) {
                                        Text(
                                            text = filter.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) filterAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClearResults()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cdx_clear_results_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear CDX results",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
    }
}

@Composable
private fun CdxResultCard(
    result: CdxLookupResult,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val (accent, badgeLabel, icon) = when (result) {
        is CdxLookupResult.Archived -> Triple(ext.emeraldAccent, "Archived", Icons.Rounded.CheckCircle)
        is CdxLookupResult.NotArchived -> Triple(ext.amberAccent, "Not Archived", Icons.AutoMirrored.Rounded.HelpOutline)
        is CdxLookupResult.Error -> Triple(ext.coralError, "Error", Icons.Rounded.ErrorOutline)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }

                if (result is CdxLookupResult.Archived) {
                    Text(
                        text = "HTTP ${result.httpStatusCode}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = ext.textMuted
                    )
                }
            }

            Text(
                text = result.queryUrl,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            when (result) {
                is CdxLookupResult.Archived -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Latest · ${result.formattedDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emeraldAccent,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                            IconButton(
                                onClick = { onCopyUrl(result.snapshotUrl) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy snapshot URL",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onOpenUrl(result.snapshotUrl) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open Wayback snapshot",
                                    tint = ext.cyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                is CdxLookupResult.NotArchived -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Not archived yet in Wayback CDX index.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onCopyUrl(result.queryUrl) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy unarchived URL",
                                tint = ext.amberAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                is CdxLookupResult.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = result.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.coralError,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onCopyUrl(result.queryUrl) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy URL",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Spn2ServerPanel(
    tools: ToolsUiState,
    isConfigured: Boolean,
    isLandscape: Boolean,
    onRefresh: () -> Unit,
    onManualJobIdChanged: (String) -> Unit,
    onLookupManualJob: () -> Unit,
    onOpenCredentials: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopyJobId: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val overview: ServerLiveOverview? = tools.serverOverview
    val tasks = overview?.recentTasks.orEmpty()

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Spn2ServerHeaderCard(
                    tools = tools,
                    isConfigured = isConfigured,
                    overview = overview,
                    onRefresh = onRefresh,
                    onOpenCredentials = onOpenCredentials
                )
                Spn2ManualJobCard(
                    tools = tools,
                    onManualJobIdChanged = onManualJobIdChanged,
                    onLookupManualJob = onLookupManualJob,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = onOpenUrl,
                    onCopyJobId = onCopyJobId
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight()
                    .testTag("spn2_server_list"),
                contentPadding = PaddingValues(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (tasks.isNotEmpty()) {
                    item(key = "recent_tasks_header") {
                        Text(
                            text = "Recent & Pending Server Tasks (${tasks.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    items(
                        items = tasks,
                        key = { it.jobId }
                    ) { task ->
                        ServerTaskCard(
                            task = task,
                            onCopyUrl = onCopyUrl,
                            onOpenUrl = onOpenUrl,
                            onCopyJobId = onCopyJobId
                        )
                    }
                } else {
                    item(key = "no_recent_tasks_land") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ext.surfaceGlass,
                            border = BorderStroke(
                                1.dp,
                                Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
                            )
                        ) {
                            Text(
                                text = if (overview != null) {
                                    "No recent SPN2 job IDs found locally yet. Once you run a batch, live server progress and pending captures appear here."
                                } else {
                                    "Tap Refresh on the left to inspect live SPN2 server slots and recent tasks."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("spn2_server_list"),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "server_header_card") {
            Spn2ServerHeaderCard(
                tools = tools,
                isConfigured = isConfigured,
                overview = overview,
                onRefresh = onRefresh,
                onOpenCredentials = onOpenCredentials
            )
        }

        item(key = "manual_job_lookup") {
            Spn2ManualJobCard(
                tools = tools,
                onManualJobIdChanged = onManualJobIdChanged,
                onLookupManualJob = onLookupManualJob,
                onCopyUrl = onCopyUrl,
                onOpenUrl = onOpenUrl,
                onCopyJobId = onCopyJobId
            )
        }

        if (tasks.isNotEmpty()) {
            item(key = "recent_tasks_header") {
                Text(
                    text = "Recent & Pending Server Tasks (${tasks.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            items(
                items = tasks,
                key = { it.jobId }
            ) { task ->
                ServerTaskCard(
                    task = task,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = onOpenUrl,
                    onCopyJobId = onCopyJobId
                )
            }
        } else if (overview != null && !tools.serverIsLoading) {
            item(key = "no_recent_tasks") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ext.surfaceGlass,
                    border = BorderStroke(
                        1.dp,
                        Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
                    )
                ) {
                    Text(
                        text = "No recent SPN2 job IDs found locally yet. Once you run a batch, live server progress and pending captures appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Spn2ServerHeaderCard(
    tools: ToolsUiState,
    isConfigured: Boolean,
    overview: ServerLiveOverview?,
    onRefresh: () -> Unit,
    onOpenCredentials: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val isServerActive = (overview?.userSlots?.processing ?: 0) > 0 || tools.serverIsLoading
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = if (isServerActive) {
                    listOf(ext.cyanAccent.copy(alpha = 0.58f), ext.cyanAccent.copy(alpha = 0.16f))
                } else {
                    listOf(ext.specularEdge, ext.hairlineBorder)
                }
            )
        )
    ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isServerActive) {
                                Modifier.ambientRadialGlow(
                                    color = ext.cyanAccent,
                                    alpha = 0.13f,
                                    centerXFraction = 0.2f,
                                    centerYFraction = 0.2f
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live SPN2 Server Monitor",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val updatedText = overview?.let {
                                "Updated ${formatTimeHms(it.refreshedAtMs)}"
                            } ?: "Query live slots, quota & pending tasks via your S3 keys"
                            Text(
                                text = updatedText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isConfigured) onRefresh() else onOpenCredentials()
                            },
                            enabled = !tools.serverIsLoading,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.cyanAccent,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("server_refresh_button")
                        ) {
                            if (tools.serverIsLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isConfigured) "Refresh" else "Set Keys",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val errorText = overview?.errorMessage
                    if (!errorText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.coralErrorContainer,
                            border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.coralError,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    val slots = overview?.userSlots
                    val sys = overview?.systemStatus
                    if (slots != null || sys != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "Processing",
                                value = slots?.processing?.toString() ?: "—",
                                accent = ext.cyanAccent,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Free Slots",
                                value = slots?.available?.toString() ?: "—",
                                accent = ext.emeraldAccent,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Cluster",
                                value = sys?.let { if (it.isHealthy) "Online" else "Busy" } ?: "—",
                                accent = if (sys?.isHealthy == true) ext.emeraldAccent else ext.amberAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (slots?.dailyCaptures != null && slots.dailyCapturesLimit != null && slots.dailyCapturesLimit > 0) {
                            val used = slots.dailyCaptures
                            val limit = slots.dailyCapturesLimit
                            val frac = (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Daily SPN2 Quota",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "$used / $limit used",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = ext.cyanAccent
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(ext.surfaceElevated)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(ext.cyanAccent)
                                    )
                                }
                            }
                        }

                        if (tools.serverSyncedCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = ext.emeraldAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Synced ${tools.serverSyncedCount} completed server snapshot${if (tools.serverSyncedCount == 1) "" else "s"} to History",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.emeraldAccent
                                )
                            }
                        }
                    }
        }
    }
}

@Composable
private fun Spn2ManualJobCard(
    tools: ToolsUiState,
    onManualJobIdChanged: (String) -> Unit,
    onLookupManualJob: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopyJobId: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
        )
    ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Inspect Specific SPN2 Job ID",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = tools.manualJobIdInput,
                            onValueChange = onManualJobIdChanged,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_job_id_input"),
                            placeholder = {
                                Text(
                                    text = "spn2-xxxxxxxx…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.background,
                                unfocusedContainerColor = MaterialTheme.colorScheme.background,
                                focusedBorderColor = ext.cyanAccent,
                                unfocusedBorderColor = ext.hairlineBorderStrong,
                                cursorColor = ext.cyanAccent
                            )
                        )
                        Button(
                            onClick = onLookupManualJob,
                            enabled = !tools.manualJobLoading && tools.manualJobIdInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("manual_job_lookup_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.surfaceElevated,
                                contentColor = ext.cyanAccent
                            )
                        ) {
                            if (tools.manualJobLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ext.cyanAccent
                                )
                            } else {
                                Text(
                                    text = "Check",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    val manualResult = tools.manualJobResult
                    if (manualResult != null) {
                        ServerTaskCard(
                            task = manualResult,
                            onCopyUrl = onCopyUrl,
                            onOpenUrl = onOpenUrl,
                            onCopyJobId = onCopyJobId
                        )
                    }
        }
    }
}

@Composable
private fun ServerTaskCard(
    task: ServerTaskSnapshot,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopyJobId: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val (accent, badge) = when (task.status) {
        "success" -> ext.emeraldAccent to "Completed on Server"
        "error" -> ext.coralError to "Server Error"
        else -> ext.cyanAccent to "Pending on Server"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = if (task.status == "pending") {
                    listOf(ext.cyanAccent.copy(alpha = 0.56f), ext.cyanAccent.copy(alpha = 0.16f))
                } else {
                    listOf(ext.specularEdge, ext.hairlineBorder)
                }
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCopyJobId(task.jobId)
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = ext.surfaceElevated,
                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("server_copy_job_${task.jobId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy SPN2 Job ID",
                            tint = ext.cyanAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = task.jobId.take(22),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = ext.cyanAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (task.status == "pending") {
                ActiveCaptureShimmerBar(
                    accentColor = ext.cyanAccent,
                    secondaryColor = ext.emeraldAccent
                )
            }

            if (task.originalUrl.isNotBlank()) {
                Text(
                    text = task.originalUrl,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val detail = when {
                    task.status == "error" && !task.errorDetail.isNullOrBlank() -> task.errorDetail
                    task.status == "pending" -> {
                        val res = task.embedsCount + task.outlinksCount
                        if (res > 0) "Capturing · $res resources fetched" else "Queued / crawling on Archive.org"
                    }
                    task.durationSec != null -> "Finished in ${String.format(Locale.US, "%.1fs", task.durationSec)}"
                    else -> "Snapshot ready"
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == "error") ext.coralError else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val snapUrl = task.snapshotUrl
                val shotUrl = task.screenshotUrl
                if (!snapUrl.isNullOrBlank() || !shotUrl.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        if (!shotUrl.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenUrl(shotUrl)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoCamera,
                                    contentDescription = "Open captured screenshot",
                                    tint = ext.violetAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (!snapUrl.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCopyUrl(snapUrl)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy snapshot URL",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenUrl(snapUrl)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open snapshot URL",
                                    tint = ext.cyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SmallToolChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val ext = WaybackTheme.extendedColors
    val tint = if (enabled) accentColor else ext.textMuted
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.hairlineBorderStrong)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LinkHarvesterPanel(
    tools: ToolsUiState,
    isLandscape: Boolean,
    onUrlChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onSameDomainChanged: (Boolean) -> Unit,
    onPathFilterChanged: (String) -> Unit,
    onRunHarvest: () -> Unit,
    onCancelHarvest: () -> Unit,
    onQueueHarvested: () -> Unit,
    onSendToCdx: () -> Unit,
    onCopyAll: () -> Unit,
    onClearResults: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val result = tools.harvesterResult
    val urls = result?.urls.orEmpty()

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HarvesterInputCard(
                    tools = tools,
                    onUrlChanged = onUrlChanged,
                    onPasteClipboard = onPasteClipboard,
                    onSameDomainChanged = onSameDomainChanged,
                    onPathFilterChanged = onPathFilterChanged,
                    onRunHarvest = onRunHarvest,
                    onCancelHarvest = onCancelHarvest
                )
                if (!tools.harvesterError.isNullOrBlank()) {
                    HarvesterErrorCard(error = tools.harvesterError)
                }
                if (result != null) {
                    HarvesterSummaryCard(
                        tools = tools,
                        onQueueHarvested = onQueueHarvested,
                        onSendToCdx = onSendToCdx,
                        onCopyAll = onCopyAll,
                        onClearResults = onClearResults
                    )
                }
            }

            if (urls.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ext.surfaceGlass,
                        border = BorderStroke(
                            1.dp,
                            Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
                        )
                    ) {
                        Text(
                            text = "Enter a sitemap.xml, RSS/Atom feed, or webpage URL on the left to harvest links for instant batch archiving.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        .testTag("harvester_results_list"),
                    contentPadding = PaddingValues(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = urls,
                        key = { idx, url -> "${idx}_$url" },
                        contentType = { _, _ -> "harvested_url_card" }
                    ) { idx, url ->
                        HarvestedUrlCard(
                            index = idx + 1,
                            url = url,
                            onCopyUrl = onCopyUrl,
                            onOpenUrl = onOpenUrl
                        )
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("harvester_results_list"),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "harvester_input_card") {
            HarvesterInputCard(
                tools = tools,
                onUrlChanged = onUrlChanged,
                onPasteClipboard = onPasteClipboard,
                onSameDomainChanged = onSameDomainChanged,
                onPathFilterChanged = onPathFilterChanged,
                onRunHarvest = onRunHarvest,
                onCancelHarvest = onCancelHarvest
            )
        }

        if (!tools.harvesterError.isNullOrBlank()) {
            item(key = "harvester_error_card") {
                HarvesterErrorCard(error = tools.harvesterError)
            }
        }

        if (result != null) {
            item(key = "harvester_summary_card") {
                HarvesterSummaryCard(
                    tools = tools,
                    onQueueHarvested = onQueueHarvested,
                    onSendToCdx = onSendToCdx,
                    onCopyAll = onCopyAll,
                    onClearResults = onClearResults
                )
            }

            itemsIndexed(
                items = urls,
                key = { idx, url -> "${idx}_$url" },
                contentType = { _, _ -> "harvested_url_card" }
            ) { idx, url ->
                HarvestedUrlCard(
                    index = idx + 1,
                    url = url,
                    onCopyUrl = onCopyUrl,
                    onOpenUrl = onOpenUrl
                )
            }
        }
    }
}

@Composable
private fun HarvesterInputCard(
    tools: ToolsUiState,
    onUrlChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onSameDomainChanged: (Boolean) -> Unit,
    onPathFilterChanged: (String) -> Unit,
    onRunHarvest: () -> Unit,
    onCancelHarvest: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Site & Sitemap Link Harvester",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Auto-extracts URLs from XML sitemaps, sitemap indexes, RSS/Atom feeds, or live HTML pages.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = tools.harvesterUrlInput,
                onValueChange = onUrlChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("harvester_url_input"),
                placeholder = {
                    Text(
                        text = "https://example.com/sitemap.xml or blog URL…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textMuted
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.background,
                    unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    focusedBorderColor = ext.cyanAccent,
                    unfocusedBorderColor = ext.hairlineBorderStrong,
                    cursorColor = ext.cyanAccent
                ),
                trailingIcon = {
                    if (tools.harvesterUrlInput.isNotEmpty()) {
                        IconButton(
                            onClick = { onUrlChanged("") },
                            modifier = Modifier.testTag("harvester_clear_input_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear target URL",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onPasteClipboard,
                            modifier = Modifier.testTag("harvester_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Paste target URL",
                                tint = ext.cyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSameDomainChanged(!tools.harvesterSameDomainOnly)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (tools.harvesterSameDomainOnly) ext.emeraldContainer else ext.surfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (tools.harvesterSameDomainOnly) {
                            ext.emeraldAccent.copy(alpha = 0.52f)
                        } else {
                            ext.hairlineBorderStrong
                        }
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("harvester_same_domain_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = if (tools.harvesterSameDomainOnly) {
                                ext.emeraldAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (tools.harvesterSameDomainOnly) "Same Host" else "All Hosts",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (tools.harvesterSameDomainOnly) {
                                ext.emeraldAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = tools.harvesterPathFilter,
                    onValueChange = onPathFilterChanged,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("harvester_path_filter_input"),
                    placeholder = {
                        Text(
                            text = "Path filter (e.g. /blog/)",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        focusedBorderColor = ext.cyanAccent,
                        unfocusedBorderColor = ext.hairlineBorderStrong,
                        cursorColor = ext.cyanAccent
                    )
                )
            }

            if (tools.harvesterIsRunning) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tools.harvesterStatusText.ifBlank { "Scanning target URL…" },
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.cyanAccent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    ActiveCaptureShimmerBar(
                        accentColor = ext.cyanAccent,
                        secondaryColor = ext.emeraldAccent
                    )
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCancelHarvest()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("harvester_stop_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.coralError)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Stop Harvest",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            } else {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRunHarvest()
                    },
                    enabled = tools.harvesterUrlInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("harvester_run_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.cyanAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = ext.surfaceElevated,
                        disabledContentColor = ext.textMuted
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Harvest Links",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun HarvesterErrorCard(error: String) {
    val ext = WaybackTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.coralErrorContainer,
        border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = ext.coralError,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun HarvesterSummaryCard(
    tools: ToolsUiState,
    onQueueHarvested: () -> Unit,
    onSendToCdx: () -> Unit,
    onCopyAll: () -> Unit,
    onClearResults: () -> Unit
) {
    val result = tools.harvesterResult ?: return
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val count = result.urls.size

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile(
                label = "Discovered",
                value = count.toString(),
                accent = if (count > 0) ext.emeraldAccent else ext.amberAccent,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Source",
                value = result.sourceType.label,
                accent = ext.cyanAccent,
                modifier = Modifier.weight(1.35f)
            )
            if (result.childSitemapsScanned > 0) {
                MetricTile(
                    label = "Sub-Maps",
                    value = result.childSitemapsScanned.toString(),
                    accent = ext.indigoAccent,
                    modifier = Modifier.weight(0.85f)
                )
            }
        }

        if (result.truncated) {
            Text(
                text = "Reached 2,500-URL harvest cap. Add a Path Filter to target a specific section.",
                style = MaterialTheme.typography.labelSmall,
                color = ext.amberAccent
            )
        }

        if (count > 0) {
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onQueueHarvested()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("harvester_queue_all_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.emeraldAccent,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Queue $count Harvested URL${if (count == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallToolChip(
                    icon = Icons.Rounded.TravelExplore,
                    label = "Check on CDX",
                    accentColor = ext.cyanAccent,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSendToCdx()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("harvester_send_cdx_button")
                )
                SmallToolChip(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy All",
                    accentColor = ext.emeraldAccent,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCopyAll()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("harvester_copy_all_button")
                )
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearResults()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("harvester_clear_results_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear harvested links",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HarvestedUrlCard(
    index: Int,
    url: String,
    onCopyUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.hairlineBorderStrong)
            ) {
                Text(
                    text = "#$index",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = ext.cyanAccent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCopyUrl(url)
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy harvested URL",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenUrl(url)
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open harvested URL",
                    tint = ext.cyanAccent,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

private fun formatTimeHms(epochMs: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
}
