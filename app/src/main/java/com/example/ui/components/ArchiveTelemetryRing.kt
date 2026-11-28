package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WaybackTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flagship AMOLED radial telemetry gauge rendered via custom Compose [Canvas].
 * Animates progress with critically damped spring motion and runs a low-overhead
 * orbital radar sweep ONLY while [isActive] is true (zero idle animation overhead).
 */
@Composable
fun ArchiveTelemetryRing(
    progress: Float,
    percentText: String,
    isActive: Boolean,
    isWarning: Boolean = false,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val clampedProgress = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "telemetry_ring_progress"
    )

    val orbitalAngle = if (isActive) {
        val infinite = rememberInfiniteTransition(label = "telemetry_orbit")
        val angle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbit_angle"
        )
        angle
    } else {
        0f
    }

    val primaryColor = if (isWarning && isActive) ext.amberAccent else ext.cyanAccent
    val secondaryColor = if (isWarning && isActive) ext.amberAccent else ext.emeraldAccent
    val trackColor = ext.surfaceElevated
    val tickColor = ext.hairlineBorderStrong

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = 4.5.dp.toPx()
            val outerTickRadius = this.size.minDimension / 2f
            val ringRadius = outerTickRadius - strokePx * 1.15f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Subtle ambient inner glow when active
            if (isActive) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = outerTickRadius
                    ),
                    radius = outerTickRadius,
                    center = center
                )
            }

            // Precision perimeter micro-ticks (24 segments)
            val tickCount = 24
            for (i in 0 until tickCount) {
                val rad = (i * (360f / tickCount) - 90f) * (PI / 180.0)
                val inner = outerTickRadius - 2.dp.toPx()
                val start = Offset(
                    x = center.x + (inner * cos(rad)).toFloat(),
                    y = center.y + (inner * sin(rad)).toFloat()
                )
                val end = Offset(
                    x = center.x + (outerTickRadius * cos(rad)).toFloat(),
                    y = center.y + (outerTickRadius * sin(rad)).toFloat()
                )
                drawLine(
                    color = tickColor.copy(alpha = if (i % 6 == 0) 0.85f else 0.42f),
                    start = start,
                    end = end,
                    strokeWidth = if (i % 6 == 0) 1.3.dp.toPx() else 0.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Base circular track
            drawCircle(
                color = trackColor,
                radius = ringRadius,
                center = center,
                style = Stroke(width = strokePx)
            )

            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            // Rotating subtle radar sweep arc while active
            if (isActive) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.48f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = orbitalAngle - 90f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 0.7f, cap = StrokeCap.Round)
                )
            }

            // Progress arc
            val sweep = (animatedProgress * 360f).coerceIn(0f, 360f)
            if (sweep > 0.5f) {
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(primaryColor, secondaryColor),
                        start = Offset(0f, 0f),
                        end = Offset(this.size.width, this.size.height)
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Luminous endpoint dot
                val endRad = (-90f + sweep) * (PI / 180.0)
                val dotCenter = Offset(
                    x = center.x + (ringRadius * cos(endRad)).toFloat(),
                    y = center.y + (ringRadius * sin(endRad)).toFloat()
                )
                drawCircle(
                    color = secondaryColor,
                    radius = strokePx * 0.58f,
                    center = dotCenter
                )
            }
        }

        Text(
            text = percentText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = if (isActive) primaryColor else MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Animated neon laser sweep bar rendered via Compose [Canvas] for active capture cards
 * and live background scanners.
 */
@Composable
fun ActiveCaptureShimmerBar(
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val infinite = rememberInfiniteTransition(label = "capture_beam")
    val beamPos by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beam_pos"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = ext.surfaceElevated,
            cornerRadius = radius
        )

        val beamWidth = size.width * 0.42f
        val leftX = beamPos * size.width - beamWidth / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    accentColor,
                    secondaryColor,
                    Color.Transparent
                ),
                startX = leftX,
                endX = leftX + beamWidth
            ),
            cornerRadius = radius
        )
    }
}

/**
 * Draws a subtle pure-AMOLED ambient radial glow behind elevated cards while active,
 * preserving deep pitch-black contrast around the edges.
 */
fun Modifier.ambientRadialGlow(
    color: Color,
    alpha: Float = 0.14f,
    centerXFraction: Float = 0.18f,
    centerYFraction: Float = 0.25f
): Modifier = this.drawBehind {
    if (alpha <= 0f) return@drawBehind
    val center = Offset(size.width * centerXFraction, size.height * centerYFraction)
    val radius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                color.copy(alpha = alpha),
                Color.Transparent
            ),
            center = center,
            radius = radius
        )
    )
}
