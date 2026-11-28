package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ArchiveItemEntity
import com.example.data.model.ArchiveStatus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ArchiveQueueCard(
    item: ArchiveItemEntity,
    onCopySnapshot: (String) -> Unit,
    onOpenSnapshot: (String) -> Unit,
    onRetryItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    showTimestamp: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    val cardBorderColor = when (item.status) {
        ArchiveStatus.SUBMITTING, ArchiveStatus.PROCESSING -> ext.cyanAccent.copy(alpha = 0.55f)
        ArchiveStatus.ARCHIVED -> ext.emeraldAccent.copy(alpha = 0.28f)
        ArchiveStatus.FAILED -> ext.coralError.copy(alpha = 0.36f)
        ArchiveStatus.QUEUED -> ext.hairlineBorder
    }

    val formattedTime = remember(item.updatedAt) {
        SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(item.updatedAt))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("queue_card_${item.id}"),
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top row: status pill + timestamp + clean action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(status = item.status)
                    if (showTimestamp) {
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (item.status == ArchiveStatus.FAILED) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRetryItem(item.id)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("retry_item_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.retry_failed_action),
                                tint = ext.amberAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (item.status == ArchiveStatus.ARCHIVED && !item.snapshotUrl.isNullOrBlank()) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCopySnapshot(item.snapshotUrl)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("copy_snapshot_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.copy_snapshot_desc),
                                tint = ext.cyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSnapshot(item.snapshotUrl)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("open_snapshot_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.open_snapshot_desc),
                                tint = ext.emeraldAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (item.status != ArchiveStatus.SUBMITTING && item.status != ArchiveStatus.PROCESSING) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRemoveItem(item.id)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("remove_item_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.delete_item_desc),
                                tint = ext.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Original URL in crisp JetBrains Mono
            Text(
                text = item.originalUrl,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFamily
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Snapshot link preview when successful
            AnimatedVisibility(visible = item.status == ArchiveStatus.ARCHIVED && !item.snapshotUrl.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.emeraldContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, ext.emeraldAccent.copy(alpha = 0.24f))
                ) {
                    Text(
                        text = item.snapshotUrl.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.emeraldAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            // Active SPN2 Job ID indicator
            AnimatedVisibility(visible = item.status == ArchiveStatus.PROCESSING && !item.jobId.isNullOrBlank()) {
                Text(
                    text = "SPN2 Job · ${item.jobId.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.cyanAccent.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Exact SPN2 error reason when failed
            AnimatedVisibility(visible = item.status == ArchiveStatus.FAILED && !item.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.coralErrorContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = item.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.coralError,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

private data class PillVisuals(
    val label: String,
    val accent: Color,
    val container: Color,
    val icon: ImageVector,
    val isAnimated: Boolean
)

@Composable
private fun StatusPill(status: ArchiveStatus) {
    val ext = WaybackTheme.extendedColors

    AnimatedContent(
        targetState = status,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.94f))
        },
        label = "status_pill"
    ) { target ->
        val visuals = when (target) {
            ArchiveStatus.QUEUED -> PillVisuals(
                label = "Queued",
                accent = ext.queuedSlate,
                container = ext.queuedContainer,
                icon = Icons.Rounded.Schedule,
                isAnimated = false
            )
            ArchiveStatus.SUBMITTING -> PillVisuals(
                label = "Submitting",
                accent = ext.cyanAccent,
                container = ext.cyanContainer,
                icon = Icons.Rounded.Sync,
                isAnimated = true
            )
            ArchiveStatus.PROCESSING -> PillVisuals(
                label = "Processing",
                accent = ext.amberAccent,
                container = ext.amberContainer,
                icon = Icons.Rounded.HourglassTop,
                isAnimated = true
            )
            ArchiveStatus.ARCHIVED -> PillVisuals(
                label = "Successful",
                accent = ext.emeraldAccent,
                container = ext.emeraldContainer,
                icon = Icons.Rounded.CheckCircle,
                isAnimated = false
            )
            ArchiveStatus.FAILED -> PillVisuals(
                label = "Failed",
                accent = ext.coralError,
                container = ext.coralErrorContainer,
                icon = Icons.Rounded.ErrorOutline,
                isAnimated = false
            )
        }

        val pulse = rememberInfiniteTransition(label = "pill_pulse")
        val alpha by pulse.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pill_alpha"
        )

        Surface(
            shape = CircleShape,
            color = visuals.container,
            border = BorderStroke(1.dp, visuals.accent.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .alpha(if (visuals.isAnimated) alpha else 1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = visuals.icon,
                    contentDescription = null,
                    tint = visuals.accent,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = visuals.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = visuals.accent
                )
            }
        }
    }
}
