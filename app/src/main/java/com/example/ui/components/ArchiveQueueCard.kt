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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.PhotoCamera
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ArchiveItemEntity
import com.example.data.model.ArchiveStatus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme
import com.example.worker.BatchArchiveWorker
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
    val hasScreenshot = !item.screenshotUrl.isNullOrBlank()

    val cardBorderBrush = when {
        selectionMode && isSelected -> Brush.verticalGradient(
            listOf(ext.cyanAccent.copy(alpha = 0.85f), ext.cyanAccent.copy(alpha = 0.40f))
        )
        isActiveItem -> Brush.verticalGradient(
            listOf(ext.cyanAccent.copy(alpha = 0.52f), ext.hairlineBorder)
        )
        item.status == ArchiveStatus.ARCHIVED -> Brush.verticalGradient(
            listOf(ext.emeraldAccent.copy(alpha = 0.34f), ext.hairlineBorder)
        )
        item.status == ArchiveStatus.FAILED -> Brush.verticalGradient(
            listOf(ext.coralError.copy(alpha = 0.38f), ext.hairlineBorder)
        )
        else -> Brush.verticalGradient(
            listOf(ext.specularEdge.copy(alpha = 0.12f), ext.hairlineBorder)
        )
    }

    val cardSurfaceColor = if (selectionMode && isSelected) {
        ext.cyanContainer.copy(alpha = 0.32f)
    } else {
        ext.surfaceGlass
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
    val workerIsEnqueuedOnline = activeWorkStatus?.isEnqueued == true &&
        activeWorkStatus.phase != BatchArchiveWorker.PHASE_WAITING_NETWORK
    val workerIsWaitingNetwork = activeWorkStatus?.phase == BatchArchiveWorker.PHASE_WAITING_NETWORK
    val isLiveActiveCard = item.status == ArchiveStatus.PROCESSING &&
        workerIsRunning &&
        activeWorkStatus.currentUrl == item.originalUrl

    // Use item.updatedAt consistently per card so parallel submissions never jump timers
    val processingStartMs = if (item.status == ArchiveStatus.PROCESSING) item.updatedAt else 0L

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

    val primaryTextColor = MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val mutedTextColor = ext.textMuted
    val styledUrl = remember(item.originalUrl, primaryTextColor, secondaryTextColor, mutedTextColor) {
        formatUrlWithDomainHighlight(
            url = item.originalUrl,
            schemeColor = mutedTextColor,
            hostColor = primaryTextColor,
            pathColor = secondaryTextColor
        )
    }

    val cardShape = RoundedCornerShape(19.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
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
        shape = cardShape,
        color = cardSurfaceColor,
        border = BorderStroke(1.dp, cardBorderBrush)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .then(
                        if (isActiveItem && workerIsRunning) {
                            Modifier.ambientRadialGlow(
                                color = if (item.status == ArchiveStatus.PROCESSING) ext.amberAccent else ext.cyanAccent,
                                alpha = 0.12f,
                                centerXFraction = 0.10f,
                                centerYFraction = 0.25f
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                // Sleek 3.dp vertical status accent bar for instant 480 DPI visual scanning
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(accentStripeColor)
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 13.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Top meta row: selection + #index + status pill + screenshot badge + timestamp + actions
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
                                Text(
                                    text = if (totalCount > 0) "#$position/$totalCount" else "#$position",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = ext.textMuted
                                )
                            }

                            StatusPill(status = item.status)

                            if (hasScreenshot) {
                                Surface(
                                    shape = CircleShape,
                                    color = ext.violetContainer.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, ext.violetAccent.copy(alpha = 0.42f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoCamera,
                                            contentDescription = "Screenshot captured",
                                            tint = ext.violetAccent,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = "Shot",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.sp
                                            ),
                                            color = ext.violetAccent
                                        )
                                    }
                                }
                            }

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
                                    (item.status == ArchiveStatus.PROCESSING && (!workerIsRunning || elapsedSeconds >= 60))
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

                                // Single-click delete available on every link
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
                                        tint = if (isActiveItem) ext.coralError.copy(alpha = 0.85f) else ext.textMuted,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Domain-highlighted URL in crisp JetBrains Mono
                    Text(
                        text = styledUrl,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            lineHeight = 19.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 8.dp)
                    )

                    // Unified telemetry footer: live active status + 1-tap copy Job ID on a single clean row
                    val jobId = item.jobId
                    if (isActiveItem || !jobId.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp, top = 1.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isActiveItem) {
                                val liveLine = when {
                                    workerIsWaitingNetwork -> "Offline · auto-resumes"
                                    workerIsEnqueuedOnline -> "Starting SPN2 pipeline…"
                                    !workerIsRunning -> "Paused · tap Start to resume"
                                    item.status == ArchiveStatus.PROCESSING -> {
                                        val embeds = if (isLiveActiveCard && activeWorkStatus.activeJobCount <= 1) {
                                            activeWorkStatus.embedsCaptured
                                        } else {
                                            0
                                        }
                                        val resSuffix = if (embeds > 0) " · $embeds res" else ""
                                        val timerPart = if (elapsedSeconds > 0) "${elapsedSeconds}s" else "sent"
                                        if (elapsedSeconds >= 45) {
                                            "Verifying · $timerPart$resSuffix"
                                        } else {
                                            "Capturing · $timerPart$resSuffix"
                                        }
                                    }
                                    else -> "Sending to Wayback…"
                                }
                                Text(
                                    text = liveLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!workerIsRunning) ext.queuedSlate else ext.cyanAccent.copy(alpha = 0.90f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                            }

                            if (!jobId.isNullOrBlank()) {
                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCopyJobId(jobId)
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = ext.surfaceElevated,
                                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.28f)),
                                    modifier = Modifier
                                        .widthIn(max = 186.dp)
                                        .testTag("copy_job_id_${item.id}")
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
                                            modifier = Modifier.size(11.dp)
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
                    }

                    // Archived snapshot receipt bar with inline 1-tap copy & open
                    AnimatedVisibility(visible = item.status == ArchiveStatus.ARCHIVED && !item.snapshotUrl.isNullOrBlank()) {
                        val snapshotUrl = item.snapshotUrl.orEmpty()
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSnapshot(snapshotUrl)
                            },
                            shape = RoundedCornerShape(13.dp),
                            color = ext.emeraldContainer.copy(alpha = 0.44f),
                            border = BorderStroke(1.dp, ext.emeraldAccent.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = snapshotUrl,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = ext.emeraldAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!selectionMode) {
                                    IconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onCopySnapshot(snapshotUrl)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("copy_snapshot_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.copy_snapshot_desc),
                                            tint = ext.cyanAccent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onOpenSnapshot(snapshotUrl)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("open_snapshot_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = stringResource(R.string.open_snapshot_desc),
                                            tint = ext.emeraldAccent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Concise SPN2 blocker / error reason when failed
                    AnimatedVisibility(visible = item.status == ArchiveStatus.FAILED && !item.errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.coralErrorContainer.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp)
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

            // Razor-thin neon progress beam flush along the card bottom edge when actively running
            if (isActiveItem && workerIsRunning) {
                ActiveCaptureShimmerBar(
                    accentColor = if (item.status == ArchiveStatus.PROCESSING) ext.amberAccent else ext.cyanAccent,
                    secondaryColor = ext.emeraldAccent,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun formatUrlWithDomainHighlight(
    url: String,
    schemeColor: Color,
    hostColor: Color,
    pathColor: Color
): AnnotatedString = buildAnnotatedString {
    val schemeEnd = url.indexOf("://")
    if (schemeEnd <= 0) {
        withStyle(SpanStyle(color = hostColor, fontWeight = FontWeight.Medium)) {
            append(url)
        }
        return@buildAnnotatedString
    }
    val hostStart = schemeEnd + 3
    val pathStart = url.indexOfAny(charArrayOf('/', '?', '#'), startIndex = hostStart)
    withStyle(SpanStyle(color = schemeColor)) {
        append(url.substring(0, hostStart))
    }
    if (pathStart == -1) {
        withStyle(SpanStyle(color = hostColor, fontWeight = FontWeight.SemiBold)) {
            append(url.substring(hostStart))
        }
    } else {
        withStyle(SpanStyle(color = hostColor, fontWeight = FontWeight.SemiBold)) {
            append(url.substring(hostStart, pathStart))
        }
        withStyle(SpanStyle(color = pathColor)) {
            append(url.substring(pathStart))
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
                label = "Sending",
                accent = ext.cyanAccent,
                container = ext.cyanContainer,
                icon = Icons.Rounded.Sync,
                isAnimated = true
            )
            ArchiveStatus.PROCESSING -> PillVisuals(
                label = "Submitted",
                accent = ext.amberAccent,
                container = ext.amberContainer,
                icon = Icons.Rounded.HourglassTop,
                isAnimated = true
            )
            ArchiveStatus.ARCHIVED -> PillVisuals(
                label = "Archived",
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
                initialValue = 0.60f,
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
            color = visuals.container.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, visuals.accent.copy(alpha = 0.30f))
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .alpha(alpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = visuals.icon,
                    contentDescription = null,
                    tint = visuals.accent,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = visuals.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = visuals.accent
                )
            }
        }
    }
}
