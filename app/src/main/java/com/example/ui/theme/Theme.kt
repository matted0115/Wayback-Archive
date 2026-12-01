package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class WaybackExtendedColors(
    val hairlineBorder: Color = HairlineBorder,
    val hairlineBorderStrong: Color = HairlineBorderStrong,
    val specularEdge: Color = SpecularEdge,
    val surfaceObsidian: Color = SurfaceObsidian,
    val surfaceGlass: Color = SurfaceGlass,
    val surfaceElevated: Color = SurfaceElevated,
    val cyanAccent: Color = ElectricCyan,
    val cyanContainer: Color = ElectricCyanDim,
    val emeraldAccent: Color = LuminousEmerald,
    val emeraldContainer: Color = LuminousEmeraldDim,
    val violetAccent: Color = PrismViolet,
    val violetContainer: Color = PrismVioletDim,
    val indigoAccent: Color = PrismIndigo,
    val amberAccent: Color = ElectricAmber,
    val amberContainer: Color = ElectricAmberDim,
    val coralError: Color = CoralError,
    val coralErrorContainer: Color = CoralErrorDim,
    val queuedSlate: Color = SlateQueued,
    val queuedContainer: Color = SlateQueuedDim,
    val textMuted: Color = TextMuted
)

val LocalWaybackColors = staticCompositionLocalOf { WaybackExtendedColors() }

private val AmoledColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnAccentDark,
    primaryContainer = ElectricCyanDim,
    onPrimaryContainer = ElectricCyan,
    secondary = LuminousEmerald,
    onSecondary = OnAccentDark,
    secondaryContainer = LuminousEmeraldDim,
    onSecondaryContainer = LuminousEmerald,
    tertiary = ElectricAmber,
    onTertiary = OnAccentDark,
    tertiaryContainer = ElectricAmberDim,
    onTertiaryContainer = ElectricAmber,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = SurfaceObsidian,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = SurfaceObsidian,
    surfaceContainer = SurfaceGlass,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfacePressed,
    outline = HairlineBorderStrong,
    outlineVariant = HairlineBorder,
    error = CoralError,
    onError = Color.White,
    errorContainer = CoralErrorDim,
    onErrorContainer = CoralError
)

private val WaybackShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WaybackBatchTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalWaybackColors provides WaybackExtendedColors()
    ) {
        MaterialTheme(
            colorScheme = AmoledColorScheme,
            typography = WaybackTypography,
            shapes = WaybackShapes,
            content = content
        )
    }
}

object WaybackTheme {
    val extendedColors: WaybackExtendedColors
        @Composable
        get() = LocalWaybackColors.current
}
