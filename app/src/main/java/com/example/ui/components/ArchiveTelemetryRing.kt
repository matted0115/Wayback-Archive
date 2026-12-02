package com.example.ui.components

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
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

            drawCircle(
                color = trackColor,
                radius = ringRadius,
                center = center,
                style = Stroke(width = strokePx)
            )

            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            if (isActive) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.5f),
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
 * Animated multi-lane SPN2 equalizer bars rendered via Compose [Canvas].
 * Shows parallel capture lanes pulsing smoothly while archiving; stays completely static
 * (zero recomposition/battery overhead) when idle.
 */
@Composable
fun LaneActivityVisualizer(
    activeLanes: Int,
    maxLanes: Int,
    isActive: Boolean,
    isWarning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val barCount = maxLanes.coerceIn(3, 6)
    val phase = if (isActive) {
        val infinite = rememberInfiniteTransition(label = "lane_wave")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_300, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "lane_phase"
        )
        p
    } else {
        0f
    }

    val primary = if (isWarning && isActive) ext.amberAccent else ext.cyanAccent
    val secondary = if (isWarning && isActive) ext.amberAccent else ext.emeraldAccent
    val idleBar = ext.hairlineBorderStrong

    Canvas(
        modifier = modifier
            .size(width = (barCount * 5 + (barCount - 1) * 3).dp, height = 16.dp)
    ) {
        val gapPx = 3.dp.toPx()
        val barWidth = ((size.width - gapPx * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        for (i in 0 until barCount) {
            val lit = isActive && (i < activeLanes.coerceAtLeast(1))
            val fraction = if (lit) {
                val wave = 0.5f + 0.5f * sin(phase + i * 1.05f)
                0.35f + 0.65f * wave
            } else {
                0.24f
            }
            val h = size.height * fraction
            val x = i * (barWidth + gapPx)
            val y = size.height - h

            drawRoundRect(
                brush = if (lit) {
                    Brush.verticalGradient(
                        colors = listOf(secondary, primary),
                        startY = y,
                        endY = size.height
                    )
                } else {
                    Brush.verticalGradient(listOf(idleBar, idleBar))
                },
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = radius
            )
        }
    }
}

/**
 * Custom Compose [Canvas] animated orbital telemetry overlay layered on top of
 * the Archive Home vault card so the landing view feels vibrant, dimensional, and alive.
 */
@Composable
fun WaybackOrbitalHeroOverlay(
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    val infinite = rememberInfiniteTransition(label = "hero_orbital")
    val orbitDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hero_orbit_deg"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hero_pulse"
    )

    val cyan = ext.cyanAccent
    val emerald = ext.emeraldAccent

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width * 0.78f
        val cy = size.height * 0.48f
        val baseR = (size.minDimension * 0.38f).coerceAtLeast(24f)

        // Subtle cyan ambient beacon
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    cyan.copy(alpha = 0.16f * pulse),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = baseR * 1.9f
            ),
            radius = baseR * 1.9f,
            center = Offset(cx, cy)
        )

        // Dual concentric orbital tracks
        drawCircle(
            color = cyan.copy(alpha = 0.18f),
            radius = baseR,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
        drawCircle(
            color = emerald.copy(alpha = 0.14f),
            radius = baseR * 1.48f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )

        // Sweeping cyan arc on inner orbit
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(Color.Transparent, cyan.copy(alpha = 0.65f), Color.Transparent),
                center = Offset(cx, cy)
            ),
            startAngle = orbitDeg,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(cx - baseR, cy - baseR),
            size = Size(baseR * 2f, baseR * 2f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )

        // Orbiting luminous satellite nodes
        val rad1 = (orbitDeg + 72f) * (PI / 180.0)
        val sat1 = Offset(
            x = cx + (baseR * cos(rad1)).toFloat(),
            y = cy + (baseR * sin(rad1)).toFloat()
        )
        drawCircle(color = cyan, radius = 3.dp.toPx(), center = sat1)

        val rad2 = (-orbitDeg * 0.7f) * (PI / 180.0)
        val outerR = baseR * 1.48f
        val sat2 = Offset(
            x = cx + (outerR * cos(rad2)).toFloat(),
            y = cy + (outerR * sin(rad2)).toFloat()
        )
        drawCircle(color = emerald.copy(alpha = 0.9f), radius = 2.5.dp.toPx(), center = sat2)
    }
}

/**
 * Smooth rolling numeric counter using [AnimatedContent] for live queue & history stats.
 */
@Composable
fun AnimatedCounterText(
    count: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            if (targetState >= initialState) {
                (slideInVertically { it / 2 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically { -it / 2 } + fadeOut(tween(120)))
            } else {
                (slideInVertically { -it / 2 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically { it / 2 } + fadeOut(tween(120)))
            }
        },
        label = "animated_counter",
        modifier = modifier
    ) { value ->
        Text(
            text = value.toString(),
            style = style,
            color = color,
            maxLines = 1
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

/**
 * Live GPU-accelerated cubic-Bezier throughput sparkline rendered via Compose [Canvas].
 * Visualizes rolling URLs/min velocity with a cyan-to-emerald luminous curve, gradient fill,
 * and pulsing terminal beacon — zero idle recomposition overhead.
 */
@Composable
fun ThroughputSparklineCanvas(
    samples: List<Float>,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val ext = WaybackTheme.extendedColors
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
    ) {
        if (samples.size < 2) return@Canvas
        val padX = 4.dp.toPx()
        val padY = 4.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
        val maxVal = (samples.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val stepX = usableW / (samples.size - 1).coerceAtLeast(1)

        val points = samples.mapIndexed { idx, value ->
            val x = padX + idx * stepX
            val normalized = (value / maxVal).coerceIn(0f, 1f)
            val y = size.height - padY - normalized * usableH
            Offset(x, y)
        }

        // Subtle horizontal mid-reference hairline
        drawLine(
            color = ext.hairlineBorder.copy(alpha = 0.65f),
            start = Offset(padX, size.height / 2f),
            end = Offset(size.width - padX, size.height / 2f),
            strokeWidth = 0.8.dp.toPx()
        )

        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.28f),
                    secondaryColor.copy(alpha = 0.06f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height
            )
        )

        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(
                colors = listOf(accentColor, secondaryColor)
            ),
            style = Stroke(
                width = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        val lastPt = points.last()
        drawCircle(
            color = secondaryColor.copy(alpha = 0.30f),
            radius = 5.dp.toPx(),
            center = lastPt
        )
        drawCircle(
            color = secondaryColor,
            radius = 2.4.dp.toPx(),
            center = lastPt
        )
    }
}

