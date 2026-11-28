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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.AppTab
import com.example.ui.HistoryFilter
import com.example.ui.MainUiState
import com.example.ui.theme.WaybackTheme
import com.example.worker.BatchArchiveWorker
import kotlinx.coroutines.delay

@Composable
fun TopHeaderBar(
    uiState: MainUiState,
    onOpenCredentials: () -> Unit,
    onOpenSettings: () -> Unit,
    onJumpToHistoryFilter: (HistoryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = uiState.activeTab,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    label = "header_title"
                ) { tab ->
                    Text(
                        text = when (tab) {
                            AppTab.ARCHIVE -> stringResource(R.string.app_name)
                            AppTab.HISTORY -> stringResource(R.string.tab_history)
                            AppTab.TOOLS -> stringResource(R.string.tab_tools)
                        },
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when (uiState.activeTab) {
                        AppTab.ARCHIVE -> stringResource(R.string.header_subtitle)
                        AppTab.HISTORY -> "${uiState.totalCount} total · Tap any item for full details"
                        AppTab.TOOLS -> stringResource(R.string.tools_header_subtitle)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCredentials()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("api_credentials_button"),
                    shape = RoundedCornerShape(14.dp),
                    color = ext.surfaceObsidian,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (uiState.credentials.isConfigured) {
                            ext.hairlineBorder
                        } else {
                            ext.amberAccent.copy(alpha = 0.65f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (uiState.credentials.isConfigured) ext.emeraldAccent
                                    else ext.amberAccent
                                )
                        )
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = stringResource(R.string.credentials_button_desc),
                            tint = if (uiState.credentials.isConfigured) ext.cyanAccent else ext.amberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (uiState.credentials.isConfigured) "Keys" else "Set Keys",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                val hasActiveOptions = uiState.settings.stripTrackingParams ||
                    uiState.settings.captureOutlinks ||
                    uiState.settings.skipRecentlyArchived
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSettings()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("engine_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    color = ext.surfaceObsidian,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (hasActiveOptions) ext.cyanAccent.copy(alpha = 0.45f) else ext.hairlineBorder
                    )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.settings_button_desc),
                            tint = if (hasActiveOptions) ext.cyanAccent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !uiState.credentials.isConfigured,
            enter = fadeIn() + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCredentials()
                    }
                    .testTag("missing_keys_banner"),
                shape = RoundedCornerShape(14.dp),
                color = ext.amberContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, ext.amberAccent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = ext.amberAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.credentials_missing_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.activeTab == AppTab.ARCHIVE && uiState.totalCount > 0,
            enter = fadeIn() + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            exit = fadeOut() + shrinkVertically()
        ) {
            BatchProgressSummaryCard(
                uiState = uiState,
                onJumpToHistoryFilter = onJumpToHistoryFilter,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun BatchProgressSummaryCard(
    uiState: MainUiState,
    onJumpToHistoryFilter: (HistoryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progressFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "batch_progress"
    )

    // Smooth foreground-only countdown (zero background battery wakeups)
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

    // Smooth foreground-only elapsed timer while capturing on Wayback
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

    val pulseTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val phase = uiState.workStatus.phase
    val isWarningPhase = phase == BatchArchiveWorker.PHASE_RATE_LIMITED ||
        phase == BatchArchiveWorker.PHASE_WAITING_SLOT ||
        phase == BatchArchiveWorker.PHASE_WAITING_NETWORK ||
        phase == BatchArchiveWorker.PHASE_RETRYING ||
        uiState.workStatus.isEnqueued

    val statusText = when {
        uiState.workStatus.isEnqueued || phase == BatchArchiveWorker.PHASE_WAITING_NETWORK ->
            "Offline · auto-resumes when connected"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_RATE_LIMITED && liveRemainingSeconds > 0 ->
            "Rate limit backoff · ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_WAITING_SLOT && liveRemainingSeconds > 0 ->
            "Checking SPN2 slot · ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_RETRYING && liveRemainingSeconds > 0 ->
            "Auto-retry in ${liveRemainingSeconds}s · #${uiState.workStatus.currentIndex}/${uiState.totalCount}"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_COOLDOWN && liveRemainingSeconds > 0 ->
            "Next in ${liveRemainingSeconds}s · #${uiState.workStatus.currentIndex}/${uiState.totalCount}"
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
        uiState.settings.isPaused && uiState.hasPendingWork -> "Paused · ${uiState.queuedCount} queued"
        uiState.totalCount > 0 && !uiState.hasPendingWork -> "All ${uiState.totalCount} processed"
        else -> "${uiState.queuedCount} queued · ${uiState.settings.cooldownSeconds}s · ${uiState.settings.maxConcurrency}x"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            color = if (isWarningPhase && uiState.isBatchActive) {
                ext.amberAccent.copy(alpha = 0.4f)
            } else {
                ext.hairlineBorder
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val indicatorColor = when {
                        isWarningPhase && uiState.isBatchActive -> ext.amberAccent
                        uiState.isBatchActive -> ext.cyanAccent
                        uiState.settings.isPaused && uiState.hasPendingWork -> ext.amberAccent
                        uiState.totalCount > 0 && !uiState.hasPendingWork -> ext.emeraldAccent
                        else -> ext.queuedSlate
                    }

                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(if (uiState.isBatchActive) pulseAlpha else 1f)
                            .clip(CircleShape)
                            .background(indicatorColor)
                    )

                    Text(
                        text = statusText,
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

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "${uiState.resolvedCount}/${uiState.totalCount}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                QuickStatLink(
                    label = "Active",
                    count = uiState.workingCount,
                    accent = if (uiState.workingCount > 0) ext.cyanAccent else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.WORKING)
                    }
                )
                QuickStatLink(
                    label = "Queued",
                    count = uiState.queuedCount,
                    accent = if (uiState.queuedCount > 0) ext.queuedSlate else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.QUEUED)
                    }
                )
                QuickStatLink(
                    label = "Saved",
                    count = uiState.archivedCount,
                    accent = if (uiState.archivedCount > 0) ext.emeraldAccent else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.SUCCESSFUL)
                    }
                )
                QuickStatLink(
                    label = "Failed",
                    count = uiState.failedCount,
                    accent = if (uiState.failedCount > 0) ext.coralError else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.FAILED)
                    }
                )
            }
        }
    }
}

@Composable
private fun QuickStatLink(
    label: String,
    count: Int,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
