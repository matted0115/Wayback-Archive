package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TravelExplore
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.AppTab
import com.example.ui.theme.WaybackTheme

@Composable
fun BottomModeSwitcher(
    activeTab: AppTab,
    pendingCount: Int,
    totalHistoryCount: Int,
    isWorking: Boolean,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = ext.surfaceGlass,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ext.specularEdge,
                        ext.hairlineBorder
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModePillButton(
                    icon = Icons.Rounded.Archive,
                    label = stringResource(R.string.tab_archive),
                    badgeCount = pendingCount,
                    showLivePulse = false,
                    selected = activeTab == AppTab.ARCHIVE,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(AppTab.ARCHIVE)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_archive_button")
                )

                ModePillButton(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.tab_history),
                    badgeCount = totalHistoryCount,
                    showLivePulse = isWorking,
                    selected = activeTab == AppTab.HISTORY,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(AppTab.HISTORY)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_history_button")
                )

                ModePillButton(
                    icon = Icons.Rounded.TravelExplore,
                    label = stringResource(R.string.tab_tools),
                    badgeCount = 0,
                    showLivePulse = false,
                    selected = activeTab == AppTab.TOOLS,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(AppTab.TOOLS)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_tools_button")
                )
            }
        }
    }
}

/**
 * Sleek AMOLED left Navigation Rail for Landscape & wide screens so 100% of vertical
 * screen height stays dedicated to the URL queue, controls, and history list.
 */
@Composable
fun SideModeRail(
    activeTab: AppTab,
    pendingCount: Int,
    totalHistoryCount: Int,
    isWorking: Boolean,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(80.dp)
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
            color = ext.surfaceGlass,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(ext.specularEdge, ext.hairlineBorder)
                )
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 5.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RailPillButton(
                    icon = Icons.Rounded.Archive,
                    label = stringResource(R.string.tab_archive),
                    badgeCount = pendingCount,
                    showLivePulse = false,
                    selected = activeTab == AppTab.ARCHIVE,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(AppTab.ARCHIVE)
                    },
                    modifier = Modifier.testTag("tab_archive_button")
                )

                RailPillButton(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.tab_history),
                    badgeCount = totalHistoryCount,
                    showLivePulse = isWorking,
                    selected = activeTab == AppTab.HISTORY,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(AppTab.HISTORY)
                    },
                    modifier = Modifier.testTag("tab_history_button")
                )

                RailPillButton(
                    icon = Icons.Rounded.TravelExplore,
                    label = stringResource(R.string.tab_tools),
                    badgeCount = 0,
                    showLivePulse = false,
                    selected = activeTab == AppTab.TOOLS,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(AppTab.TOOLS)
                    },
                    modifier = Modifier.testTag("tab_tools_button")
                )
            }
        }
    }
}

@Composable
private fun RailPillButton(
    icon: ImageVector,
    label: String,
    badgeCount: Int,
    showLivePulse: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val containerColor by animateColorAsState(
        targetValue = if (selected) ext.cyanContainer else Color.Transparent,
        label = "rail_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) ext.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "rail_fg"
    )
    val pulseAlpha = if (showLivePulse) {
        val pulse = rememberInfiniteTransition(label = "rail_live")
        val anim by pulse.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "rail_pulse"
        )
        anim
    } else {
        1f
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .width(58.dp)
            .height(62.dp),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = if (selected) BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.45f)) else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                if (showLivePulse) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(ext.cyanAccent)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badgeCount > 0) {
                Text(
                    text = if (badgeCount > 999) "999+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) ext.cyanAccent else ext.textMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ModePillButton(
    icon: ImageVector,
    label: String,
    badgeCount: Int,
    showLivePulse: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val containerColor by animateColorAsState(
        targetValue = if (selected) ext.cyanContainer else Color.Transparent,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) ext.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tab_fg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 0.96f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tab_icon_scale"
    )

    val pulseAlpha = if (showLivePulse) {
        val pulse = rememberInfiniteTransition(label = "tab_live")
        val anim by pulse.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tab_pulse"
        )
        anim
    } else {
        1f
    }

    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = CircleShape,
        color = containerColor,
        border = if (selected) BorderStroke(1.dp, ext.cyanAccent.copy(alpha = 0.45f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(18.dp)
                    .scale(iconScale)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showLivePulse) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(ext.cyanAccent)
                )
            }
            if (badgeCount > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    shape = CircleShape,
                    color = if (selected) ext.cyanAccent.copy(alpha = 0.22f) else ext.surfaceElevated
                ) {
                    Text(
                        text = if (badgeCount > 999) "999+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) ext.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
