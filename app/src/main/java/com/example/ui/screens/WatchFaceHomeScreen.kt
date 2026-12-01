package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.HealthSnapshot
import com.example.model.SystemControlState
import com.example.model.WatchDestination
import com.example.model.WatchFaceStyle
import com.example.ui.components.ActivityRingCanvas
import com.example.ui.components.formatIndonesianShortDate
import com.example.ui.components.formatSecondsSS
import com.example.ui.components.formatTimeHHMM
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchActivityExercise
import com.example.ui.theme.WatchActivityMove
import com.example.ui.theme.WatchBatteryAmber
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchHeartCrimson
import com.example.ui.theme.WatchOrange
import com.example.ui.theme.WatchPurple
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WatchFaceHomeScreen(
  nowMillis: Long,
  faceStyle: WatchFaceStyle,
  customWallpaperPath: String,
  wallpaperUpdatedAt: Long,
  powerSaverMode: Boolean,
  isFacePickerOpen: Boolean,
  unreadCount: Int,
  health: HealthSnapshot,
  systemControl: SystemControlState,
  onNavigate: (WatchDestination) -> Unit,
  onToggleFacePicker: (Boolean) -> Unit,
  onSelectWatchFace: (WatchFaceStyle) -> Unit,
  onOpenWallpaperCompanion: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current

  if (isFacePickerOpen && !powerSaverMode) {
    WatchFacePickerOverlay(
      currentStyle = faceStyle,
      hasCustomWallpaper = customWallpaperPath.isNotBlank(),
      onSelect = { style ->
        if (style == WatchFaceStyle.CUSTOM_WALLPAPER && customWallpaperPath.isBlank()) {
          onOpenWallpaperCompanion()
        } else {
          onSelectWatchFace(style)
        }
      },
      onOpenCustomQr = onOpenWallpaperCompanion,
      onClose = { onToggleFacePicker(false) },
      modifier = modifier,
    )
    return
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(WatchBlack)
        .combinedClickable(
          onClick = {},
          onLongClick = { if (!powerSaverMode) onToggleFacePicker(true) },
        )
  ) {
    if (powerSaverMode) {
      PowerSaverWatchFace(
        nowMillis = nowMillis,
        batteryPercent = systemControl.batteryPercent,
        isCharging = systemControl.isCharging,
        stepsToday = health.stepsToday,
        onOpenControls = { onNavigate(WatchDestination.CONTROL_CENTER) },
        onOpenHealth = { onNavigate(WatchDestination.HEALTH) },
      )
    } else {
      when (faceStyle) {
        WatchFaceStyle.MODULAR_ULTRA ->
          ModularUltraFace(
            nowMillis = nowMillis,
            unreadCount = unreadCount,
            health = health,
            systemControl = systemControl,
            onNavigate = onNavigate,
          )
        WatchFaceStyle.SOLARIS_DIAL ->
          SolarisWatchFace(
            nowMillis = nowMillis,
            health = health,
            systemControl = systemControl,
            onNavigate = onNavigate,
          )
        WatchFaceStyle.CHRONO_KLASIK ->
          ChronoClassicFace(
            nowMillis = nowMillis,
            health = health,
            systemControl = systemControl,
            onNavigate = onNavigate,
          )
        WatchFaceStyle.MINIMAL_BOLD ->
          MinimalBoldFace(
            nowMillis = nowMillis,
            health = health,
            systemControl = systemControl,
            onNavigate = onNavigate,
          )
        WatchFaceStyle.CUSTOM_WALLPAPER ->
          CustomWallpaperFace(
            nowMillis = nowMillis,
            wallpaperPath = customWallpaperPath,
            wallpaperUpdatedAt = wallpaperUpdatedAt,
            onOpenCompanion = onOpenWallpaperCompanion,
          )
      }
    }

    // Subtle watchOS bottom edge navigation affordance for 1-tap discovery
    Row(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier
            .clip(RoundedCornerShape(50))
            .background(WatchSurfaceElevated.copy(alpha = 0.65f))
            .clickable { onNavigate(WatchDestination.NOTIFICATIONS) }
            .padding(horizontal = m.dp(7f), vertical = m.dp(4f))
            .testTag("home_notifications_pill"),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Notifications,
            contentDescription = "Notifikasi",
            tint = if (unreadCount > 0) WatchCyan else WatchTextSecondary,
            modifier = Modifier.size(m.dp(11f)),
          )
          if (unreadCount > 0) {
            Spacer(modifier = Modifier.width(m.dp(2f)))
            Text(
              text = unreadCount.toString(),
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
              color = WatchTextPrimary,
            )
          }
        }
      }

      Box(
        modifier =
          Modifier
            .width(m.dp(34f))
            .height(m.dp(4f))
            .clip(RoundedCornerShape(50))
            .background(Color(0x55FFFFFF))
            .clickable { onNavigate(WatchDestination.CONTROL_CENTER) }
            .testTag("home_control_bar"),
      )

      Box(
        modifier =
          Modifier
            .clip(RoundedCornerShape(50))
            .background(WatchSurfaceElevated.copy(alpha = 0.65f))
            .clickable { onNavigate(WatchDestination.APP_LAUNCHER) }
            .padding(horizontal = m.dp(7f), vertical = m.dp(4f))
            .testTag("home_apps_pill"),
      ) {
        Icon(
          imageVector = Icons.Filled.Apps,
          contentDescription = "Menu Aplikasi",
          tint = WatchTextPrimary,
          modifier = Modifier.size(m.dp(11f)),
        )
      }
    }
  }
}

@Composable
private fun ModularUltraFace(
  nowMillis: Long,
  unreadCount: Int,
  health: HealthSnapshot,
  systemControl: SystemControlState,
  onNavigate: (WatchDestination) -> Unit,
) {
  val m = LocalWatchMetrics.current
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = m.dp(10f), vertical = m.dp(8f)),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    // Top row: Date + Notification/Battery pill
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = formatIndonesianShortDate(nowMillis).uppercase(),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
          color = WatchOrange,
        )
        Text(
          text = if (unreadCount > 0) "$unreadCount pesan" else "Siap",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
          color = WatchTextSecondary,
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier
            .clip(RoundedCornerShape(50))
            .background(WatchSurface)
            .clickable { onNavigate(WatchDestination.CONTROL_CENTER) }
            .padding(horizontal = m.dp(7f), vertical = m.dp(4f)),
      ) {
        if (systemControl.isCharging) {
          Icon(
            imageVector = Icons.Filled.BatteryChargingFull,
            contentDescription = null,
            tint = WatchBatteryGreen,
            modifier = Modifier.size(m.dp(11f)),
          )
        }
        Text(
          text = "${systemControl.batteryPercent}%",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
          color = WatchBatteryGreen,
        )
      }
    }

    // Center Digital Clock with Seconds
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.Start,
    ) {
      Text(
        text = formatTimeHHMM(nowMillis),
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontFamily = WatchDisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = m.sp(44f),
            lineHeight = m.sp(46f),
          ),
        color = WatchTextPrimary,
      )
      Spacer(modifier = Modifier.width(m.dp(3f)))
      Text(
        text = formatSecondsSS(nowMillis),
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontFamily = WatchDisplayFont,
            fontSize = m.sp(15f),
          ),
        color = WatchCyan,
        modifier = Modifier.padding(bottom = m.dp(6f)),
      )
    }

    // Bottom Interactive Complications: Steps & Heart Rate
    Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = m.dp(20f)),
      horizontalArrangement = Arrangement.spacedBy(m.dp(6f)),
    ) {
      // Steps Complication
      Row(
        modifier =
          Modifier
            .weight(1f)
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .clickable { onNavigate(WatchDestination.HEALTH) }
            .padding(horizontal = m.dp(7f), vertical = m.dp(6f))
            .testTag("complication_steps"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(modifier = Modifier.size(m.dp(24f)), contentAlignment = Alignment.Center) {
          ActivityRingCanvas(
            progress = health.stepProgress,
            ringColor = WatchActivityMove,
            strokeWidth = m.dp(3.5f),
            modifier = Modifier.fillMaxSize(),
          )
          Icon(
            imageVector = Icons.Filled.DirectionsRun,
            contentDescription = "Langkah",
            tint = WatchActivityExercise,
            modifier = Modifier.size(m.dp(11f)),
          )
        }
        Spacer(modifier = Modifier.width(m.dp(5f)))
        Column {
          Text(
            text = "${health.stepsToday}",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11.5f)),
            color = WatchTextPrimary,
            maxLines = 1,
          )
          Text(
            text = "Langkah",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
            color = WatchTextSecondary,
            maxLines = 1,
          )
        }
      }

      // Heart Rate Complication
      Row(
        modifier =
          Modifier
            .weight(1f)
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .clickable { onNavigate(WatchDestination.HEALTH) }
            .padding(horizontal = m.dp(7f), vertical = m.dp(6f))
            .testTag("complication_heart"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .size(m.dp(24f))
              .clip(CircleShape)
              .background(WatchHeartCrimson.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Favorite,
            contentDescription = "Detak Jantung",
            tint = WatchHeartCrimson,
            modifier = Modifier.size(m.dp(12f)),
          )
        }
        Spacer(modifier = Modifier.width(m.dp(5f)))
        Column {
          Text(
            text = if (health.heartRateBpm > 0) "${health.heartRateBpm}" else "--",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11.5f)),
            color = WatchTextPrimary,
            maxLines = 1,
          )
          Text(
            text = "BPM",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
            color = WatchHeartCrimson,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun SolarisWatchFace(
  nowMillis: Long,
  health: HealthSnapshot,
  systemControl: SystemControlState,
  onNavigate: (WatchDestination) -> Unit,
) {
  val m = LocalWatchMetrics.current
  val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
  val hour = cal.get(Calendar.HOUR)
  val minute = cal.get(Calendar.MINUTE)
  val second = cal.get(Calendar.SECOND)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.radialGradient(
            colors = listOf(Color(0xFF0A2E47), Color(0xFF061321), WatchBlack)
          )
        )
        .padding(m.dp(10f))
  ) {
    // Analog dial with glowing cosmic arc
    Canvas(modifier = Modifier.fillMaxSize().padding(bottom = m.dp(18f))) {
      val center = Offset(size.width / 2f, size.height / 2f)
      val radius = size.minDimension * 0.43f

      drawCircle(
        brush =
          Brush.sweepGradient(
            colors = listOf(WatchCyan, Color(0xFF0A84FF), WatchPurple, WatchCyan),
            center = center,
          ),
        radius = radius,
        center = center,
        style = Stroke(width = 2.5.dp.toPx()),
      )

      // Hour markers
      for (i in 0 until 12) {
        val angle = (i * 30 - 90) * (PI / 180.0)
        val inner = radius * 0.84f
        val outer = radius * 0.94f
        drawLine(
          color = if (i % 3 == 0) WatchCyan else Color(0x66FFFFFF),
          start =
            Offset(
              center.x + (inner * cos(angle)).toFloat(),
              center.y + (inner * sin(angle)).toFloat(),
            ),
          end =
            Offset(
              center.x + (outer * cos(angle)).toFloat(),
              center.y + (outer * sin(angle)).toFloat(),
            ),
          strokeWidth = if (i % 3 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }

      // Hour hand
      val hourAngle = ((hour + minute / 60f) * 30f - 90f) * (PI / 180.0)
      drawLine(
        color = WatchTextPrimary,
        start = center,
        end =
          Offset(
            center.x + (radius * 0.48f * cos(hourAngle)).toFloat(),
            center.y + (radius * 0.48f * sin(hourAngle)).toFloat(),
          ),
        strokeWidth = 3.5.dp.toPx(),
        cap = StrokeCap.Round,
      )

      // Minute hand
      val minAngle = ((minute + second / 60f) * 6f - 90f) * (PI / 180.0)
      drawLine(
        color = WatchCyan,
        start = center,
        end =
          Offset(
            center.x + (radius * 0.72f * cos(minAngle)).toFloat(),
            center.y + (radius * 0.72f * sin(minAngle)).toFloat(),
          ),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round,
      )

      // Second hand
      val secAngle = (second * 6f - 90f) * (PI / 180.0)
      drawLine(
        color = WatchOrange,
        start = center,
        end =
          Offset(
            center.x + (radius * 0.82f * cos(secAngle)).toFloat(),
            center.y + (radius * 0.82f * sin(secAngle)).toFloat(),
          ),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round,
      )

      drawCircle(color = WatchOrange, radius = 3.dp.toPx(), center = center)
    }

    // Corner complications
    Row(
      modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = formatIndonesianShortDate(nowMillis),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
        color = WatchCyan,
      )
      Text(
        text = "${systemControl.batteryPercent}%",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
        color = WatchBatteryGreen,
        modifier = Modifier.clickable { onNavigate(WatchDestination.CONTROL_CENTER) },
      )
    }

    Text(
      text = "${health.stepsToday} lkh",
      style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
      color = WatchActivityExercise,
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = m.dp(22f))
          .clickable { onNavigate(WatchDestination.HEALTH) },
    )
  }
}

@Composable
private fun ChronoClassicFace(
  nowMillis: Long,
  health: HealthSnapshot,
  systemControl: SystemControlState,
  onNavigate: (WatchDestination) -> Unit,
) {
  val m = LocalWatchMetrics.current
  val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
  val hour = cal.get(Calendar.HOUR)
  val minute = cal.get(Calendar.MINUTE)
  val second = cal.get(Calendar.SECOND)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color(0xFF0A0B0E))
        .padding(m.dp(10f))
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(bottom = m.dp(18f))) {
      val center = Offset(size.width / 2f, size.height / 2f)
      val radius = size.minDimension * 0.44f

      drawCircle(
        color = Color(0xFF232730),
        radius = radius,
        center = center,
        style = Stroke(width = 1.5.dp.toPx()),
      )

      for (i in 0 until 60) {
        val angle = (i * 6 - 90) * (PI / 180.0)
        val isMajor = i % 5 == 0
        val inner = radius * (if (isMajor) 0.82f else 0.90f)
        val outer = radius * 0.96f
        drawLine(
          color = if (isMajor) WatchTextPrimary else Color(0x55FFFFFF),
          start =
            Offset(
              center.x + (inner * cos(angle)).toFloat(),
              center.y + (inner * sin(angle)).toFloat(),
            ),
          end =
            Offset(
              center.x + (outer * cos(angle)).toFloat(),
              center.y + (outer * sin(angle)).toFloat(),
            ),
          strokeWidth = if (isMajor) 2.dp.toPx() else 0.9.dp.toPx(),
        )
      }

      val hourAngle = ((hour + minute / 60f) * 30f - 90f) * (PI / 180.0)
      drawLine(
        color = WatchTextPrimary,
        start = center,
        end =
          Offset(
            center.x + (radius * 0.50f * cos(hourAngle)).toFloat(),
            center.y + (radius * 0.50f * sin(hourAngle)).toFloat(),
          ),
        strokeWidth = 3.8.dp.toPx(),
        cap = StrokeCap.Round,
      )

      val minAngle = ((minute + second / 60f) * 6f - 90f) * (PI / 180.0)
      drawLine(
        color = WatchTextPrimary,
        start = center,
        end =
          Offset(
            center.x + (radius * 0.74f * cos(minAngle)).toFloat(),
            center.y + (radius * 0.74f * sin(minAngle)).toFloat(),
          ),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
      )

      val secAngle = (second * 6f - 90f) * (PI / 180.0)
      drawLine(
        color = WatchActivityMove,
        start = center,
        end =
          Offset(
            center.x + (radius * 0.84f * cos(secAngle)).toFloat(),
            center.y + (radius * 0.84f * sin(secAngle)).toFloat(),
          ),
        strokeWidth = 1.5.dp.toPx(),
        cap = StrokeCap.Round,
      )
      drawCircle(color = WatchActivityMove, radius = 3.2.dp.toPx(), center = center)
    }

    Row(
      modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "BPM ${if (health.heartRateBpm > 0) health.heartRateBpm else "--"}",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
        color = WatchHeartCrimson,
        modifier = Modifier.clickable { onNavigate(WatchDestination.HEALTH) },
      )
      Text(
        text = "${systemControl.batteryPercent}%",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
        color = WatchBatteryAmber,
      )
    }
  }
}

@Composable
private fun MinimalBoldFace(
  nowMillis: Long,
  health: HealthSnapshot,
  systemControl: SystemControlState,
  onNavigate: (WatchDestination) -> Unit,
) {
  val m = LocalWatchMetrics.current
  val parts = formatTimeHHMM(nowMillis).split(":")
  val hh = parts.getOrElse(0) { "00" }
  val mm = parts.getOrElse(1) { "00" }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(listOf(Color(0xFF1A0F24), WatchBlack))
        )
        .padding(horizontal = m.dp(12f), vertical = m.dp(8f)),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = formatIndonesianShortDate(nowMillis),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
        color = WatchTextSecondary,
      )
      Text(
        text = "${health.stepsToday} lkh",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
        color = WatchActivityExercise,
        modifier = Modifier.clickable { onNavigate(WatchDestination.HEALTH) },
      )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = hh,
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontFamily = WatchDisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = m.sp(54f),
            lineHeight = m.sp(52f),
          ),
        color = WatchTextPrimary,
      )
      Text(
        text = mm,
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontFamily = WatchDisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = m.sp(54f),
            lineHeight = m.sp(52f),
          ),
        color = WatchCyan,
      )
    }

    Text(
      text = "Baterai ${systemControl.batteryPercent}%",
      style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
      color = WatchBatteryGreen,
      modifier = Modifier.padding(bottom = m.dp(22f)),
    )
  }
}

@Composable
private fun PowerSaverWatchFace(
  nowMillis: Long,
  batteryPercent: Int,
  isCharging: Boolean,
  stepsToday: Int,
  onOpenControls: () -> Unit,
  onOpenHealth: () -> Unit,
) {
  val m = LocalWatchMetrics.current
  Column(
    modifier = Modifier.fillMaxSize().background(WatchBlack).padding(m.dp(12f)),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier =
        Modifier
          .clip(RoundedCornerShape(50))
          .background(Color(0xFF0E1B11))
          .clickable(onClick = onOpenControls)
          .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Filled.BatterySaver,
        contentDescription = "Mode Hemat Baterai",
        tint = PowerSaverGreen,
        modifier = Modifier.size(m.dp(12f)),
      )
      Spacer(modifier = Modifier.width(m.dp(4f)))
      Text(
        text = "HEMAT $batteryPercent%" + if (isCharging) " ⚡" else "",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
        color = PowerSaverGreen,
      )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = formatTimeHHMM(nowMillis),
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontFamily = WatchDisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = m.sp(48f),
            lineHeight = m.sp(50f),
          ),
        color = PowerSaverGreen,
      )
      Text(
        text = formatIndonesianShortDate(nowMillis),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
        color = WatchTextSecondary,
      )
    }

    Text(
      text = "$stepsToday langkah hari ini",
      style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
      color = PowerSaverGreen.copy(alpha = 0.85f),
      modifier = Modifier.padding(bottom = m.dp(22f)).clickable(onClick = onOpenHealth),
    )
  }
}

@Composable
private fun CustomWallpaperFace(
  nowMillis: Long,
  wallpaperPath: String,
  wallpaperUpdatedAt: Long,
  onOpenCompanion: () -> Unit,
) {
  val m = LocalWatchMetrics.current
  val bitmap =
    androidx.compose.runtime.remember(wallpaperPath, wallpaperUpdatedAt) {
      if (wallpaperPath.isBlank()) null
      else {
        val f = File(wallpaperPath)
        if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
        else null
      }
    }

  Box(modifier = Modifier.fillMaxSize().background(WatchBlack)) {
    if (bitmap != null) {
      Image(
        bitmap = bitmap,
        contentDescription = "Wallpaper Custom",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      // Subtle legibility scrim at bottom for clock & date
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(Color(0x22000000), Color.Transparent, Color(0xCC000000))
              )
            )
      )
    } else {
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(listOf(Color(0xFF102A43), Color(0xFF0A1422), WatchBlack))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Row(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(WatchSurfaceElevated.copy(alpha = 0.9f))
              .border(1.dp, WatchCyan.copy(alpha = 0.55f), RoundedCornerShape(50))
              .clickable(onClick = onOpenCompanion)
              .padding(horizontal = m.dp(10f), vertical = m.dp(7f))
              .testTag("empty_custom_wallpaper_qr_btn"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.QrCode2,
            contentDescription = null,
            tint = WatchCyan,
            modifier = Modifier.size(m.dp(15f)),
          )
          Spacer(modifier = Modifier.width(m.dp(5f)))
          Text(
            text = "Pasang via HP",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
            color = WatchTextPrimary,
          )
        }
      }
    }

    // Apple Watch Photos-style bottom-left digital clock + Indonesian date
    Column(
      modifier =
        Modifier
          .align(Alignment.BottomStart)
          .padding(start = m.dp(10f), bottom = m.dp(24f)),
    ) {
      Text(
        text = formatTimeHHMM(nowMillis),
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontFamily = WatchDisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = m.sp(38f),
            lineHeight = m.sp(38f),
          ),
        color = Color.White,
      )
      Text(
        text = formatIndonesianShortDate(nowMillis),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11.5f)),
        color = Color(0xFFE5E7EB),
      )
    }
  }
}

@Composable
private fun WatchFacePickerOverlay(
  currentStyle: WatchFaceStyle,
  hasCustomWallpaper: Boolean,
  onSelect: (WatchFaceStyle) -> Unit,
  onOpenCustomQr: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current
  val scrollState = rememberScrollState()
  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(WatchBlack)
        .padding(m.dp(10f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = m.dp(6f)),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Tampilan Jam",
        style = MaterialTheme.typography.titleMedium.copy(fontSize = m.sp(13f)),
        color = WatchCyan,
      )
      Text(
        text = "Tutup",
        style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
        color = WatchTextSecondary,
        modifier = Modifier.clickable(onClick = onClose).padding(m.dp(4f)),
      )
    }

    Column(
      modifier = Modifier.weight(1f).verticalScroll(scrollState),
      verticalArrangement = Arrangement.spacedBy(m.dp(5f)),
    ) {
      WatchFaceStyle.entries.forEach { style ->
        val selected = style == currentStyle
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(m.dp(12f)))
              .background(if (selected) WatchCyan.copy(alpha = 0.16f) else WatchSurface)
              .border(
                width = 1.dp,
                color = if (selected) WatchCyan else Color(0x22FFFFFF),
                shape = RoundedCornerShape(m.dp(12f)),
              )
              .clickable { onSelect(style) }
              .padding(horizontal = m.dp(10f), vertical = m.dp(7f))
              .testTag("face_option_${style.name}"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = style.labelId,
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
              color = WatchTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (style == WatchFaceStyle.CUSTOM_WALLPAPER && !hasCustomWallpaper)
                  "Scan QR dari HP"
                else style.subtitle,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
              color = WatchTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (style == WatchFaceStyle.CUSTOM_WALLPAPER) {
            Row(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(50))
                  .background(WatchCyan.copy(alpha = 0.22f))
                  .clickable(onClick = onOpenCustomQr)
                  .padding(horizontal = m.dp(7f), vertical = m.dp(3f))
                  .testTag("face_custom_qr_btn"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.QrCode2,
                contentDescription = "Scan QR HP",
                tint = WatchCyan,
                modifier = Modifier.size(m.dp(11f)),
              )
              Spacer(modifier = Modifier.width(m.dp(3f)))
              Text(
                text = "QR HP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
                color = WatchCyan,
              )
            }
          } else if (selected) {
            Box(
              modifier = Modifier.size(m.dp(8f)).clip(CircleShape).background(WatchCyan)
            )
          }
        }
      }
    }
  }
}
