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
import androidx.compose.runtime.getValue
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
import com.example.ui.MainUiState
import com.example.ui.theme.WaybackTheme
import com.example.worker.BatchArchiveWorker

@Composable
fun TopHeaderBar(
    uiState: MainUiState,
    onOpenCredentials: () -> Unit,
    onOpenSettings: () -> Unit,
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
            .padding(top = 18.dp, bottom = 10.dp)
    ) {
        // One UI 7 expressive top header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.header_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Dedicated API Credentials button (48dp touch target)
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
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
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
                            tint = if (uiState.credentials.isConfigured) {
                                ext.cyanAccent
                            } else {
                                ext.amberAccent
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (uiState.credentials.isConfigured) "S3 Keys" else "Set Keys",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Engine settings icon button (48dp x 48dp touch target)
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
                    border = BorderStroke(1.dp, ext.hairlineBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.settings_button_desc),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Missing credentials alert strip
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
                    .padding(top = 12.dp)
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
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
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

        // Live telemetry card when queue has items
        AnimatedVisibility(
            visible = uiState.totalCount > 0,
            enter = fadeIn() + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            exit = fadeOut() + shrinkVertically()
        ) {
            BatchTelemetryCard(
                uiState = uiState,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun BatchTelemetryCard(
    uiState: MainUiState,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progressFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "batch_progress"
    )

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

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    val isRateLimited = uiState.workStatus.phase == BatchArchiveWorker.PHASE_RATE_LIMITED
                    val indicatorColor = when {
                        isRateLimited -> ext.amberAccent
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

                    val statusText = when {
                        uiState.workStatus.isRunning && uiState.workStatus.statusDetail.isNotBlank() ->
                            uiState.workStatus.statusDetail
                        uiState.workStatus.isEnqueued -> "Waiting for network…"
                        uiState.settings.isPaused && uiState.hasPendingWork -> "Paused · Ready to resume"
                        uiState.totalCount > 0 && !uiState.hasPendingWork -> "All items processed"
                        else -> "Queue armed · ${uiState.settings.cooldownSeconds}s cooldown"
                    }

                    AnimatedContent(
                        targetState = statusText,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "telemetry_status"
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isRateLimited) ext.amberAccent else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "${uiState.resolvedCount}/${uiState.totalCount}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.cyanAccent
                )
            }

            // Luminous cyan-to-emerald animated progress track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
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

            // Compact stat counters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatChip(
                    label = "Queued",
                    count = uiState.queuedCount + uiState.inFlightCount,
                    accent = ext.cyanAccent
                )
                StatChip(
                    label = "Archived",
                    count = uiState.archivedCount,
                    accent = ext.emeraldAccent
                )
                StatChip(
                    label = "Failed",
                    count = uiState.failedCount,
                    accent = if (uiState.failedCount > 0) ext.coralError else ext.textMuted
                )
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    count: Int,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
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
