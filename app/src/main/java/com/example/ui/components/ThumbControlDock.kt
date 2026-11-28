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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    onAddUrls: () -> Unit,
    onImportFile: () -> Unit,
    onExportResults: () -> Unit,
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
    var isInputExpanded by rememberSaveable { mutableStateOf(true) }

    val detectedCount = uiState.detectedInputUrls.size

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .imePadding(),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = ext.surfaceObsidian,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Dock header row: Smart URL composer toggle + live detected links badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isInputExpanded = !isInputExpanded
                    },
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("toggle_url_input_button"),
                    shape = CircleShape,
                    color = ext.surfaceElevated,
                    border = BorderStroke(1.dp, ext.hairlineBorderStrong)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = ext.cyanAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isInputExpanded) "URL Input" else "Add URLs",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Live badge of detected HTTP/HTTPS URLs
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
                            text = "$detectedCount ${if (detectedCount == 1) "link" else "links"} detected",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.emeraldAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Expandable Multi-URL smart text field
            AnimatedVisibility(
                visible = isInputExpanded,
                enter = fadeIn() + expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = onInputTextChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 76.dp, max = 132.dp)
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
                        maxLines = 5,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            focusedBorderColor = ext.cyanAccent,
                            unfocusedBorderColor = ext.hairlineBorderStrong,
                            cursorColor = ext.cyanAccent
                        ),
                        trailingIcon = if (uiState.inputText.isNotEmpty()) {
                            {
                                Surface(
                                    onClick = { onInputTextChanged("") },
                                    shape = CircleShape,
                                    color = ext.surfaceElevated,
                                    modifier = Modifier.size(32.dp)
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
                            }
                        } else null
                    )

                    AnimatedVisibility(
                        visible = detectedCount > 0,
                        enter = fadeIn() + expandVertically(),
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
                                text = "Queue $detectedCount Unique URL${if (detectedCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Secondary thumb-zone utility row: Import, Export, Cooldown chip, Retry Failed
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockActionChip(
                    icon = Icons.Rounded.FileUpload,
                    label = stringResource(R.string.import_file_action),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onImportFile()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_file_button")
                )

                DockActionChip(
                    icon = Icons.Rounded.FileDownload,
                    label = stringResource(R.string.export_results_action),
                    enabled = uiState.totalCount > 0,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExportResults()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_results_button")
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
                            .weight(1.15f)
                            .testTag("retry_failed_button")
                    )
                } else {
                    DockActionChip(
                        icon = Icons.Rounded.Timer,
                        label = "${uiState.settings.cooldownSeconds}s Delay",
                        accentColor = ext.cyanAccent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSettings()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cooldown_chip_button")
                    )
                }
            }

            HorizontalDivider(color = ext.hairlineBorder, thickness = 1.dp)

            // Primary thumb-zone transport bar (Start / Pause / Resume / Cancel)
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
                                shape = RoundedCornerShape(16.dp),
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
                                Spacer(modifier = Modifier.width(8.dp))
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
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ext.coralError.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = ext.coralError
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.cancel_batch_action),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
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
                                shape = RoundedCornerShape(16.dp),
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
                                shape = RoundedCornerShape(16.dp),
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
                        val canStart = uiState.queuedCount > 0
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
                            shape = RoundedCornerShape(16.dp),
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
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (canStart) {
                                    "${stringResource(R.string.start_batch_action)} · ${uiState.queuedCount} URL${if (uiState.queuedCount == 1) "" else "s"}"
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
private fun DockActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) ext.surfaceElevated else ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) ext.hairlineBorderStrong else ext.hairlineBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accentColor else ext.textMuted,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) accentColor else ext.textMuted,
                maxLines = 1
            )
        }
    }
}
