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
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme
import com.example.worker.BatchArchiveWorker
import kotlinx.coroutines.delay
import java.util.Locale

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

    val pulseAlpha = if (uiState.isBatchActive) {
        val pulseTransition = rememberInfiniteTransition(label = "live_pulse")
        val anim by pulseTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_alpha"
        )
        anim
    } else {
        1f
    }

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
            "Adaptive cooldown · ${liveRemainingSeconds}s"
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
        else -> "${uiState.queuedCount} queued · ${if (uiState.settings.smartAutoPace) "Auto " else ""}${uiState.settings.cooldownSeconds}s · ${uiState.settings.maxConcurrency}x"
    }

    val indicatorColor = when {
        isWarningPhase && uiState.isBatchActive -> ext.amberAccent
        uiState.isBatchActive -> ext.cyanAccent
        uiState.settings.isPaused && uiState.hasPendingWork -> ext.amberAccent
        uiState.totalCount > 0 && !uiState.hasPendingWork -> ext.emeraldAccent
        else -> ext.queuedSlate
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = when {
                    isWarningPhase && uiState.isBatchActive -> listOf(
                        ext.amberAccent.copy(alpha = 0.55f),
                        ext.amberAccent.copy(alpha = 0.2f)
                    )
                    uiState.isBatchActive -> listOf(
                        ext.cyanAccent.copy(alpha = 0.52f),
                        ext.emeraldAccent.copy(alpha = 0.22f)
                    )
                    else -> listOf(ext.hairlineBorderStrong, ext.hairlineBorder)
                }
            )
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
            verticalArrangement = Arrangement.spacedBy(9.dp)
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
                    size = 54.dp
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

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = "${uiState.resolvedCount}/${uiState.totalCount}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = ext.cyanAccent
                        )
                    }

                    // Live telemetry badges: equalizer lanes + throughput (urls/min) + adaptive pace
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
                            val rate = uiState.workStatus.urlsPerMinute
                            if (rate > 0.1f) {
                                Surface(
                                    shape = CircleShape,
                                    color = ext.emeraldContainer,
                                    border = BorderStroke(1.dp, ext.emeraldAccent.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", rate)}/min",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        ),
                                        color = ext.emeraldAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            val paceMs = uiState.workStatus.effectivePaceMs
                            if (paceMs > 0L) {
                                val paceLabel = String.format(Locale.US, "%.1fs", paceMs / 1000.0)
                                Surface(
                                    shape = CircleShape,
                                    color = ext.cyanContainer,
                                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = if (uiState.settings.smartAutoPace) "Auto $paceLabel" else "Pace $paceLabel",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        ),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickStatLink(
                    label = "Active",
                    count = uiState.workingCount,
                    accent = if (uiState.workingCount > 0) ext.cyanAccent else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.WORKING)
                    },
                    modifier = Modifier.weight(1f)
                )
                QuickStatLink(
                    label = "Queued",
                    count = uiState.queuedCount,
                    accent = if (uiState.queuedCount > 0) ext.queuedSlate else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.QUEUED)
                    },
                    modifier = Modifier.weight(1f)
                )
                QuickStatLink(
                    label = "Saved",
                    count = uiState.archivedCount,
                    accent = if (uiState.archivedCount > 0) ext.emeraldAccent else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.SUCCESSFUL)
                    },
                    modifier = Modifier.weight(1f)
                )
                QuickStatLink(
                    label = "Failed",
                    count = uiState.failedCount,
                    accent = if (uiState.failedCount > 0) ext.coralError else ext.textMuted,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.FAILED)
                    },
                    modifier = Modifier.weight(1f)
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = ext.surfaceElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, if (count > 0) accent.copy(alpha = 0.25f) else ext.hairlineBorder),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AnimatedCounterText(
                count = count,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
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
