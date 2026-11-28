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
    onStripTrackingParamsChanged: (Boolean) -> Unit,
    onCaptureOutlinksChanged: (Boolean) -> Unit,
    onSkipFirstArchiveChanged: (Boolean) -> Unit
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderValue by remember(settings.cooldownSeconds) {
        mutableIntStateOf(settings.cooldownSeconds)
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
                        text = "Linked pages, safe URL cleaning & cooldown",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Archive Linked Pages / Websites Inside URL (capture_outlinks)
            OptionToggleCard(
                title = "Archive Linked Pages & Websites",
                subtitle = "Also archive outgoing links and websites contained inside each submitted webpage (capture_outlinks=1).",
                paramTag = if (settings.captureOutlinks) "Enabled · Archiving page + outlinks" else "Off · Only submitted URLs archived",
                checked = settings.captureOutlinks,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCaptureOutlinksChanged(it)
                },
                testTag = "toggle_capture_outlinks"
            )

            // 2. Safe Optional Tracking Parameter Cleaner (Bengali / Unicode / Numeric-ID safe!)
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

            // 3. Cooldown Slider Card (10s - 60s)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.hairlineBorderStrong)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                text = "${sliderValue}s",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ext.cyanAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Wait between submissions to avoid HTTP 429 rate limits. Runs in low-power background suspension with automatic backoff.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Slider(
                        value = sliderValue.toFloat(),
                        onValueChange = { raw ->
                            val snapped = raw.roundToInt().coerceIn(
                                BatchSettings.MIN_COOLDOWN_SECONDS,
                                BatchSettings.MAX_COOLDOWN_SECONDS
                            )
                            if (snapped != sliderValue) {
                                sliderValue = snapped
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onValueChangeFinished = {
                            onCooldownChanged(sliderValue)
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
                            text = "10s (Fast)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                        Text(
                            text = "15s (Default)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.emeraldAccent
                        )
                        Text(
                            text = "60s (Safe)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted
                        )
                    }
                }
            }

            // 4. Skip First Archive Check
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
