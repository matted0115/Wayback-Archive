package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.HistoryFilter
import com.example.ui.MainUiState
import com.example.ui.theme.WaybackTheme

@Composable
fun HistoryView(
    uiState: MainUiState,
    onSelectFilter: (HistoryFilter) -> Unit,
    onSearchChanged: (String) -> Unit,
    onCopySnapshot: (String) -> Unit,
    onOpenSnapshot: (String) -> Unit,
    onRetryItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onRetryAllFailed: () -> Unit,
    onExportResults: () -> Unit,
    onClearCompleted: () -> Unit,
    onRequestClearAll: () -> Unit,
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
        // 4-Tile AMOLED Status Summary Grid (tap any tile to filter immediately)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryStatTile(
                label = "Working",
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
                label = "Success",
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
            // Search box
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

            // Filter Pills row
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
                            .height(38.dp)
                            .testTag("history_filter_${filter.name.lowercase()}"),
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

            // History list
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
                    contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = uiState.historyItems,
                        key = { it.id }
                    ) { item ->
                        ArchiveQueueCard(
                            item = item,
                            onCopySnapshot = onCopySnapshot,
                            onOpenSnapshot = onOpenSnapshot,
                            onRetryItem = onRetryItem,
                            onRemoveItem = onRemoveItem,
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

            // Thumb-friendly History action strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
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

                if (uiState.failedCount > 0) {
                    HistoryUtilityChip(
                        icon = Icons.Rounded.Refresh,
                        label = "Retry (${uiState.failedCount})",
                        accent = ext.amberAccent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRetryAllFailed()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("history_retry_failed_button")
                    )
                } else if (uiState.archivedCount > 0) {
                    HistoryUtilityChip(
                        icon = Icons.Rounded.DeleteSweep,
                        label = stringResource(R.string.clear_completed_action),
                        accent = MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClearCompleted()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("history_clear_done_button")
                    )
                }

                HistoryUtilityChip(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(R.string.clear_all_history_action),
                    accent = ext.coralError,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRequestClearAll()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("history_clear_all_button")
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
        modifier = modifier.height(66.dp),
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
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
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
