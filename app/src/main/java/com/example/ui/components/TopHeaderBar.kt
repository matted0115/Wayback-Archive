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
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = if (compact) 16.dp else 20.dp)
            .padding(
                top = if (compact) 6.dp else 10.dp,
                bottom = if (compact) 4.dp else 6.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = uiState.activeTab,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                label = "header_title",
                modifier = Modifier.weight(1f)
            ) { tab ->
                Text(
                    text = when (tab) {
                        AppTab.ARCHIVE -> stringResource(R.string.app_name)
                        AppTab.HISTORY -> stringResource(R.string.tab_history)
                        AppTab.TOOLS -> stringResource(R.string.tab_tools)
                    },
                    style = if (compact) {
                        MaterialTheme.typography.headlineSmall
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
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
                        color = if (hasActiveOptions) ext.cyanAccent.copy(alpha = 0.5f) else ext.hairlineBorder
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
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCredentials()
                    }
                    .testTag("missing_keys_banner"),
                shape = RoundedCornerShape(14.dp),
                color = ext.amberContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, ext.amberAccent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = ext.amberAccent,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = stringResource(R.string.credentials_missing_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Ultra-clean, single-strip live batch status HUD (~54dp) that shows live submission/rate-limit
 * status, throughput, and tappable Archived / Failed counts without cramping the URL queue.
 */
@Composable
fun LiveStatusStrip(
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
        label = "strip_progress"
    )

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

    val pulseAlpha = if (uiState.isBatchActive) {
        val pulse = rememberInfiniteTransition(label = "strip_pulse")
        val anim by pulse.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "strip_pulse_alpha"
        )
        anim
    } else {
        1f
    }

    val phase = uiState.workStatus.phase
    val isWarningPhase = phase == BatchArchiveWorker.PHASE_RATE_LIMITED ||
        phase == BatchArchiveWorker.PHASE_WAITING_SLOT ||
        phase == BatchArchiveWorker.PHASE_WAITING_NETWORK ||
        uiState.workStatus.isEnqueued

    val statusText = when {
        uiState.workStatus.isEnqueued || phase == BatchArchiveWorker.PHASE_WAITING_NETWORK ->
            "Offline · auto-resumes on reconnect"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_RATE_LIMITED && liveRemainingSeconds > 0 ->
            "Rate limited (429) · ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_WAITING_SLOT && liveRemainingSeconds > 0 ->
            "Slots busy · checking in ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_SUBMITTING -> {
            val updating = uiState.workingCount
            if (updating > 0) "Submitting · $updating updating" else "Submitting…"
        }
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_PROCESSING -> {
            val updating = uiState.workStatus.activeJobCount.coerceAtLeast(uiState.workingCount).coerceAtLeast(1)
            "$updating updating"
        }
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_COOLDOWN && liveRemainingSeconds > 0 ->
            "Next in ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && uiState.workStatus.statusDetail.isNotBlank() ->
            uiState.workStatus.statusDetail
        uiState.settings.isPaused && uiState.hasPendingWork ->
            "Paused · ${uiState.queuedCount} left"
        uiState.totalCount > 0 && !uiState.hasPendingWork ->
            "Done · ${uiState.archivedCount} archived"
        else -> {
            val paceText = if (uiState.settings.cooldownSeconds == 0) "Instant" else "${uiState.settings.cooldownSeconds}s"
            "${uiState.queuedCount} queued · $paceText"
        }
    }

    val indicatorColor = when {
        phase == BatchArchiveWorker.PHASE_RATE_LIMITED && uiState.isBatchActive -> ext.amberAccent
        isWarningPhase && uiState.isBatchActive -> ext.amberAccent
        uiState.isBatchActive -> ext.cyanAccent
        uiState.settings.isPaused && uiState.hasPendingWork -> ext.amberAccent
        uiState.totalCount > 0 && !uiState.hasPendingWork -> ext.emeraldAccent
        else -> ext.queuedSlate
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_status_strip"),
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                colors = when {
                    isWarningPhase && uiState.isBatchActive -> listOf(
                        ext.amberAccent.copy(alpha = 0.55f),
                        ext.amberAccent.copy(alpha = 0.22f)
                    )
                    uiState.isBatchActive -> listOf(
                        ext.cyanAccent.copy(alpha = 0.5f),
                        ext.emeraldAccent.copy(alpha = 0.25f)
                    )
                    else -> listOf(ext.hairlineBorderStrong, ext.hairlineBorder)
                }
            )
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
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
                    fontWeight = FontWeight.SemiBold,
                    color = if (isWarningPhase && uiState.isBatchActive) {
                        ext.amberAccent
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (uiState.workStatus.isRunning && uiState.workStatus.availableSlots >= 0) {
                    val slots = uiState.workStatus.availableSlots
                    val slotAccent = if (slots > 0) ext.cyanAccent else ext.amberAccent
                    Surface(
                        shape = CircleShape,
                        color = slotAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, slotAccent.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (slots > 0) "$slots free" else "0 free",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = slotAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                } else if (uiState.workStatus.isRunning && uiState.workStatus.urlsPerMinute > 0.1f) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", uiState.workStatus.urlsPerMinute)}/m",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = ext.cyanAccent
                    )
                }

                // Tappable compact outcome chips (Archived & Failed)
                CompactOutcomeChip(
                    count = uiState.archivedCount,
                    label = "Saved",
                    accent = ext.emeraldAccent,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToHistoryFilter(HistoryFilter.SUCCESSFUL)
                    }
                )

                if (uiState.failedCount > 0) {
                    CompactOutcomeChip(
                        count = uiState.failedCount,
                        label = "Fail",
                        accent = ext.coralError,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onJumpToHistoryFilter(HistoryFilter.FAILED)
                        }
                    )
                }
            }

            // Sleek integrated 3dp bottom progress / live beam
            if (uiState.isBatchActive) {
                ActiveCaptureShimmerBar(
                    accentColor = indicatorColor,
                    secondaryColor = ext.emeraldAccent
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(ext.surfaceElevated)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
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
}

@Composable
private fun CompactOutcomeChip(
    count: Int,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (count > 0) accent.copy(alpha = 0.14f) else ext.surfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (count > 0) accent.copy(alpha = 0.35f) else ext.hairlineBorder
        )
    ) {
        Text(
            text = "$count $label",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = if (count > 0) accent else ext.textMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
