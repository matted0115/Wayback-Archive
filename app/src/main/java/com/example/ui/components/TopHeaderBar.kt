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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhotoCamera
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.AppTab
import com.example.ui.HistoryFilter
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme
import com.example.worker.BatchArchiveWorker
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.ceil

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

    val activeOptionsCount = remember(uiState.settings) {
        listOf(
            uiState.settings.captureScreenshot,
            uiState.settings.captureOutlinks,
            uiState.settings.stripTrackingParams,
            uiState.settings.skipRecentlyArchived
        ).count { it }
    }

    val headerSubtitle = remember(
        uiState.activeTab,
        uiState.isBatchActive,
        uiState.workStatus.availableSlots,
        uiState.workStatus.urlsPerMinute,
        uiState.queuedCount,
        uiState.archivedCount,
        uiState.totalCount
    ) {
        when (uiState.activeTab) {
            AppTab.ARCHIVE -> when {
                uiState.isBatchActive && uiState.workStatus.urlsPerMinute > 0.1f ->
                    "SPN2 Burst · ${String.format(Locale.US, "%.1f", uiState.workStatus.urlsPerMinute)}/min"
                uiState.isBatchActive && uiState.workStatus.availableSlots >= 0 ->
                    "SPN2 Live · ${uiState.workStatus.availableSlots} slots open"
                uiState.isBatchActive -> "SPN2 Engine · Active"
                uiState.queuedCount > 0 -> "${uiState.queuedCount} queued · Ready to archive"
                uiState.archivedCount > 0 -> "${uiState.archivedCount} snapshots archived"
                else -> "SPN2 High-Speed Archiver"
            }
            AppTab.HISTORY -> if (uiState.totalCount > 0) {
                "${uiState.totalCount} records · ${uiState.archivedCount} archived"
            } else {
                "Local Archive Vault"
            }
            AppTab.TOOLS -> "CDX Index & Live Server Monitor"
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = if (compact) 16.dp else 18.dp)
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                modifier = Modifier.weight(1f)
            ) {
                PrismBrandEmblem(
                    isActive = uiState.isBatchActive,
                    size = if (compact) 32.dp else 36.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    AnimatedContent(
                        targetState = uiState.activeTab,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
                        label = "header_title"
                    ) { tab ->
                        Text(
                            text = when (tab) {
                                AppTab.ARCHIVE -> stringResource(R.string.app_name)
                                AppTab.HISTORY -> stringResource(R.string.tab_history)
                                AppTab.TOOLS -> stringResource(R.string.tab_tools)
                            },
                            style = if (compact) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.headlineSmall
                            },
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = headerSubtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (uiState.isBatchActive) JetBrainsMonoFamily else MaterialTheme.typography.labelSmall.fontFamily
                        ),
                        color = if (uiState.isBatchActive) ext.cyanAccent.copy(alpha = 0.90f) else ext.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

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
                    shape = RoundedCornerShape(15.dp),
                    color = ext.surfaceGlass,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = if (uiState.credentials.isConfigured) {
                                listOf(ext.specularEdge, ext.hairlineBorder)
                            } else {
                                listOf(ext.amberAccent.copy(alpha = 0.78f), ext.amberAccent.copy(alpha = 0.30f))
                            }
                        )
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
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = if (uiState.credentials.isConfigured) "Keys" else "Set Keys",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Box {
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSettings()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("engine_settings_button"),
                        shape = RoundedCornerShape(15.dp),
                        color = if (activeOptionsCount > 0) ext.cyanContainer.copy(alpha = 0.55f) else ext.surfaceGlass,
                        border = BorderStroke(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                colors = if (activeOptionsCount > 0) {
                                    listOf(ext.cyanAccent.copy(alpha = 0.65f), ext.cyanAccent.copy(alpha = 0.22f))
                                } else {
                                    listOf(ext.specularEdge, ext.hairlineBorder)
                                }
                            )
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.settings_button_desc),
                                tint = if (activeOptionsCount > 0) ext.cyanAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (activeOptionsCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = ext.cyanAccent,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = (-3).dp)
                                .size(17.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = activeOptionsCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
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
 * Geometric Obsidian Prism brand emblem rendered cleanly via Compose [Canvas].
 */
@Composable
private fun PrismBrandEmblem(
    isActive: Boolean,
    size: androidx.compose.ui.unit.Dp
) {
    val ext = WaybackTheme.extendedColors
    val pulseAlpha = if (isActive) {
        val infinite = rememberInfiniteTransition(label = "emblem_pulse")
        val anim by infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1_100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "emblem_glow"
        )
        anim
    } else {
        0.55f
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    ext.cyanAccent.copy(alpha = if (isActive) 0.8f else 0.45f),
                    ext.violetAccent.copy(alpha = if (isActive) 0.65f else 0.25f)
                )
            )
        ),
        modifier = Modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ext.cyanAccent.copy(alpha = 0.24f * pulseAlpha),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = Offset(cx, cy)
            )

            // Outer faceted crystal diamond
            val diamond = Path().apply {
                moveTo(cx, h * 0.16f)
                lineTo(w * 0.82f, cy)
                lineTo(cx, h * 0.84f)
                lineTo(w * 0.18f, cy)
                close()
            }
            drawPath(
                path = diamond,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ext.cyanAccent.copy(alpha = 0.26f),
                        ext.emeraldAccent.copy(alpha = 0.18f),
                        ext.violetAccent.copy(alpha = 0.24f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            drawPath(
                path = diamond,
                brush = Brush.linearGradient(
                    colors = listOf(ext.cyanAccent, ext.emeraldAccent, ext.violetAccent),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                style = Stroke(
                    width = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Inner specular prism ridge
            drawLine(
                color = Color.White.copy(alpha = 0.72f),
                start = Offset(cx, h * 0.24f),
                end = Offset(cx, h * 0.76f),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Flagship Obsidian Glass Command Telemetry HUD:
 * Pairs a compact 44dp [ArchiveTelemetryRing], live lane equalizer bars, open slot badge,
 * throughput readout, and tappable Archived / Failed rolling counters in a single high-density card.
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

    var liveRemainingSeconds by remember(uiState.workStatus.cooldownUntilMs, uiState.isBatchActive) {
        mutableIntStateOf(
            if (uiState.isBatchActive && uiState.workStatus.cooldownUntilMs > 0L) {
                ((uiState.workStatus.cooldownUntilMs - System.currentTimeMillis()) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
            } else {
                0
            }
        )
    }
    LaunchedEffect(uiState.workStatus.cooldownUntilMs, uiState.isBatchActive) {
        if (!uiState.isBatchActive || uiState.workStatus.cooldownUntilMs <= 0L) {
            liveRemainingSeconds = 0
            return@LaunchedEffect
        }
        while (uiState.isBatchActive && uiState.workStatus.cooldownUntilMs > 0L) {
            val left = ((uiState.workStatus.cooldownUntilMs - System.currentTimeMillis() + 500L) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            liveRemainingSeconds = left
            if (left <= 0) break
            delay(1_000L)
        }
    }

    val phase = uiState.workStatus.phase
    val isOfflinePhase = phase == BatchArchiveWorker.PHASE_WAITING_NETWORK
    val isWarningPhase = phase == BatchArchiveWorker.PHASE_RATE_LIMITED ||
        phase == BatchArchiveWorker.PHASE_WAITING_SLOT ||
        isOfflinePhase

    val statusText = when {
        isOfflinePhase ->
            "Offline · auto-resumes"
        uiState.workStatus.isEnqueued ->
            "Starting SPN2 pipeline…"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_RATE_LIMITED && liveRemainingSeconds > 0 ->
            "Rate limit (429) · ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_WAITING_SLOT && liveRemainingSeconds > 0 ->
            "Slots busy · probe in ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_SUBMITTING -> {
            val updating = uiState.workingCount
            if (updating > 0) "Bursting · $updating active" else "Submitting burst…"
        }
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_PROCESSING -> {
            val updating = uiState.workStatus.activeJobCount.coerceAtLeast(uiState.workingCount).coerceAtLeast(1)
            "$updating capturing live"
        }
        uiState.workStatus.isRunning && phase == BatchArchiveWorker.PHASE_COOLDOWN && liveRemainingSeconds > 0 ->
            "Next burst in ${liveRemainingSeconds}s"
        uiState.workStatus.isRunning && uiState.workStatus.statusDetail.isNotBlank() ->
            uiState.workStatus.statusDetail
        uiState.settings.isPaused && uiState.hasPendingWork ->
            "Paused · ${uiState.queuedCount} queued"
        uiState.totalCount > 0 && !uiState.hasPendingWork ->
            "Batch complete · ${uiState.archivedCount} saved"
        else -> {
            val paceText = if (uiState.settings.cooldownSeconds == 0) "Burst 0s" else "${uiState.settings.cooldownSeconds}s pace"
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

    val percentText = "${uiState.progressPercent}%"
    val remainingPending = uiState.queuedCount + uiState.workingCount
    val etaLabel = remember(uiState.workStatus.isRunning, uiState.workStatus.urlsPerMinute, remainingPending) {
        if (!uiState.workStatus.isRunning || remainingPending <= 0 || uiState.workStatus.urlsPerMinute < 0.25f) {
            null
        } else {
            val etaMinutes = remainingPending.toFloat() / uiState.workStatus.urlsPerMinute
            when {
                etaMinutes < 1f -> "~${ceil(etaMinutes * 60f).toInt().coerceAtLeast(5)}s"
                etaMinutes < 60f -> "~${ceil(etaMinutes).toInt()}m"
                else -> {
                    val hrs = (etaMinutes / 60f).toInt()
                    val mins = (etaMinutes % 60f).toInt()
                    if (mins > 0) "~${hrs}h${mins}m" else "~${hrs}h"
                }
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_status_strip"),
        shape = RoundedCornerShape(20.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = when {
                    isWarningPhase && uiState.isBatchActive -> listOf(
                        ext.amberAccent.copy(alpha = 0.65f),
                        ext.amberAccent.copy(alpha = 0.22f)
                    )
                    uiState.isBatchActive -> listOf(
                        ext.cyanAccent.copy(alpha = 0.62f),
                        ext.emeraldAccent.copy(alpha = 0.34f),
                        ext.violetAccent.copy(alpha = 0.26f)
                    )
                    else -> listOf(ext.specularEdge, ext.hairlineBorder)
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
                            alpha = 0.13f,
                            centerXFraction = 0.14f,
                            centerYFraction = 0.4f
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArchiveTelemetryRing(
                    progress = uiState.progressFraction,
                    percentText = percentText,
                    isActive = uiState.isBatchActive,
                    isWarning = isWarningPhase,
                    size = 44.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isWarningPhase && uiState.isBatchActive) {
                                ext.amberAccent
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (uiState.isBatchActive) {
                            LaneActivityVisualizer(
                                activeLanes = uiState.workStatus.activeJobCount.coerceAtLeast(uiState.workingCount),
                                maxLanes = uiState.settings.maxConcurrency.coerceIn(3, 5),
                                isActive = true,
                                isWarning = isWarningPhase
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (uiState.totalCount > 0) {
                            HudMicroBadge(
                                text = "${uiState.resolvedCount}/${uiState.totalCount}",
                                accent = if (uiState.resolvedCount >= uiState.totalCount) ext.emeraldAccent else ext.textMuted
                            )
                        }

                        if (uiState.workStatus.isRunning && uiState.workStatus.availableSlots >= 0) {
                            val slots = uiState.workStatus.availableSlots
                            val slotAccent = if (slots > 0) ext.cyanAccent else ext.amberAccent
                            HudMicroBadge(
                                text = "$slots free",
                                accent = slotAccent
                            )
                        } else {
                            HudMicroBadge(
                                text = uiState.settings.engineMode.shortLabel,
                                accent = when (uiState.settings.engineMode) {
                                    com.example.data.model.ArchivingEngineMode.HYBRID_CDX_SPN2 -> ext.violetAccent
                                    com.example.data.model.ArchivingEngineMode.STEALTH_SAFE -> ext.amberAccent
                                    com.example.data.model.ArchivingEngineMode.TURBO_BURST -> ext.cyanAccent
                                }
                            )
                        }

                        if (uiState.workStatus.isRunning && uiState.workStatus.urlsPerMinute > 0.1f) {
                            HudMicroBadge(
                                text = "${String.format(Locale.US, "%.1f", uiState.workStatus.urlsPerMinute)}/m",
                                accent = ext.emeraldAccent
                            )
                        } else if (!uiState.workStatus.isRunning) {
                            HudMicroBadge(
                                text = uiState.settings.powerMode.shortLabel,
                                accent = ext.queuedSlate
                            )
                        }

                        if (uiState.workStatus.isRunning && uiState.workStatus.cdxSkippedCount > 0) {
                            HudMicroBadge(
                                text = "${uiState.workStatus.cdxSkippedCount} CDX",
                                accent = ext.violetAccent
                            )
                        } else if (uiState.workStatus.isRunning && uiState.workStatus.ecoModeActive) {
                            HudMicroBadge(
                                text = "Eco",
                                accent = ext.emeraldAccent
                            )
                        } else if (etaLabel != null) {
                            HudMicroBadge(
                                text = etaLabel,
                                accent = ext.indigoAccent
                            )
                        } else if (uiState.settings.captureScreenshot) {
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
                                        contentDescription = null,
                                        tint = ext.violetAccent,
                                        modifier = Modifier.size(10.dp)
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
                    }
                }

                // Tappable compact outcome chips (Archived & Failed)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
            }

            // Live throughput waveform sparkline when archiving actively with telemetry samples
            if (uiState.workStatus.isRunning && uiState.workStatus.throughputSamples.size >= 2) {
                ThroughputSparklineCanvas(
                    samples = uiState.workStatus.throughputSamples,
                    accentColor = if (isWarningPhase) ext.amberAccent else ext.cyanAccent,
                    secondaryColor = if (isWarningPhase) ext.amberAccent else ext.emeraldAccent,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
                )
            }

            // Sleek integrated 3dp bottom progress / live beam
            if (uiState.isBatchActive) {
                ActiveCaptureShimmerBar(
                    accentColor = indicatorColor,
                    secondaryColor = if (isWarningPhase) ext.amberAccent else ext.emeraldAccent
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
                                    colors = listOf(ext.cyanAccent, ext.emeraldAccent, ext.violetAccent)
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun HudMicroBadge(
    text: String,
    accent: Color
) {
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            ),
            color = accent,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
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
        color = if (count > 0) accent.copy(alpha = 0.15f) else ext.surfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (count > 0) accent.copy(alpha = 0.38f) else ext.hairlineBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AnimatedCounterText(
                count = count,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (count > 0) accent else ext.textMuted
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = if (count > 0) accent.copy(alpha = 0.90f) else ext.textMuted
            )
        }
    }
}
