package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.theme.WaybackTheme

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
    onToggleDomainFilter: (String) -> Unit = {},
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (uiState.totalCount == 0) {
        EmptyHistoryView(modifier = modifier)
        return
    }

    if (isLandscape) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left scrollable controls & summary pane
            Column(
                modifier = Modifier
                    .weight(0.40f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (uiState.isHistorySelectionMode) {
                    SelectionContextBar(
                        selectedCount = uiState.selectedHistoryIds.size,
                        onSelectAllVisible = onSelectAllVisible,
                        onSelectOlder = onSelectOlder,
                        onExitSelectionMode = onExitSelectionMode
                    )
                } else {
                    LiveStatusStrip(
                        uiState = uiState,
                        onJumpToHistoryFilter = onSelectFilter
                    )
                }

                HistoryStatGrid2x2(
                    uiState = uiState,
                    onSelectFilter = onSelectFilter
                )

                HistorySearchField(
                    query = uiState.historySearchQuery,
                    onQueryChanged = onSearchChanged
                )

                HistoryFilterRow(
                    selectedFilter = uiState.historyFilter,
                    screenshotCount = uiState.screenshotCount,
                    onSelectFilter = onSelectFilter
                )

                if (uiState.topDomains.size >= 2) {
                    HistoryDomainFilterRow(
                        domains = uiState.topDomains,
                        activeQuery = uiState.historySearchQuery,
                        onToggleDomain = onToggleDomainFilter
                    )
                }

                HistoryBottomActionBar(
                    uiState = uiState,
                    onExitSelectionMode = onExitSelectionMode,
                    onDeleteSelected = onDeleteSelected,
                    onRetryAllFailed = onRetryAllFailed,
                    onExportResults = onExportResults,
                    onEnterSelectionMode = onEnterSelectionMode,
                    onOpenCleanSheet = onOpenCleanSheet
                )
            }

            // Right full-height scrollable History list pane
            HistoryItemsList(
                uiState = uiState,
                onItemClick = onItemClick,
                onItemLongPress = onItemLongPress,
                onToggleSelection = onToggleSelection,
                onCopySnapshot = onCopySnapshot,
                onOpenSnapshot = onOpenSnapshot,
                onRetryItem = onRetryItem,
                onRemoveItem = onRemoveItem,
                onCopyJobId = onCopyJobId,
                modifier = Modifier
                    .weight(0.60f)
                    .fillMaxHeight()
            )
        }
    } else {
        // Portrait: All summary tiles, search & filters scroll cleanly inside the LazyColumn
        // so the list is completely uncramped on 480 DPI screens!
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("history_list"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!uiState.isHistorySelectionMode) {
                    item(key = "history_live_strip") {
                        LiveStatusStrip(
                            uiState = uiState,
                            onJumpToHistoryFilter = onSelectFilter
                        )
                    }
                }

                item(key = "history_stat_tiles") {
                    HistoryStatRow4(
                        uiState = uiState,
                        onSelectFilter = onSelectFilter
                    )
                }

                item(key = "history_search_box") {
                    HistorySearchField(
                        query = uiState.historySearchQuery,
                        onQueryChanged = onSearchChanged
                    )
                }

                item(key = "history_filter_pills") {
                    HistoryFilterRow(
                        selectedFilter = uiState.historyFilter,
                        screenshotCount = uiState.screenshotCount,
                        onSelectFilter = onSelectFilter
                    )
                }

                if (uiState.topDomains.size >= 2) {
                    item(key = "history_domain_pills") {
                        HistoryDomainFilterRow(
                            domains = uiState.topDomains,
                            activeQuery = uiState.historySearchQuery,
                            onToggleDomain = onToggleDomainFilter
                        )
                    }
                }

                if (uiState.historyItems.isEmpty()) {
                    item(key = "history_empty_filter") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (uiState.historySearchQuery.isNotBlank()) {
                                    "No matching history items."
                                } else {
                                    "No ${uiState.historyFilter.label.lowercase()} URLs."
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = WaybackTheme.extendedColors.textMuted
                            )
                        }
                    }
                } else {
                    items(
                        items = uiState.historyItems,
                        key = { it.id },
                        contentType = { "archive_card" }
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

            HistoryBottomActionBar(
                uiState = uiState,
                onExitSelectionMode = onExitSelectionMode,
                onDeleteSelected = onDeleteSelected,
                onRetryAllFailed = onRetryAllFailed,
                onExportResults = onExportResults,
                onEnterSelectionMode = onEnterSelectionMode,
                onOpenCleanSheet = onOpenCleanSheet
            )
        }
    }
}

@Composable
private fun HistoryItemsList(
    uiState: MainUiState,
    onItemClick: (Long) -> Unit,
    onItemLongPress: (Long) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onCopySnapshot: (String) -> Unit,
    onOpenSnapshot: (String) -> Unit,
    onRetryItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onCopyJobId: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.historyItems.isEmpty()) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (uiState.historySearchQuery.isNotBlank()) {
                    "No matching history items."
                } else {
                    "No ${uiState.historyFilter.label.lowercase()} URLs."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = WaybackTheme.extendedColors.textMuted
            )
        }
    } else {
        LazyColumn(
            modifier = modifier.testTag("history_list"),
            contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(
                items = uiState.historyItems,
                key = { it.id },
                contentType = { "archive_card" }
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
}

@Composable
private fun EmptyHistoryView(modifier: Modifier = Modifier) {
    val ext = WaybackTheme.extendedColors
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ext.surfaceGlass,
                border = BorderStroke(
                    1.dp,
                    Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
                ),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = ext.cyanAccent,
                        modifier = Modifier.size(26.dp)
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
}

@Composable
private fun HistoryStatRow4(
    uiState: MainUiState,
    onSelectFilter: (HistoryFilter) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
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
            label = "Archived",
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
}

@Composable
private fun HistoryStatGrid2x2(
    uiState: MainUiState,
    onSelectFilter: (HistoryFilter) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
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
                label = "Archived",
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
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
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
    }
}

@Composable
private fun HistorySearchField(
    query: String,
    onQueryChanged: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_search_input"),
        singleLine = true,
        placeholder = {
            Text(
                text = stringResource(R.string.history_search_placeholder),
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = ext.textMuted,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChanged("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        } else null,
        shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = ext.surfaceGlass,
            unfocusedContainerColor = ext.surfaceGlass,
            focusedBorderColor = ext.cyanAccent,
            unfocusedBorderColor = ext.hairlineBorderStrong,
            cursorColor = ext.cyanAccent
        )
    )
}

@Composable
private fun HistoryFilterRow(
    selectedFilter: HistoryFilter,
    screenshotCount: Int,
    onSelectFilter: (HistoryFilter) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val visibleFilters = HistoryFilter.entries.filter { filter ->
        filter != HistoryFilter.SCREENSHOTS ||
            screenshotCount > 0 ||
            selectedFilter == HistoryFilter.SCREENSHOTS
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        items(visibleFilters) { filter ->
            val isSelected = filter == selectedFilter
            val isShots = filter == HistoryFilter.SCREENSHOTS
            val activeAccent = if (isShots) ext.violetAccent else ext.cyanAccent
            val activeContainer = if (isShots) ext.violetContainer else ext.cyanContainer
            val pillLabel = if (isShots && screenshotCount > 0) {
                "${filter.label} ($screenshotCount)"
            } else {
                filter.label
            }
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectFilter(filter)
                },
                modifier = Modifier
                    .height(40.dp)
                    .testTag("history_filter_${filter.name.lowercase()}"),
                shape = CircleShape,
                color = if (isSelected) activeContainer else ext.surfaceGlass,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) activeAccent.copy(alpha = 0.65f) else ext.hairlineBorderStrong
                )
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryDomainFilterRow(
    domains: List<com.example.ui.DomainCountStat>,
    activeQuery: String,
    onToggleDomain: (String) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_domain_filter_row"),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(domains, key = { it.domain }) { stat ->
            val selected = activeQuery.equals(stat.domain, ignoreCase = true)
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleDomain(stat.domain)
                },
                modifier = Modifier.height(34.dp),
                shape = CircleShape,
                color = if (selected) ext.emeraldContainer.copy(alpha = 0.85f) else ext.surfaceObsidian,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) ext.emeraldAccent.copy(alpha = 0.65f) else ext.hairlineBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = stat.domain,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) ext.emeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stat.count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) ext.emeraldAccent else ext.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryBottomActionBar(
    uiState: MainUiState,
    onExitSelectionMode: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRetryAllFailed: () -> Unit,
    onExportResults: () -> Unit,
    onEnterSelectionMode: () -> Unit,
    onOpenCleanSheet: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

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
                        text = if (count > 0) "Delete $count" else "Select Items",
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
                verticalArrangement = Arrangement.spacedBy(7.dp)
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
                    color = ext.surfaceGlass,
                    border = BorderStroke(1.dp, ext.hairlineBorderStrong),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("select_older_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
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
                    color = ext.surfaceGlass,
                    border = BorderStroke(1.dp, ext.hairlineBorderStrong),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("select_all_visible_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "All",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExitSelectionMode()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit selection",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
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
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent.copy(alpha = 0.72f) else ext.hairlineBorderStrong
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedCounterText(
                count = count,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (count > 0 || selected) accent else ext.textMuted
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
        shape = RoundedCornerShape(15.dp),
        color = ext.surfaceGlass,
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
                tint = accent,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
