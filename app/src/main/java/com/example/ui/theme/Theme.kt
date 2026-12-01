package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class WatchMetrics(
  val widthDp: Dp = 184.dp,
  val heightDp: Dp = 227.dp,
  val scale: Float = 1f,
  val isCompactWatch: Boolean = true,
) {
  fun dp(base: Float): Dp = (base * scale).dp

  fun sp(base: Float): TextUnit = (base * scale.coerceIn(0.92f, 1.55f)).sp
}

val LocalWatchMetrics = staticCompositionLocalOf { WatchMetrics() }

private val WatchDarkColorScheme =
  darkColorScheme(
    primary = WatchCyan,
    onPrimary = WatchBlack,
    primaryContainer = WatchSurfaceElevated,
    onPrimaryContainer = WatchTextPrimary,
    secondary = WatchActivityExercise,
    onSecondary = WatchBlack,
    tertiary = WatchHeartCrimson,
    onTertiary = WatchTextPrimary,
    background = WatchBlack,
    onBackground = WatchTextPrimary,
    surface = WatchSurface,
    onSurface = WatchTextPrimary,
    surfaceVariant = WatchSurfaceElevated,
    onSurfaceVariant = WatchTextSecondary,
    outline = WatchStrokeSubtle,
    error = WatchBatteryRed,
    onError = WatchTextPrimary,
  )

private val PowerSaverColorScheme =
  darkColorScheme(
    primary = PowerSaverGreen,
    onPrimary = WatchBlack,
    primaryContainer = PowerSaverSurface,
    onPrimaryContainer = PowerSaverGreen,
    secondary = WatchBatteryAmber,
    onSecondary = WatchBlack,
    tertiary = PowerSaverGreen,
    onTertiary = WatchBlack,
    background = WatchBlack,
    onBackground = WatchTextPrimary,
    surface = WatchBlack,
    onSurface = WatchTextPrimary,
    surfaceVariant = PowerSaverSurface,
    onSurfaceVariant = WatchTextSecondary,
    outline = PowerSaverGreen.copy(alpha = 0.35f),
    error = WatchBatteryRed,
    onError = WatchTextPrimary,
  )

@Composable
fun KronosWatchTheme(
  powerSaverMode: Boolean = false,
  watchMetrics: WatchMetrics = WatchMetrics(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (powerSaverMode) PowerSaverColorScheme else WatchDarkColorScheme
  CompositionLocalProvider(LocalWatchMetrics provides watchMetrics) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = WatchTypography,
      content = content,
    )
  }
}
