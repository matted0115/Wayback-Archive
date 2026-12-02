package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TravelExplore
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ArchivingEngineMode
import com.example.data.model.BatchSettings
import com.example.data.model.BatteryPowerMode
import com.example.ui.theme.WaybackTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    settings: BatchSettings,
    onDismiss: () -> Unit,
    onEngineModeChanged: (ArchivingEngineMode) -> Unit,
    onPowerModeChanged: (BatteryPowerMode) -> Unit,
    onDomainInterleavingChanged: (Boolean) -> Unit,
    onAutoRetryFailedOnceChanged: (Boolean) -> Unit,
    onCooldownChanged: (Int) -> Unit,
    onConcurrencyChanged: (Int) -> Unit,
    onApplySpeedPreset: (cooldownSeconds: Int, maxConcurrency: Int, smartAutoPace: Boolean) -> Unit,
    onSmartAutoPaceChanged: (Boolean) -> Unit,
    onCaptureScreenshotChanged: (Boolean) -> Unit,
    onDelayWbAvailabilityChanged: (Boolean) -> Unit,
    onCaptureErrorPagesChanged: (Boolean) -> Unit,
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
        scrimColor = MaterialTheme.colorScheme.background.copy(alpha = 0.80f),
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
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.cyanContainer,
                    border = BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.42f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = ext.cyanAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = stringResource(R.string.settings_sheet_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Engines, adaptive battery control, screenshots & URL rules",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 0A. Archiving Engine Mode Selector
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ext.surfaceGlass,
                border = BorderStroke(1.dp, ext.hairlineBorderStrong)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Archiving Engine",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ArchivingEngineMode.entries.forEach { mode ->
                        val selected = settings.engineMode == mode
                        val (icon, accent, container) = when (mode) {
                            ArchivingEngineMode.TURBO_BURST -> Triple(Icons.Rounded.Bolt, ext.cyanAccent, ext.cyanContainer)
                            ArchivingEngineMode.HYBRID_CDX_SPN2 -> Triple(Icons.Rounded.TravelExplore, ext.violetAccent, ext.violetContainer)
                            ArchivingEngineMode.STEALTH_SAFE -> Triple(Icons.Rounded.Shield, ext.amberAccent, ext.amberContainer)
                        }
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onEngineModeChanged(mode)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("engine_mode_${mode.id}"),
                            shape = RoundedCornerShape(15.dp),
                            color = if (selected) container.copy(alpha = 0.65f) else ext.surfaceObsidian,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) accent.copy(alpha = 0.72f) else ext.hairlineBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) accent.copy(alpha = 0.22f) else ext.surfaceElevated,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 0B. Battery & Background Power Engine
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ext.surfaceGlass,
                border = BorderStroke(1.dp, ext.hairlineBorderStrong)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = ext.emeraldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Battery & Background Power",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BatteryPowerMode.entries.forEach { mode ->
                            val selected = settings.powerMode == mode
                            val accent = when (mode) {
                                BatteryPowerMode.ADAPTIVE_ECO -> ext.emeraldAccent
                                BatteryPowerMode.MAX_PERFORMANCE -> ext.cyanAccent
                                BatteryPowerMode.ULTRA_SAVER -> ext.amberAccent
                            }
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPowerModeChanged(mode)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("power_mode_${mode.id}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) accent.copy(alpha = 0.18f) else ext.surfaceObsidian,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) accent.copy(alpha = 0.72f) else ext.hairlineBorder
                                )
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = mode.shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = settings.powerMode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. High-Throughput Speed & Pipeline Concurrency Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ext.surfaceGlass,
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
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpeedPresetPill(
                            title = "Hyper Burst",
                            subtitle = "0s · 25 lanes · Max",
                            selected = settings.cooldownSeconds == 0 && settings.maxConcurrency == 25 && settings.smartAutoPace,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 0
                                lanesSlider = 25
                                onApplySpeedPreset(0, 25, true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_swift")
                        )
                        SpeedPresetPill(
                            title = "Slot-Max",
                            subtitle = "0s · 16 lanes · Smart",
                            selected = settings.cooldownSeconds == 0 && settings.maxConcurrency == 16 && settings.smartAutoPace,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 0
                                lanesSlider = 16
                                onApplySpeedPreset(0, 16, true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_auto_max")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpeedPresetPill(
                            title = "Balanced",
                            subtitle = "1s · 10 lanes · Smart",
                            selected = settings.cooldownSeconds == 1 && settings.maxConcurrency == 10 && settings.smartAutoPace,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 1
                                lanesSlider = 10
                                onApplySpeedPreset(1, 10, true)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_steady")
                        )
                        SpeedPresetPill(
                            title = "Gentle",
                            subtitle = "4s · 3 lanes · Manual",
                            selected = settings.cooldownSeconds == 4 && settings.maxConcurrency == 3,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                cooldownSlider = 4
                                lanesSlider = 3
                                onApplySpeedPreset(4, 3, false)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_gentle")
                        )
                    }

                    // Concurrent Active Tracked Submissions Slider (1x - 25x)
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
                        text = "Dispatches parallel bursts into open SPN2 server slots immediately as they free up, while verifying results asynchronously.",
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
                            text = "16x (Slot-Max)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emeraldAccent
                        )
                        Text(
                            text = "25x (Hyper)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }

                    // Submission Pacing Slider (0s - 60s)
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
                                text = if (cooldownSlider == 0) "Instant Burst" else "${cooldownSlider}s",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.cyanAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Minimum gap between submissions when SPN2 slots are open. Instant (0s) unlocks 3-way parallel burst slot-filling.",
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
                            text = "0s (Burst)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emeraldAccent
                        )
                        Text(
                            text = "1s (Balanced)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                        Text(
                            text = "60s (Slow)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                }
            }

            // 2. Capture Page Screenshot (SPN2 capture_screenshot=1)
            OptionToggleCard(
                icon = Icons.Rounded.PhotoCamera,
                accent = ext.violetAccent,
                accentContainer = ext.violetContainer,
                title = "Capture Page Screenshot",
                subtitle = "Saves a full visual PNG screenshot alongside each archived snapshot so you can zoom & preview it right inside item details.",
                paramTag = if (settings.captureScreenshot) "Active · capture_screenshot=1 (immediate PNG indexing)" else "Off · Fastest text & asset archiving",
                checked = settings.captureScreenshot,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCaptureScreenshotChanged(it)
                },
                testTag = "toggle_capture_screenshot"
            )

            // 3. Fast Batch Indexing (SPN2 delay_wb_availability=1)
            OptionToggleCard(
                icon = Icons.Rounded.Bolt,
                accent = ext.emeraldAccent,
                accentContainer = ext.emeraldContainer,
                title = "Fast Batch Indexing",
                subtitle = "Recommended by Archive.org for bulk archiving. Reduces immediate Wayback index contention so capture slots free up faster.",
                paramTag = when {
                    settings.captureScreenshot -> "Auto-bypassed while Screenshot is ON so PNGs load immediately"
                    settings.delayWbAvailability -> "Active · delay_wb_availability=1 (max throughput)"
                    else -> "Off · Immediate Wayback index visibility"
                },
                checked = settings.delayWbAvailability,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDelayWbAvailabilityChanged(it)
                },
                testTag = "toggle_delay_wb_availability"
            )

            // 4. Smart Slot & 429 Auto-Recovery
            OptionToggleCard(
                icon = Icons.Rounded.AutoAwesome,
                accent = ext.cyanAccent,
                accentContainer = ext.cyanContainer,
                title = "Smart Slot & 429 Auto-Recovery",
                subtitle = "Fills open SPN2 server slots immediately at full speed. Only backs off briefly if SPN2 returns HTTP 429, then ramps right back up.",
                paramTag = if (settings.smartAutoPace) "Active · Burst slot-fill + auto 429 recovery" else "Manual · Uses fixed delay slider strictly",
                checked = settings.smartAutoPace,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSmartAutoPaceChanged(it)
                },
                testTag = "toggle_smart_auto_pace"
            )

            // 5. Archive Error Pages (capture_all=1)
            OptionToggleCard(
                icon = Icons.Rounded.Http,
                accent = ext.cyanAccent,
                accentContainer = ext.cyanContainer,
                title = "Archive Error Pages (4xx/5xx)",
                subtitle = "Still records the page snapshot if a website responds with HTTP 404, 403, or 500 instead of failing the capture.",
                paramTag = if (settings.captureErrorPages) "Active · capture_all=1" else "Off · Only HTTP 2xx/3xx pages archived",
                checked = settings.captureErrorPages,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCaptureErrorPagesChanged(it)
                },
                testTag = "toggle_capture_error_pages"
            )

            // 6. Skip Recently Archived (24h)
            OptionToggleCard(
                icon = Icons.Rounded.Schedule,
                accent = ext.emeraldAccent,
                accentContainer = ext.emeraldContainer,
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

            // 7. Archive Linked Pages / Websites Inside URL (capture_outlinks)
            OptionToggleCard(
                icon = Icons.Rounded.AccountTree,
                accent = ext.cyanAccent,
                accentContainer = ext.cyanContainer,
                title = "Archive Linked Pages & Websites",
                subtitle = "Also archive outgoing links contained inside each submitted webpage (capture_outlinks=1). Auto-caps to 4 lanes to protect SPN2 slots.",
                paramTag = if (settings.captureOutlinks) "Enabled · Archiving page + outlinks" else "Off · Only submitted URLs archived",
                checked = settings.captureOutlinks,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCaptureOutlinksChanged(it)
                },
                testTag = "toggle_capture_outlinks"
            )

            // 8. Safe Optional Tracking Parameter Cleaner
            OptionToggleCard(
                icon = Icons.Rounded.FilterAlt,
                accent = ext.cyanAccent,
                accentContainer = ext.cyanContainer,
                title = "Remove Tracking Parameters",
                subtitle = "Optional (off by default). Safely strips known ad/analytics query keys (utm_*, fbclid, gclid, etc.) without touching Unicode paths or numeric IDs.",
                paramTag = if (settings.stripTrackingParams) "Active · Safe query-only cleaning" else "Off · Exact user URLs archived untouched",
                checked = settings.stripTrackingParams,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onStripTrackingParamsChanged(it)
                },
                testTag = "toggle_strip_tracking"
            )

            // 9. Skip First Archive Check
            OptionToggleCard(
                icon = Icons.Rounded.SkipNext,
                accent = ext.cyanAccent,
                accentContainer = ext.cyanContainer,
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

            // 10. Domain Interleaving Scheduler
            OptionToggleCard(
                icon = Icons.Rounded.Hub,
                accent = ext.emeraldAccent,
                accentContainer = ext.emeraldContainer,
                title = "Domain-Interleaved Scheduling",
                subtitle = "Spreads parallel bursts across different websites simultaneously to avoid per-host WAF blocks & 429s.",
                paramTag = if (settings.domainInterleaving) "Active · Multi-host fair interleaving" else "Off · Strict FIFO order",
                checked = settings.domainInterleaving,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDomainInterleavingChanged(it)
                },
                testTag = "toggle_domain_interleaving"
            )

            // 11. Smart Auto-Recovery Pass
            OptionToggleCard(
                icon = Icons.Rounded.Refresh,
                accent = ext.amberAccent,
                accentContainer = ext.amberContainer,
                title = "Auto-Recover Transient Failures",
                subtitle = "Automatically runs one gentle retry pass at the end of a batch for timeouts or 5xx hiccups (skips permanent 403/404 blocks).",
                paramTag = if (settings.autoRetryFailedOnce) "Active · 1 automatic end-of-batch pass" else "Off · Manual retry only",
                checked = settings.autoRetryFailedOnce,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAutoRetryFailedOnceChanged(it)
                },
                testTag = "toggle_auto_retry_failed"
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
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(15.dp),
        color = if (selected) ext.cyanContainer.copy(alpha = 0.85f) else ext.surfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) ext.cyanAccent.copy(alpha = 0.75f) else ext.hairlineBorder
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
    icon: ImageVector,
    accent: Color,
    accentContainer: Color,
    title: String,
    subtitle: String,
    paramTag: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val ext = WaybackTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceGlass,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) accent.copy(alpha = 0.48f) else ext.hairlineBorderStrong
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (checked) accentContainer.copy(alpha = 0.85f) else ext.surfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (checked) accent.copy(alpha = 0.35f) else ext.hairlineBorder
                ),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (checked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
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
                    color = if (checked) accent else ext.textMuted
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = accent,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = ext.surfaceObsidian,
                    uncheckedBorderColor = ext.hairlineBorderStrong
                )
            )
        }
    }
}
