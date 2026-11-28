package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.HistoryFilter
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme
import com.example.worker.BatchArchiveWorker
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun HistoryView(
    uiState: MainUiState,
    onSelectFilter: (HistoryFilter) -> Unit,
    onSearchChanged: (String) -> Unit,
    onItemClick: (Long) -> Unit,
    onItemLongPress: (Long) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onEnterSelectionMode: () -> Unit,
    onSelectAllVisible: () -> Unit,
    onSelectOlder: () -> Unit,
    onExitSelectionMode: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCopySnapshot: (String) -> Unit,
    onOpenSnapshot: (String) -> Unit,
    onRetryItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onRetryAllFailed: () -> Unit,
    onExportResults: () -> Unit,
    onOpenCleanSheet: () -> Unit,
    onCopyJobId: (String) -> Unit = onCopySnapshot,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Contextual Multi-Select Header Bar when selecting items for bulk deletion
        AnimatedVisibility(
            visible = uiState.isHistorySelectionMode,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            SelectionContextBar(
                selectedCount = uiState.selectedHistoryIds.size,
                onSelectAllVisible = onSelectAllVisible,
                onSelectOlder = onSelectOlder,
                onExitSelectionMode = onExitSelectionMode
            )
        }

        // Live detailed batch status & progress banner (hidden while selecting to keep list spacious)
        AnimatedVisibility(
            visible = uiState.totalCount > 0 && !uiState.isHistorySelectionMode,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            HistoryLiveOverviewCard(uiState = uiState)
        }

        // 4-Tile AMOLED Status Summary Grid (tap any tile to filter)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryStatTile(
                label = "Active",
                count = uiState.workingCount,
                accent = ext.cyanAccent,
                selected = uiState.historyFilter == HistoryFilter.WORKING,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectFilter(
                        if (uiState.historyFilter == HistoryFilter.WORKING) HistoryFilter.ALL
                        else HistoryFilter.WORKING
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("history_tile_working")
            )
            HistoryStatTile(
                label = "Saved",
                count = uiState.archivedCount,
                accent = ext.emeraldAccent,
                selected = uiState.historyFilter == HistoryFilter.SUCCESSFUL,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectFilter(
                        if (uiState.historyFilter == HistoryFilter.SUCCESSFUL) HistoryFilter.ALL
                        else HistoryFilter.SUCCESSFUL
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("history_tile_successful")
            )
            HistoryStatTile(
                label = "Failed",
                count = uiState.failedCount,
                accent = ext.coralError,
                selected = uiState.historyFilter == HistoryFilter.FAILED,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectFilter(
                        if (uiState.historyFilter == HistoryFilter.FAILED) HistoryFilter.ALL
                        else HistoryFilter.FAILED
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("history_tile_failed")
            )
            HistoryStatTile(
                label = "Queued",
                count = uiState.queuedCount,
                accent = ext.queuedSlate,
                selected = uiState.historyFilter == HistoryFilter.QUEUED,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectFilter(
                        if (uiState.historyFilter == HistoryFilter.QUEUED) HistoryFilter.ALL
                        else HistoryFilter.QUEUED
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("history_tile_queued")
            )
        }

        if (uiState.totalCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ext.surfaceObsidian,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = ext.cyanAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.empty_history_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.empty_history_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            // Instant Search bar (URL, #position, job ID, or error)
            OutlinedTextField(
                value = uiState.historySearchQuery,
                onValueChange = onSearchChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input"),
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.history_search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = ext.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                },
                trailingIcon = if (uiState.historySearchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onSearchChanged("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ext.surfaceObsidian,
                    unfocusedContainerColor = ext.surfaceObsidian,
                    focusedBorderColor = ext.cyanAccent,
                    unfocusedBorderColor = ext.hairlineBorder,
                    cursorColor = ext.cyanAccent
                )
            )

            // Filter Pills (40dp comfortable thumb height)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(HistoryFilter.entries) { filter ->
                    val isSelected = filter == uiState.historyFilter
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectFilter(filter)
                        },
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("history_filter_${filter.name.lowercase()}"),
                        shape = CircleShape,
                        color = if (isSelected) ext.cyanContainer else ext.surfaceObsidian,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) ext.cyanAccent.copy(alpha = 0.65f) else ext.hairlineBorder
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 15.dp),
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

            // Detailed History List (tap to inspect, long-press to multi-select)
            if (uiState.historyItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (uiState.historySearchQuery.isNotBlank()) {
                            "No matching history items."
                        } else {
                            "No ${uiState.historyFilter.label.lowercase()} URLs."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = ext.textMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("history_list"),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = uiState.historyItems,
                        key = { it.id }
                    ) { item ->
                        val isSelected = item.id in uiState.selectedHistoryIds
                        ArchiveQueueCard(
                            item = item,
                            position = uiState.itemPositions[item.id] ?: 0,
                            totalCount = uiState.totalCount,
                            onCardClick = {
                                if (uiState.isHistorySelectionMode) {
                                    onToggleSelection(item.id)
                                } else {
                                    onItemClick(item.id)
                                }
                            },
                            onCardLongPress = {
                                if (uiState.isHistorySelectionMode) {
                                    onToggleSelection(item.id)
                                } else {
                                    onItemLongPress(item.id)
                                }
                            },
                            selectionMode = uiState.isHistorySelectionMode,
                            isSelected = isSelected,
                            onCopySnapshot = onCopySnapshot,
                            onOpenSnapshot = onOpenSnapshot,
                            onRetryItem = onRetryItem,
                            onRemoveItem = onRemoveItem,
                            onCopyJobId = onCopyJobId,
                            activeWorkStatus = uiState.workStatus,
                            showTimestamp = true,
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

            // Thumb-friendly History bottom bar: switches cleanly between Selection Delete & Standard Actions
            AnimatedContent(
                targetState = uiState.isHistorySelectionMode,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                label = "history_bottom_actions"
            ) { selecting ->
                if (selecting) {
                    val count = uiState.selectedHistoryIds.size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExitSelectionMode()
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("history_cancel_select_button"),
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
                                onDeleteSelected()
                            },
                            enabled = count > 0,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("history_delete_selected_button"),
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
                                text = if (count > 0) "Delete $count Selected" else "Tap Items to Select",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVisibility(
                            visible = uiState.failedCount > 0,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRetryAllFailed()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("history_retry_failed_button"),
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
                                    text = "Retry ${uiState.failedCount} Failed URL${if (uiState.failedCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HistoryUtilityChip(
                                icon = Icons.Rounded.FileDownload,
                                label = stringResource(R.string.export_results_action),
                                accent = ext.cyanAccent,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExportResults()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("history_export_button")
                            )

                            HistoryUtilityChip(
                                icon = Icons.Rounded.CheckBox,
                                label = "Select",
                                accent = MaterialTheme.colorScheme.onSurface,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onEnterSelectionMode()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("history_select_mode_button")
                            )

                            HistoryUtilityChip(
                                icon = Icons.Rounded.CleaningServices,
                                label = "Clean",
                                accent = ext.coralError,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenCleanSheet()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("history_clean_sheet_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionContextBar(
    selectedCount: Int,
    onSelectAllVisible: () -> Unit,
    onSelectOlder: () -> Unit,
    onExitSelectionMode: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_selection_context_bar"),
        shape = RoundedCornerShape(16.dp),
        color = ext.cyanContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$selectedCount selected",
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
                        onSelectOlder()
                    },
                    shape = CircleShape,
                    color = ext.surfaceObsidian,
                    border = BorderStroke(1.dp, ext.hairlineBorderStrong),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("select_older_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Older",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.amberAccent
                        )
                    }
                }

                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectAllVisible()
                    },
                    shape = CircleShape,
                    color = ext.surfaceObsidian,
                    border = BorderStroke(1.dp, ext.hairlineBorderStrong),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("select_all_visible_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "All",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExitSelectionMode()
                    },
                    shape = CircleShape,
                    color = ext.surfaceObsidian,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Exit selection",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryLiveOverviewCard(uiState: MainUiState) {
    val ext = WaybackTheme.extendedColors
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progressFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "history_progress"
    )

    // Smooth UI-only foreground countdown (zero background battery wakeups!)
    var liveRemainingSeconds by remember(uiState.workStatus.cooldownUntilMs) {
        mutableIntStateOf(
            ((uiState.workStatus.cooldownUntilMs - System.currentTimeMillis()) / 1000L)
                .toInt()
                .coerceAtLeast(0)
        )
    }
    LaunchedEffect(uiState.workStatus.cooldownUntilMs, uiState.isBatchActive) {
        while (uiState.isBatchActive && uiState.workStatus.cooldownUntilMs > 0L) {
            val left = ((uiState.workStatus.cooldownUntilMs - System.currentTimeMillis() + 500L) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            liveRemainingSeconds = left
            if (left <= 0) break
            delay(1_000L)
        }
    }

    var liveElapsedSeconds by remember(uiState.workStatus.processingStartedMs) {
        mutableIntStateOf(
            if (uiState.workStatus.processingStartedMs > 0L) {
                ((System.currentTimeMillis() - uiState.workStatus.processingStartedMs) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
            } else {
                0
            }
        )
    }
    LaunchedEffect(uiState.workStatus.processingStartedMs, uiState.workStatus.phase, uiState.isBatchActive) {
        while (uiState.isBatchActive &&
            uiState.workStatus.phase == BatchArchiveWorker.PHASE_PROCESSING &&
            uiState.workStatus.processingStartedMs > 0L
        ) {
            liveElapsedSeconds = ((System.currentTimeMillis() - uiState.workStatus.processingStartedMs) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            delay(1_000L)
        }
    }

    val pulse = rememberInfiniteTransition(label = "hist_pulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hist_pulse_alpha"
    )

    val phase = uiState.workStatus.phase
    val isWarningPhase = phase == BatchArchiveWorker.PHASE_RATE_LIMITED ||
        phase == BatchArchiveWorker.PHASE_WAITING_SLOT ||
        phase == BatchArchiveWorker.PHASE_RETRYING

    val headlineStatus = when {
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_RATE_LIMITED && liveRemainingSeconds > 0 ->
            "Rate limit backoff · ${liveRemainingSeconds}s remaining"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_WAITING_SLOT && liveRemainingSeconds > 0 ->
            "Checking SPN2 slot · ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_RETRYING && liveRemainingSeconds > 0 ->
            "Auto-retrying #${uiState.workStatus.currentIndex}/${uiState.totalCount} in ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_COOLDOWN && liveRemainingSeconds > 0 ->
            "Next link in ${liveRemainingSeconds}s · #${uiState.workStatus.currentIndex}/${uiState.totalCount}"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_PROCESSING -> {
            val activeJobs = uiState.workStatus.activeJobCount.coerceAtLeast(1)
            val embeds = uiState.workStatus.embedsCaptured
            val resPart = if (embeds > 0) " · $embeds res" else ""
            val elapsedPart = if (liveElapsedSeconds > 0) " · ${liveElapsedSeconds}s" else ""
            if (activeJobs > 1) {
                "Capturing $activeJobs parallel$elapsedPart$resPart"
            } else {
                "Capturing #${uiState.workStatus.currentIndex}/${uiState.totalCount}$elapsedPart$resPart"
            }
        }
        uiState.workStatus.isRunning && uiState.workStatus.statusDetail.isNotBlank() ->
            uiState.workStatus.statusDetail
        uiState.workStatus.isEnqueued -> "Waiting for network connection…"
        uiState.settings.isPaused && uiState.hasPendingWork ->
            "Paused · ${uiState.queuedCount} remaining of ${uiState.totalCount}"
        !uiState.hasPendingWork ->
            "Complete · ${uiState.archivedCount} saved, ${uiState.failedCount} failed"
        else -> "Ready · ${uiState.queuedCount} queued of ${uiState.totalCount}"
    }

    val indicatorColor = when {
        isWarningPhase && uiState.isBatchActive -> ext.amberAccent
        uiState.isBatchActive -> ext.cyanAccent
        uiState.settings.isPaused && uiState.hasPendingWork -> ext.amberAccent
        !uiState.hasPendingWork -> ext.emeraldAccent
        else -> ext.queuedSlate
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_live_overview"),
        shape = RoundedCornerShape(20.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isWarningPhase && uiState.isBatchActive -> ext.amberAccent.copy(alpha = 0.45f)
                uiState.isBatchActive -> ext.cyanAccent.copy(alpha = 0.42f)
                else -> ext.hairlineBorder
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (uiState.isBatchActive) {
                        Modifier.ambientRadialGlow(
                            color = indicatorColor,
                            alpha = 0.14f,
                            centerXFraction = 0.12f,
                            centerYFraction = 0.3f
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ArchiveTelemetryRing(
                    progress = animatedProgress,
                    percentText = "${uiState.progressPercent}%",
                    isActive = uiState.isBatchActive,
                    isWarning = isWarningPhase,
                    size = 52.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(if (uiState.isBatchActive) pulseAlpha else 1f)
                                    .clip(CircleShape)
                                    .background(indicatorColor)
                            )
                            Text(
                                text = headlineStatus,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isWarningPhase && uiState.isBatchActive) {
                                    ext.amberAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = "${uiState.resolvedCount}/${uiState.totalCount}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = ext.cyanAccent
                        )
                    }

                    if (uiState.workStatus.isRunning) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LaneActivityVisualizer(
                                activeLanes = uiState.workStatus.activeJobCount.coerceAtLeast(1),
                                maxLanes = uiState.settings.maxConcurrency,
                                isActive = uiState.isBatchActive,
                                isWarning = isWarningPhase
                            )
                            if (uiState.workStatus.urlsPerMinute > 0.1f) {
                                Surface(
                                    shape = CircleShape,
                                    color = ext.emeraldContainer,
                                    border = BorderStroke(1.dp, ext.emeraldAccent.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", uiState.workStatus.urlsPerMinute)}/min",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = ext.emeraldAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (uiState.workStatus.effectivePaceMs > 0L) {
                                val paceLabel = String.format(Locale.US, "%.1fs", uiState.workStatus.effectivePaceMs / 1000.0)
                                Surface(
                                    shape = CircleShape,
                                    color = ext.cyanContainer,
                                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = if (uiState.settings.smartAutoPace) "Auto $paceLabel" else "Pace $paceLabel",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = ext.cyanAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.isBatchActive) {
                        ActiveCaptureShimmerBar(
                            accentColor = indicatorColor,
                            secondaryColor = ext.emeraldAccent
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(ext.surfaceElevated)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(ext.cyanAccent, ext.emeraldAccent)
                                        )
                                    )
                            )
                        }
                    }
                }
            }

            if (uiState.workStatus.isRunning && uiState.workStatus.currentUrl.isNotBlank()) {
                Text(
                    text = "Active: ${uiState.workStatus.currentUrl}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HistoryStatTile(
    label: String,
    count: Int,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        modifier = modifier.height(62.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent.copy(alpha = 0.7f) else ext.hairlineBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedCounterText(
                count = count,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (count > 0 || selected) accent else ext.textMuted
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HistoryUtilityChip(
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
        shape = RoundedCornerShape(14.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(1.dp, ext.hairlineBorderStrong)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                maxLines = 1
            )
        }
    }
}
