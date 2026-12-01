package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.MainViewModel
import com.example.ui.theme.WaybackTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryManageSheet(
    totalCount: Int,
    archivedCount: Int,
    failedCount: Int,
    olderThan24hCount: Int,
    olderBeyondLatest20Count: Int,
    onDismiss: () -> Unit,
    onEnterManualSelect: () -> Unit,
    onDeleteOlderKeepingLatest: () -> Unit,
    onDeleteOlderThan24h: () -> Unit,
    onDeleteSavedOnly: () -> Unit,
    onDeleteFailedOnly: () -> Unit,
    onRequestClearAll: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ext.surfaceObsidian,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Clean History",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Remove older or specific entries without touching queued or active captures.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // 1. Multi-select manual picker
            CleanOptionRow(
                icon = Icons.Rounded.CheckBox,
                title = "Select Entries Manually",
                subtitle = "Tap or long-press cards to delete any exact subset",
                badgeText = "Pick",
                accent = ext.cyanAccent,
                enabled = true,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onEnterManualSelect()
                },
                testTag = "clean_option_manual_select"
            )

            // 2. Delete older entries keeping newest 20
            CleanOptionRow(
                icon = Icons.Rounded.HistoryToggleOff,
                title = "Delete Older Entries (Keep Latest ${MainViewModel.KEEP_LATEST_DEFAULT})",
                subtitle = "Removes older finished items while keeping your newest ${MainViewModel.KEEP_LATEST_DEFAULT} & queue",
                badgeText = "$olderBeyondLatest20Count",
                accent = ext.amberAccent,
                enabled = olderBeyondLatest20Count > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDeleteOlderKeepingLatest()
                },
                testTag = "clean_option_keep_latest"
            )

            // 3. Delete entries older than 24 hours
            CleanOptionRow(
                icon = Icons.Rounded.AutoDelete,
                title = "Delete Older Than 24 Hours",
                subtitle = "Clears finished history older than 1 day",
                badgeText = "$olderThan24hCount",
                accent = ext.amberAccent,
                enabled = olderThan24hCount > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDeleteOlderThan24h()
                },
                testTag = "clean_option_older_24h"
            )

            // 4. Delete all Saved (Archived) entries
            CleanOptionRow(
                icon = Icons.Rounded.CheckCircleOutline,
                title = "Delete Saved Entries Only",
                subtitle = "Clears successfully archived links; keeps queued & failed",
                badgeText = "$archivedCount",
                accent = ext.emeraldAccent,
                enabled = archivedCount > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDeleteSavedOnly()
                },
                testTag = "clean_option_saved_only"
            )

            // 5. Delete all Failed entries
            CleanOptionRow(
                icon = Icons.Rounded.ErrorOutline,
                title = "Delete Failed Entries Only",
                subtitle = "Clears failed items; keeps saved & queued links intact",
                badgeText = "$failedCount",
                accent = ext.coralError,
                enabled = failedCount > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDeleteFailedOnly()
                },
                testTag = "clean_option_failed_only"
            )

            HorizontalDivider(
                color = ext.hairlineBorder,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            // 6. Separated nuclear Clear Everything action (requires confirmation dialog)
            CleanOptionRow(
                icon = Icons.Rounded.DeleteForever,
                title = "Clear Everything",
                subtitle = "Stops active batch and erases all $totalCount records",
                badgeText = "$totalCount",
                accent = ext.coralError,
                enabled = totalCount > 0,
                isDanger = true,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRequestClearAll()
                },
                testTag = "clean_option_clear_all"
            )
        }
    }
}

@Composable
private fun CleanOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    accent: Color,
    enabled: Boolean,
    isDanger: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val ext = WaybackTheme.extendedColors
    val containerColor = when {
        !enabled -> ext.surfaceElevated.copy(alpha = 0.38f)
        isDanger -> ext.coralErrorContainer.copy(alpha = 0.45f)
        else -> ext.surfaceGlass
    }
    val borderBrush = when {
        !enabled -> Brush.verticalGradient(listOf(ext.hairlineBorder, ext.hairlineBorder))
        isDanger -> Brush.verticalGradient(listOf(ext.coralError.copy(alpha = 0.50f), ext.coralError.copy(alpha = 0.25f)))
        else -> Brush.verticalGradient(listOf(ext.specularEdge, ext.hairlineBorder))
    }
    val contentAlpha = if (enabled) 1f else 0.42f

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderBrush)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = if (enabled) 0.14f else 0.06f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent.copy(alpha = contentAlpha),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isDanger && enabled) {
                        ext.coralError
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha)
                    }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                )
            }

            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = if (enabled) 0.16f else 0.06f),
                border = BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.35f else 0.12f))
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent.copy(alpha = contentAlpha),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
