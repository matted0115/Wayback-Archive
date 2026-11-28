package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
    val hasActiveBadges = uiState.settings.stripTrackingParams ||
        uiState.settings.captureOutlinks ||
        uiState.settings.skipRecentlyArchived

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        shape = RoundedCornerShape(22.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = if (uiState.isBatchActive) {
                    listOf(ext.cyanAccent.copy(alpha = 0.42f), ext.hairlineBorder)
                } else {
                    listOf(ext.hairlineBorderStrong, ext.hairlineBorder)
                }
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Subtle option badges ONLY when optional filters are turned on
            AnimatedVisibility(
                visible = hasActiveBadges,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.settings.captureOutlinks) {
                        OptionActiveBadge(
                            icon = Icons.Rounded.AccountTree,
                            text = "Outlinks",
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
                                "Clean (${uiState.cleanedTrackingCount})"
                            } else {
                                "Clean URLs"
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
                    shape = RoundedCornerShape(14.dp),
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
                                border = BorderStroke(1.dp, ext.hairlineBorderStrong),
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
                    shape = RoundedCornerShape(14.dp),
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
                                shape = RoundedCornerShape(15.dp),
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
                                shape = RoundedCornerShape(15.dp),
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
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onResumeBatch()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("resume_batch_button"),
                                shape = RoundedCornerShape(15.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.cyanAccent,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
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
                                    .height(50.dp)
                                    .testTag("cancel_paused_button"),
                                shape = RoundedCornerShape(15.dp),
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
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onStartBatch()
                                },
                                enabled = canStart,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("start_batch_button"),
                                shape = RoundedCornerShape(15.dp),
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
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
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
                            shape = RoundedCornerShape(15.dp),
                            color = ext.amberContainer.copy(alpha = 0.6f),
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ext.cyanAccent,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = ext.cyanAccent
            )
        }
    }
}
