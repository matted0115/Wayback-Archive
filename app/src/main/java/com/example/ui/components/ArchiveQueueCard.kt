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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import com.example.worker.BatchWorkStatus
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArchiveQueueCard(
    item: ArchiveItemEntity,
    position: Int,
    totalCount: Int,
    onCardClick: () -> Unit,
    onCopySnapshot: (String) -> Unit,
    onOpenSnapshot: (String) -> Unit,
    onRetryItem: (Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onCopyJobId: (String) -> Unit = onCopySnapshot,
    activeWorkStatus: BatchWorkStatus? = null,
    showTimestamp: Boolean = false,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onCardLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val isActiveItem = item.status == ArchiveStatus.SUBMITTING || item.status == ArchiveStatus.PROCESSING

    val cardBorderColor = when {
        selectionMode && isSelected -> ext.cyanAccent.copy(alpha = 0.85f)
        isActiveItem -> ext.cyanAccent.copy(alpha = 0.58f)
        item.status == ArchiveStatus.ARCHIVED -> ext.emeraldAccent.copy(alpha = 0.28f)
        item.status == ArchiveStatus.FAILED -> ext.coralError.copy(alpha = 0.36f)
        else -> ext.hairlineBorder
    }

    val cardSurfaceColor = if (selectionMode && isSelected) {
        ext.cyanContainer.copy(alpha = 0.34f)
    } else {
        ext.surfaceObsidian
    }

    val accentStripeColor = when {
        selectionMode && isSelected -> ext.cyanAccent
        item.status == ArchiveStatus.SUBMITTING -> ext.cyanAccent
        item.status == ArchiveStatus.PROCESSING -> ext.amberAccent
        item.status == ArchiveStatus.ARCHIVED -> ext.emeraldAccent
        item.status == ArchiveStatus.FAILED -> ext.coralError
        else -> ext.hairlineBorderStrong
    }

    val workerIsRunning = activeWorkStatus?.isRunning == true
    val workerIsWaitingNetwork = activeWorkStatus?.isEnqueued == true
    val isLiveActiveCard = item.status == ArchiveStatus.PROCESSING &&
        workerIsRunning &&
        activeWorkStatus.currentUrl == item.originalUrl

    val processingStartMs = when {
        isLiveActiveCard && activeWorkStatus.processingStartedMs > 0L ->
            activeWorkStatus.processingStartedMs
        item.status == ArchiveStatus.PROCESSING -> item.updatedAt
        else -> 0L
    }

    var elapsedSeconds by remember(item.id, item.status, processingStartMs, workerIsRunning) {
        mutableIntStateOf(
            if (item.status == ArchiveStatus.PROCESSING && processingStartMs > 0L && workerIsRunning) {
                ((System.currentTimeMillis() - processingStartMs) / 1000L).toInt().coerceAtLeast(0)
            } else {
                0
            }
        )
    }

    LaunchedEffect(item.id, item.status, processingStartMs, workerIsRunning) {
        while (item.status == ArchiveStatus.PROCESSING && processingStartMs > 0L && workerIsRunning) {
            elapsedSeconds = ((System.currentTimeMillis() - processingStartMs) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            delay(1_000L)
        }
    }

    val formattedTime = remember(item.updatedAt) {
        SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(item.updatedAt))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCardClick()
                },
                onLongClick = if (onCardLongPress != null) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCardLongPress()
                    }
                } else {
                    null
                }
            )
            .testTag("queue_card_${item.id}"),
        shape = RoundedCornerShape(20.dp),
        color = cardSurfaceColor,
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .then(
                    if (isActiveItem && workerIsRunning) {
                        Modifier.ambientRadialGlow(
                            color = if (item.status == ArchiveStatus.PROCESSING) ext.amberAccent else ext.cyanAccent,
                            alpha = 0.14f,
                            centerXFraction = 0.12f,
                            centerYFraction = 0.3f
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            // Crisp 3.5.dp vertical status indicator bar for instant 480 DPI visual scanning
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .background(accentStripeColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 13.dp, end = 8.dp, top = 11.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top row: selection circle + #position + status pill + timestamp + single-click actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (selectionMode) {
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) ext.cyanAccent else ext.surfaceElevated,
                                border = BorderStroke(
                                    width = 1.5.dp,
                                    color = if (isSelected) ext.cyanAccent else ext.hairlineBorderStrong
                                ),
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("select_check_${item.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (position > 0) {
                            Surface(
                                shape = CircleShape,
                                color = ext.surfaceElevated,
                                border = BorderStroke(1.dp, ext.hairlineBorderStrong)
                            ) {
                                Text(
                                    text = "#$position/$totalCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        StatusPill(status = item.status)

                        if (showTimestamp) {
                            Text(
                                text = formattedTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!selectionMode) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            val allowForceRetry = item.status == ArchiveStatus.FAILED ||
                                (item.status == ArchiveStatus.PROCESSING && (!workerIsRunning || elapsedSeconds >= 75))
                            if (allowForceRetry) {
                                IconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRetryItem(item.id)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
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
                                        .size(48.dp)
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
                                        .size(48.dp)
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

                            // Single-click delete available on EVERY submitted/queued/active/saved/failed link
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRemoveItem(item.id)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("remove_item_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.delete_item_desc),
                                    tint = if (isActiveItem) ext.coralError.copy(alpha = 0.88f) else ext.textMuted,
                                    modifier = Modifier.size(19.dp)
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
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 6.dp)
                )

                // Click-to-copy SPN2 Job ID pill whenever a job ID is present
                val jobId = item.jobId
                if (!jobId.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCopyJobId(jobId)
                            },
                            shape = RoundedCornerShape(9.dp),
                            color = ext.surfaceElevated,
                            border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.3f)),
                            modifier = Modifier.testTag("copy_job_id_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy SPN2 Job ID",
                                    tint = ext.cyanAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = jobId,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = ext.cyanAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Snapshot link preview when archived
                AnimatedVisibility(visible = item.status == ArchiveStatus.ARCHIVED && !item.snapshotUrl.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.emeraldContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, ext.emeraldAccent.copy(alpha = 0.24f)),
                        modifier = Modifier.padding(end = 6.dp)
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

                // Live SPN2 working detail with worker-aware timer + animated neon laser beam
                AnimatedVisibility(visible = isActiveItem) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val liveLine = when {
                            workerIsWaitingNetwork -> "Offline · auto-resumes when connected"
                            !workerIsRunning -> "Paused · tap Start or Retry to resume"
                            item.status == ArchiveStatus.PROCESSING -> {
                                val embeds = if (isLiveActiveCard) activeWorkStatus.embedsCaptured else 0
                                val resSuffix = if (embeds > 0) " · $embeds resources" else ""
                                val timerPrefix = if (elapsedSeconds > 0) "${elapsedSeconds}s" else "starting"
                                if (elapsedSeconds >= 70) {
                                    "Capturing on Wayback ($timerPrefix · checking snapshot)$resSuffix"
                                } else {
                                    "Capturing on Wayback ($timerPrefix)$resSuffix"
                                }
                            }
                            else -> "Submitting capture request to SPN2…"
                        }
                        Text(
                            text = liveLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                !workerIsRunning -> ext.queuedSlate
                                item.status == ArchiveStatus.PROCESSING -> ext.amberAccent.copy(alpha = 0.94f)
                                else -> ext.cyanAccent.copy(alpha = 0.92f)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (workerIsRunning) {
                            ActiveCaptureShimmerBar(
                                accentColor = if (item.status == ArchiveStatus.PROCESSING) ext.amberAccent else ext.cyanAccent,
                                secondaryColor = ext.emeraldAccent
                            )
                        }
                    }
                }

                // Exact SPN2 error reason when failed
                AnimatedVisibility(visible = item.status == ArchiveStatus.FAILED && !item.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.coralErrorContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.3f)),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(
                            text = item.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.coralError,
                            maxLines = 2,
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
                label = "Capturing",
                accent = ext.amberAccent,
                container = ext.amberContainer,
                icon = Icons.Rounded.HourglassTop,
                isAnimated = true
            )
            ArchiveStatus.ARCHIVED -> PillVisuals(
                label = "Saved",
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

        val alpha = if (visuals.isAnimated) {
            val pulse = rememberInfiniteTransition(label = "pill_pulse")
            val animated by pulse.animateFloat(
                initialValue = 0.55f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pill_alpha"
            )
            animated
        } else {
            1f
        }

        Surface(
            shape = CircleShape,
            color = visuals.container,
            border = BorderStroke(1.dp, visuals.accent.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 9.dp, vertical = 4.dp)
                    .alpha(alpha),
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
