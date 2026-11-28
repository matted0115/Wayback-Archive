package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
    onStartBatch: () -> Unit,
    onPauseBatch: () -> Unit,
    onResumeBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onRetryFailed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val detectedCount = uiState.detectedInputUrls.size
    val showStatusStrip = detectedCount > 0 ||
        uiState.settings.stripTrackingParams ||
        uiState.settings.captureOutlinks ||
        uiState.settings.skipRecentlyArchived

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(26.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = if (uiState.isBatchActive) {
                    listOf(ext.cyanAccent.copy(alpha = 0.45f), ext.hairlineBorder)
                } else {
                    listOf(ext.hairlineBorderStrong, ext.hairlineBorder)
                }
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Subtle active-option pills + live detected-links badge
            AnimatedVisibility(
                visible = showStatusStrip,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.settings.captureOutlinks) {
                            OptionActiveBadge(
                                icon = Icons.Rounded.AccountTree,
                                text = "Outlinks ON",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSettings()
                                },
                                testTag = "outlinks_active_pill"
                            )
                        }
                        if (uiState.settings.stripTrackingParams) {
                            OptionActiveBadge(
                                icon = Icons.Rounded.FilterAlt,
                                text = if (uiState.cleanedTrackingCount > 0) {
                                    "Cleaned (${uiState.cleanedTrackingCount})"
                                } else {
                                    "Clean URLs ON"
                                },
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSettings()
                                },
                                testTag = "tracking_cleaner_active_pill"
                            )
                        }
                        if (uiState.settings.skipRecentlyArchived) {
                            OptionActiveBadge(
                                icon = Icons.Rounded.Tune,
                                text = "Skip 24h",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSettings()
                                },
                                testTag = "skip_recent_active_pill"
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = detectedCount > 0,
                        enter = fadeIn() + scaleIn(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ),
                        exit = fadeOut() + scaleOut()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ext.emeraldContainer,
                            border = BorderStroke(1.dp, ext.emeraldAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("detected_links_badge")
                        ) {
                            Text(
                                text = "$detectedCount ${if (detectedCount == 1) "link" else "links"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.emeraldAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Straightforward multi-URL input box with one-tap Paste / Clear action
            OutlinedTextField(
                value = uiState.inputText,
                onValueChange = onInputTextChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp, max = 116.dp)
                    .testTag("multi_url_input"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textMuted
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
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
                                .padding(end = 6.dp)
                                .size(38.dp)
                                .testTag("clear_input_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear input text",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPasteClipboard()
                            },
                            shape = RoundedCornerShape(11.dp),
                            color = ext.surfaceElevated,
                            border = BorderStroke(1.dp, ext.hairlineBorderStrong),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .height(38.dp)
                                .testTag("paste_clipboard_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = "Paste links from clipboard",
                                    tint = ext.cyanAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Paste",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.cyanAccent
                                )
                            }
                        }
                    }
                }
            )

            // Instant Queue CTA when valid URLs are detected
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
                    shape = RoundedCornerShape(14.dp),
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
                        text = "Save $detectedCount URL${if (detectedCount == 1) "" else "s"} to Queue",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Simple utility row: Import .txt, Options (delay + outlinks + tracking filter), Retry
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DockActionChip(
                    icon = Icons.Rounded.FileUpload,
                    label = "Import .txt",
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onImportFile()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_file_button")
                )

                val effectiveLanes = if (uiState.settings.captureOutlinks) {
                    minOf(uiState.settings.maxConcurrency, 2)
                } else {
                    uiState.settings.maxConcurrency
                }
                val pacePrefix = if (uiState.settings.smartAutoPace) "Auto " else ""
                DockActionChip(
                    icon = Icons.Rounded.Tune,
                    label = "${pacePrefix}${uiState.settings.cooldownSeconds}s · ${effectiveLanes}x",
                    accentColor = ext.cyanAccent,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSettings()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cooldown_chip_button")
                )

                if (uiState.failedCount > 0) {
                    DockActionChip(
                        icon = Icons.Rounded.Refresh,
                        label = "Retry (${uiState.failedCount})",
                        accentColor = ext.amberAccent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRetryFailed()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("retry_failed_button")
                    )
                }
            }

            // Bold primary Start / Pause / Resume / Stop button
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
                when (mode) {
                    TransportMode.RUNNING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPauseBatch()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("pause_batch_button"),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.amberAccent,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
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
                                    .height(54.dp)
                                    .testTag("cancel_batch_button"),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ext.coralError
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.cancel_batch_action),
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.cancel_batch_action),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }

                    TransportMode.PAUSED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onResumeBatch()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("resume_batch_button"),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.cyanAccent,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${stringResource(R.string.resume_batch_action)} (${uiState.queuedCount})",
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
                                    .height(54.dp)
                                    .testTag("cancel_paused_button"),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ext.coralError
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.cancel_batch_action),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }

                    TransportMode.IDLE -> {
                        val canStart = uiState.queuedCount > 0 || uiState.workingCount > 0
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartBatch()
                            },
                            enabled = canStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("start_batch_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.cyanAccent,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = ext.surfaceElevated,
                                disabledContentColor = ext.textMuted
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (canStart) {
                                    "${stringResource(R.string.start_batch_action)} · ${uiState.queuedCount + uiState.workingCount}"
                                } else {
                                    stringResource(R.string.start_batch_action)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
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
private fun OptionActiveBadge(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    testTag: String
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = ext.cyanContainer,
        border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.4f)),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ext.cyanAccent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = ext.cyanAccent
            )
        }
    }
}

@Composable
private fun DockActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.hairlineBorderStrong)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = accentColor,
                maxLines = 1
            )
        }
    }
}
