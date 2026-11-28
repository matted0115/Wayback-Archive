package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BatchSettings
import com.example.ui.theme.WaybackTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    settings: BatchSettings,
    onDismiss: () -> Unit,
    onCooldownChanged: (Int) -> Unit,
    onConcurrencyChanged: (Int) -> Unit,
    onApplySpeedPreset: (cooldownSeconds: Int, maxConcurrency: Int, smartAutoPace: Boolean) -> Unit,
    onSmartAutoPaceChanged: (Boolean) -> Unit,
    onStripTrackingParamsChanged: (Boolean) -> Unit,
    onCaptureOutlinksChanged: (Boolean) -> Unit,
    onSkipFirstArchiveChanged: (Boolean) -> Unit,
    onSkipRecentlyArchivedChanged: (Boolean) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var cooldownSlider by remember(settings.cooldownSeconds) {
        mutableIntStateOf(settings.cooldownSeconds)
    }
    var lanesSlider by remember(settings.maxConcurrency) {
        mutableIntStateOf(settings.maxConcurrency)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ext.surfaceObsidian,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.cyanContainer,
                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = ext.cyanAccent,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.settings_sheet_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "High-speed SPN2 pipeline, outlinks & URL rules",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. High-Throughput Speed & Pipeline Concurrency Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.hairlineBorderStrong)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Archiving Speed Preset",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpeedPresetPill(
                            title = "Auto-Max",
                            subtitle = "4s · 8 lanes · Smart",
                            selected = settings.cooldownSeconds == 4 && settings.maxConcurrency == 8 && settings.smartAutoPace,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 4
                                lanesSlider = 8
                                onApplySpeedPreset(4, 8, true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_auto_max")
                        )
                        SpeedPresetPill(
                            title = "Swift",
                            subtitle = "3s · 12 lanes · Smart",
                            selected = settings.cooldownSeconds == 3 && settings.maxConcurrency == 12 && settings.smartAutoPace,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 3
                                lanesSlider = 12
                                onApplySpeedPreset(3, 12, true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_swift")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpeedPresetPill(
                            title = "Steady",
                            subtitle = "5s · 5 lanes · Smart",
                            selected = settings.cooldownSeconds == 5 && settings.maxConcurrency == 5 && settings.smartAutoPace,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 5
                                lanesSlider = 5
                                onApplySpeedPreset(5, 5, true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_steady")
                        )
                        SpeedPresetPill(
                            title = "Gentle",
                            subtitle = "8s · 2 lanes · Manual",
                            selected = settings.cooldownSeconds == 8 && settings.maxConcurrency == 2,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 8
                                lanesSlider = 2
                                onApplySpeedPreset(8, 2, false)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_gentle")
                        )
                    }

                    // Concurrent Active Tracked Submissions Slider (1x - 15x)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Background Tracking Lanes",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = CircleShape,
                            color = ext.cyanContainer,
                            border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "${lanesSlider}x Active",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.cyanAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Submits new links without waiting for slow Wayback status updates. Submitted links update asynchronously in batches and auto-retry on HTTP 429.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Slider(
                        value = lanesSlider.toFloat(),
                        onValueChange = { raw ->
                            val snapped = raw.roundToInt().coerceIn(
                                BatchSettings.MIN_CONCURRENCY,
                                BatchSettings.MAX_CONCURRENCY
                            )
                            if (snapped != lanesSlider) {
                                lanesSlider = snapped
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onValueChangeFinished = {
                            onConcurrencyChanged(lanesSlider)
                        },
                        valueRange = BatchSettings.MIN_CONCURRENCY.toFloat()..BatchSettings.MAX_CONCURRENCY.toFloat(),
                        steps = (BatchSettings.MAX_CONCURRENCY - BatchSettings.MIN_CONCURRENCY - 1).coerceAtLeast(0),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("concurrency_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = ext.cyanAccent,
                            activeTrackColor = ext.cyanAccent,
                            inactiveTrackColor = ext.hairlineBorderStrong
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "1x (Single)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                        Text(
                            text = "8x (Optimal)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emeraldAccent
                        )
                        Text(
                            text = "15x (Max)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }

                    // Submission Pacing Slider (1s - 60s)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cooldown_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = CircleShape,
                            color = ext.cyanContainer,
                            border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "${cooldownSlider}s",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.cyanAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Minimum gap between new URL submissions. Measured between submit timestamps so slow pages never stall other lanes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Slider(
                        value = cooldownSlider.toFloat(),
                        onValueChange = { raw ->
                            val snapped = raw.roundToInt().coerceIn(
                                BatchSettings.MIN_COOLDOWN_SECONDS,
                                BatchSettings.MAX_COOLDOWN_SECONDS
                            )
                            if (snapped != cooldownSlider) {
                                cooldownSlider = snapped
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onValueChangeFinished = {
                            onCooldownChanged(cooldownSlider)
                        },
                        valueRange = BatchSettings.MIN_COOLDOWN_SECONDS.toFloat()..BatchSettings.MAX_COOLDOWN_SECONDS.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cooldown_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = ext.cyanAccent,
                            activeTrackColor = ext.cyanAccent,
                            inactiveTrackColor = ext.hairlineBorderStrong
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "1s (Hyper)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                        Text(
                            text = "4s (No-429 Optimal)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emeraldAccent
                        )
                        Text(
                            text = "60s (Slow)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                }
            }

            // 1b. Smart Anti-429 Auto-Pacing (prevents burst -> 80s ban loops)
            OptionToggleCard(
                title = "Smart Anti-429 Auto-Pacing",
                subtitle = "Maintains smooth steady spacing right below SPN2's burst ceiling (~14 URLs/min sustained) instead of bursting 3–5 links and triggering 80s pauses. Auto-learns safe spacing if rate-limited.",
                paramTag = if (settings.smartAutoPace) "Active · Sustained max speed, zero burst stalls" else "Manual · Uses fixed delay slider strictly",
                checked = settings.smartAutoPace,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSmartAutoPaceChanged(it)
                },
                testTag = "toggle_smart_auto_pace"
            )

            // 2. Skip Recently Archived (24h) — huge speed boost for large lists
            OptionToggleCard(
                title = stringResource(R.string.skip_recent_label),
                subtitle = stringResource(R.string.skip_recent_desc),
                paramTag = if (settings.skipRecentlyArchived) "Active · if_not_archived_within=1d" else "Off · Always forces a fresh capture",
                checked = settings.skipRecentlyArchived,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSkipRecentlyArchivedChanged(it)
                },
                testTag = "toggle_skip_recent"
            )

            // 3. Archive Linked Pages / Websites Inside URL (capture_outlinks)
            OptionToggleCard(
                title = "Archive Linked Pages & Websites",
                subtitle = "Also archive outgoing links contained inside each submitted webpage (capture_outlinks=1). Auto-caps to 2 lanes to protect SPN2 slots.",
                paramTag = if (settings.captureOutlinks) "Enabled · Archiving page + outlinks" else "Off · Only submitted URLs archived",
                checked = settings.captureOutlinks,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCaptureOutlinksChanged(it)
                },
                testTag = "toggle_capture_outlinks"
            )

            // 4. Safe Optional Tracking Parameter Cleaner (Bengali / Unicode / Numeric-ID safe!)
            OptionToggleCard(
                title = "Remove Tracking Parameters",
                subtitle = "Optional (off by default). Safely strips known ad/analytics query keys (utm_*, fbclid, gclid, etc.) without touching Bengali/Unicode paths, percent-encoding, or numeric IDs.",
                paramTag = if (settings.stripTrackingParams) "Active · Safe query-only cleaning" else "Off · Exact user URLs archived untouched",
                checked = settings.stripTrackingParams,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onStripTrackingParamsChanged(it)
                },
                testTag = "toggle_strip_tracking"
            )

            // 5. Skip First Archive Check
            OptionToggleCard(
                title = stringResource(R.string.skip_first_archive_label),
                subtitle = stringResource(R.string.skip_first_archive_desc),
                paramTag = "skip_first_archive=1",
                checked = settings.skipFirstArchive,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSkipFirstArchiveChanged(it)
                },
                testTag = "toggle_skip_first_archive"
            )

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun SpeedPresetPill(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        onClick = onClick,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) ext.cyanContainer else ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) ext.cyanAccent.copy(alpha = 0.7f) else ext.hairlineBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) ext.cyanAccent else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) ext.cyanAccent.copy(alpha = 0.85f) else ext.textMuted
            )
        }
    }
}

@Composable
private fun OptionToggleCard(
    title: String,
    subtitle: String,
    paramTag: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) ext.cyanAccent.copy(alpha = 0.45f) else ext.hairlineBorderStrong
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = paramTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (checked) ext.cyanAccent else ext.textMuted
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = ext.cyanAccent,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = ext.surfaceObsidian,
                    uncheckedBorderColor = ext.hairlineBorderStrong
                )
            )
        }
    }
}
