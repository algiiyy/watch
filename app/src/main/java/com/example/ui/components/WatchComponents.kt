package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.WatchDestination
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val indonesianLocale: Locale = Locale.Builder().setLanguage("id").setRegion("ID").build()

fun formatTimeHHMM(millis: Long): String =
  SimpleDateFormat("HH:mm", indonesianLocale).format(Date(millis))

fun formatSecondsSS(millis: Long): String =
  SimpleDateFormat("ss", indonesianLocale).format(Date(millis))

fun formatIndonesianShortDate(millis: Long): String =
  SimpleDateFormat("EEE, d MMM", indonesianLocale).format(Date(millis))

fun formatRelativeTime(timestampMillis: Long, nowMillis: Long): String {
  val diffSec = ((nowMillis - timestampMillis) / 1000L).coerceAtLeast(0L)
  return when {
    diffSec < 60L -> "Baru saja"
    diffSec < 3600L -> "${diffSec / 60L}m"
    diffSec < 86400L -> "${diffSec / 3600L}j"
    else -> "${diffSec / 86400L}h"
  }
}

fun drawableToImageBitmap(drawable: Drawable, sizePx: Int = 96): ImageBitmap {
  val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: sizePx
  val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: sizePx
  val targetW = w.coerceAtMost(sizePx)
  val targetH = h.coerceAtMost(sizePx)
  val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  drawable.setBounds(0, 0, canvas.width, canvas.height)
  drawable.draw(canvas)
  return bitmap.asImageBitmap()
}

@Composable
fun DrawableAppIcon(
  drawable: Drawable?,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  fallbackLetter: String = "A",
) {
  val bitmap = remember(drawable) { drawable?.let { runCatching { drawableToImageBitmap(it) }.getOrNull() } }
  if (bitmap != null) {
    Image(
      bitmap = bitmap,
      contentDescription = contentDescription,
      modifier = modifier,
    )
  } else {
    Box(
      modifier = modifier.background(WatchSurfaceElevated, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = fallbackLetter.take(1).uppercase(),
        style = MaterialTheme.typography.titleMedium,
        color = WatchTextPrimary,
      )
    }
  }
}

fun builtInIconFor(destination: WatchDestination?, label: String): ImageVector {
  return when {
    label.contains("Detak", ignoreCase = true) -> Icons.Filled.Favorite
    destination == WatchDestination.HEALTH -> Icons.Filled.DirectionsRun
    destination == WatchDestination.NOTIFICATIONS -> Icons.Filled.Notifications
    destination == WatchDestination.CONTROL_CENTER -> Icons.Filled.Tune
    destination == WatchDestination.TIMER -> Icons.Filled.Timer
    destination == WatchDestination.FLASHLIGHT -> Icons.Filled.FlashlightOn
    destination == WatchDestination.SETTINGS -> Icons.Filled.Settings
    else -> Icons.Filled.BatteryChargingFull
  }
}

@Composable
fun WatchAppBadgeIcon(
  destination: WatchDestination?,
  label: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
  powerSaverMode: Boolean = false,
) {
  val resolvedColor = if (powerSaverMode) MaterialTheme.colorScheme.primary else accentColor
  Box(
    modifier =
      modifier
        .clip(CircleShape)
        .background(
          Brush.radialGradient(
            colors = listOf(resolvedColor.copy(alpha = 0.95f), resolvedColor.copy(alpha = 0.62f))
          )
        ),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = builtInIconFor(destination, label),
      contentDescription = label,
      tint = if (resolvedColor == WatchTextPrimary) Color(0xFF0A0E17) else Color.White,
      modifier = Modifier.fillMaxSize(0.54f),
    )
  }
}

@Composable
fun WatchHeaderBar(
  title: String,
  nowMillis: Long,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  backTestTag: String = "back_button",
  trailingContent: @Composable RowScope.() -> Unit = {},
) {
  val m = LocalWatchMetrics.current
  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = m.dp(6f), vertical = m.dp(4f)),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Box(
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .size(m.dp(28f))
            .clip(CircleShape)
            .background(WatchSurfaceElevated)
            .clickable(onClick = onBack)
            .testTag(backTestTag),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
          contentDescription = "Kembali",
          tint = WatchTextPrimary,
          modifier = Modifier.size(m.dp(18f)),
        )
      }
      Spacer(modifier = Modifier.width(m.dp(4f)))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = m.sp(12.5f)),
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(m.dp(4f)),
    ) {
      trailingContent()
      Text(
        text = formatTimeHHMM(nowMillis),
        style =
          MaterialTheme.typography.labelMedium.copy(
            fontFamily = WatchDisplayFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = m.sp(11.5f),
          ),
        color = WatchTextSecondary,
      )
    }
  }
}

@Composable
fun ActivityRingCanvas(
  progress: Float,
  ringColor: Color,
  trackColor: Color = ringColor.copy(alpha = 0.2f),
  strokeWidth: Dp = 6.dp,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val strokePx = strokeWidth.toPx()
    val inset = strokePx / 2f
    val arcSize = Size(size.width - strokePx, size.height - strokePx)
    val topLeft = Offset(inset, inset)

    drawArc(
      color = trackColor,
      startAngle = -90f,
      sweepAngle = 360f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokePx, cap = StrokeCap.Round),
    )
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped > 0f) {
      drawArc(
        color = ringColor,
        startAngle = -90f,
        sweepAngle = 360f * clamped,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
    }
  }
}
