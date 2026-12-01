package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme

@Composable
fun ThumbControlDock(
    uiState: MainUiState,
    onInputTextChanged: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onAddUrls: () -> Unit,
    onImportFile: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleCaptureScreenshot: (Boolean) -> Unit,
    onToggleCaptureOutlinks: (Boolean) -> Unit,
    onToggleStripTracking: (Boolean) -> Unit,
    onToggleDelayWbAvailability: (Boolean) -> Unit,
    onStartBatch: () -> Unit,
    onPauseBatch: () -> Unit,
    onResumeBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onRetryFailed: () -> Unit,
    horizontalPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val detectedCount = uiState.detectedInputUrls.size

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        shape = RoundedCornerShape(24.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = if (uiState.isBatchActive) {
                    listOf(ext.cyanAccent.copy(alpha = 0.55f), ext.hairlineBorder)
                } else {
                    listOf(ext.specularEdge, ext.hairlineBorder)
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
                            color = ext.cyanAccent,
                            alpha = 0.08f,
                            centerXFraction = 0.5f,
                            centerYFraction = 0.0f
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // One-tap Quick Feature Strip: Screenshot, Fast Index, Outlinks, Clean URLs, Speed Preset
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickFeatureTogglePill(
                    icon = Icons.Rounded.PhotoCamera,
                    label = "Screenshot",
                    active = uiState.settings.captureScreenshot,
                    activeColor = ext.violetAccent,
                    activeContainer = ext.violetContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleCaptureScreenshot(!uiState.settings.captureScreenshot)
                    },
                    testTag = "quick_toggle_screenshot"
                )

                val fastIndexEffective = uiState.settings.delayWbAvailability && !uiState.settings.captureScreenshot
                QuickFeatureTogglePill(
                    icon = Icons.Rounded.Bolt,
                    label = if (uiState.settings.captureScreenshot) "Live Index" else "Fast Index",
                    active = fastIndexEffective,
                    activeColor = ext.emeraldAccent,
                    activeContainer = ext.emeraldContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleDelayWbAvailability(!uiState.settings.delayWbAvailability)
                    },
                    testTag = "quick_toggle_fast_index"
                )

                QuickFeatureTogglePill(
                    icon = Icons.Rounded.AccountTree,
                    label = "Outlinks",
                    active = uiState.settings.captureOutlinks,
                    activeColor = ext.cyanAccent,
                    activeContainer = ext.cyanContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleCaptureOutlinks(!uiState.settings.captureOutlinks)
                    },
                    testTag = "outlinks_active_pill"
                )

                QuickFeatureTogglePill(
                    icon = Icons.Rounded.FilterAlt,
                    label = if (uiState.settings.stripTrackingParams && uiState.cleanedTrackingCount > 0) {
                        "Clean (${uiState.cleanedTrackingCount})"
                    } else {
                        "Clean URLs"
                    },
                    active = uiState.settings.stripTrackingParams,
                    activeColor = ext.cyanAccent,
                    activeContainer = ext.cyanContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleStripTracking(!uiState.settings.stripTrackingParams)
                    },
                    testTag = "tracking_cleaner_active_pill"
                )

                val speedLabel = if (uiState.settings.cooldownSeconds == 0) {
                    "Burst · ${uiState.settings.maxConcurrency}x"
                } else {
                    "${uiState.settings.cooldownSeconds}s · ${uiState.settings.maxConcurrency}x"
                }
                QuickFeatureTogglePill(
                    icon = Icons.Rounded.Speed,
                    label = speedLabel,
                    active = false,
                    activeColor = ext.cyanAccent,
                    activeContainer = ext.cyanContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSettings()
                    },
                    testTag = "quick_speed_pill"
                )
            }

            // Compact Row 1: URL input (inline Paste/Clear) + Import .txt button right beside it
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.inputText,
                    onValueChange = onInputTextChanged,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp, max = 94.dp)
                        .testTag("multi_url_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.input_placeholder),
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textMuted,
                            maxLines = 1
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    maxLines = 3,
                    shape = RoundedCornerShape(15.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        focusedBorderColor = ext.cyanAccent,
                        unfocusedBorderColor = ext.hairlineBorderStrong,
                        cursorColor = ext.cyanAccent
                    ),
                    trailingIcon = {
                        if (uiState.inputText.isNotEmpty()) {
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onInputTextChanged("")
                                },
                                shape = CircleShape,
                                color = ext.surfaceElevated,
                                modifier = Modifier
                                    .padding(end = 5.dp)
                                    .size(34.dp)
                                    .testTag("clear_input_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear input text",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPasteClipboard()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = ext.surfaceElevated,
                                border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.28f)),
                                modifier = Modifier
                                    .padding(end = 5.dp)
                                    .height(34.dp)
                                    .testTag("paste_clipboard_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = "Paste links from clipboard",
                                        tint = ext.cyanAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Paste",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ext.cyanAccent
                                    )
                                }
                            }
                        }
                    }
                )

                // Dedicated accessible 52dp Import .txt button
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onImportFile()
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("import_file_button"),
                    shape = RoundedCornerShape(15.dp),
                    color = ext.surfaceElevated,
                    border = BorderStroke(1.dp, ext.hairlineBorderStrong)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = "Import .txt file",
                            tint = ext.cyanAccent,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = ".txt",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Instant Queue CTA when valid URLs are detected in input
            AnimatedVisibility(
                visible = detectedCount > 0,
                enter = fadeIn() + expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut() + shrinkVertically()
            ) {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAddUrls()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("add_urls_button"),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.emeraldAccent,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add $detectedCount URL${if (detectedCount == 1) "" else "s"} to Queue",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Clean Primary Transport Row: Start/Pause/Resume + Stop + Retry Failed (when failed > 0)
            val transportMode = when {
                uiState.isBatchActive -> TransportMode.RUNNING
                uiState.settings.isPaused && uiState.hasPendingWork -> TransportMode.PAUSED
                else -> TransportMode.IDLE
            }

            AnimatedContent(
                targetState = transportMode,
                transitionSpec = {
                    fadeIn(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) togetherWith fadeOut()
                },
                label = "transport_bar"
            ) { mode ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (mode) {
                        TransportMode.RUNNING -> {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPauseBatch()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("pause_batch_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.amberAccent,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.pause_batch_action),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onCancelBatch()
                                },
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("cancel_batch_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ext.coralError
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.cancel_batch_action),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.cancel_batch_action),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        TransportMode.PAUSED -> {
                            LuminousPrimaryActionButton(
                                icon = Icons.Rounded.PlayArrow,
                                label = "${stringResource(R.string.resume_batch_action)} (${uiState.queuedCount})",
                                enabled = true,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onResumeBatch()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("resume_batch_button")
                            )

                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onCancelBatch()
                                },
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("cancel_paused_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ext.coralError
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.cancel_batch_action),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        TransportMode.IDLE -> {
                            val canStart = uiState.queuedCount > 0 || uiState.workingCount > 0
                            LuminousPrimaryActionButton(
                                icon = Icons.Rounded.PlayArrow,
                                label = if (canStart) {
                                    "${stringResource(R.string.start_batch_action)} · ${uiState.queuedCount + uiState.workingCount}"
                                } else {
                                    stringResource(R.string.start_batch_action)
                                },
                                enabled = canStart,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStartBatch()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("start_batch_button")
                            )
                        }
                    }

                    // One-tap Re-add / Retry Failed button whenever failed links exist
                    if (uiState.failedCount > 0) {
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRetryFailed()
                            },
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("retry_failed_button"),
                            shape = RoundedCornerShape(16.dp),
                            color = ext.amberContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, ext.amberAccent.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Retry failed links",
                                    tint = ext.amberAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "Retry ${uiState.failedCount}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.amberAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LuminousPrimaryActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(50.dp),
        shape = shape,
        color = Color.Transparent,
        border = if (!enabled) BorderStroke(1.dp, ext.hairlineBorder) else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(shape)
                .background(
                    brush = if (enabled) {
                        Brush.horizontalGradient(
                            colors = listOf(ext.cyanAccent, ext.emeraldAccent)
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(ext.surfaceElevated, ext.surfaceElevated)
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onPrimary else ext.textMuted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) MaterialTheme.colorScheme.onPrimary else ext.textMuted
                )
            }
        }
    }
}

private enum class TransportMode {
    IDLE,
    RUNNING,
    PAUSED
}

@Composable
private fun QuickFeatureTogglePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    activeContainer: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val ext = WaybackTheme.extendedColors
    val bgColor by animateColorAsState(
        targetValue = if (active) activeContainer.copy(alpha = 0.85f) else ext.surfaceElevated,
        label = "quick_pill_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) activeColor.copy(alpha = 0.58f) else ext.hairlineBorderStrong,
        label = "quick_pill_border"
    )
    val fgColor by animateColorAsState(
        targetValue = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "quick_pill_fg"
    )

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .height(34.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = fgColor
            )
        }
    }
}
