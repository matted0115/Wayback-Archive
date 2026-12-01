package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.WaybackTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportFormatSheet(
    totalCount: Int,
    archivedCount: Int,
    onDismiss: () -> Unit,
    onCopyAllSaved: () -> Unit = {},
    onExportCsv: () -> Unit,
    onExportTxt: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Export Archive Results",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$archivedCount archived snapshot${if (archivedCount == 1) "" else "s"} across $totalCount queue entries.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ExportOptionCard(
                icon = Icons.Rounded.ContentCopy,
                title = "Copy All Saved Links ($archivedCount)",
                subtitle = "Instantly copy every archived Wayback snapshot URL to your clipboard",
                accent = ext.violetAccent,
                container = ext.violetContainer,
                enabled = archivedCount > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCopyAllSaved()
                },
                modifier = Modifier.testTag("export_copy_saved_option")
            )

            ExportOptionCard(
                icon = Icons.Rounded.TableChart,
                title = "Export as CSV (.csv)",
                subtitle = "Spreadsheet columns: status, URL, snapshot URL, screenshot URL, timestamp, error",
                accent = ext.cyanAccent,
                container = ext.cyanContainer,
                enabled = totalCount > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onExportCsv()
                },
                modifier = Modifier.testTag("export_csv_option")
            )

            ExportOptionCard(
                icon = Icons.Rounded.Description,
                title = "Export as Plain Text (.txt)",
                subtitle = "Readable report listing archived Wayback links, screenshots & failure reasons",
                accent = ext.emeraldAccent,
                container = ext.emeraldContainer,
                enabled = totalCount > 0,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onExportTxt()
                },
                modifier = Modifier.testTag("export_txt_option")
            )
        }
    }
}

@Composable
private fun ExportOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    container: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val alpha = if (enabled) 1f else 0.42f
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (enabled) ext.surfaceGlass else ext.surfaceElevated.copy(alpha = 0.4f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = if (enabled) {
                    listOf(ext.specularEdge, ext.hairlineBorder)
                } else {
                    listOf(ext.hairlineBorder, ext.hairlineBorder)
                }
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = container.copy(alpha = if (enabled) 1f else 0.4f),
                border = BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.42f else 0.16f)),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent.copy(alpha = alpha),
                    modifier = Modifier.padding(11.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
                )
            }
        }
    }
}
