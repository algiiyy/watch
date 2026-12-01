package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.WatchAppItem
import com.example.model.WatchDestination
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchActivityExercise
import com.example.ui.theme.WatchActivityMove
import com.example.ui.theme.WatchActivityStand
import com.example.ui.theme.WatchDisplayFont
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class WatchIconCategory {
  ACTIVITY,
  HEART,
  NOTIFICATIONS,
  CONTROL,
  TIMER,
  FLASHLIGHT,
  SETTINGS,
  MUSIC,
  STORE,
  PHONE,
  MESSAGES,
  CAMERA,
  PHOTOS,
  MAPS,
  CALENDAR,
  CLOCK,
  WEATHER,
  CALCULATOR,
  BROWSER,
}

fun resolveWatchIconCategory(app: WatchAppItem): WatchIconCategory? {
  if (app.builtInDestination != null) {
    return when {
      app.label.contains("Detak", ignoreCase = true) -> WatchIconCategory.HEART
      app.builtInDestination == WatchDestination.HEALTH -> WatchIconCategory.ACTIVITY
      app.builtInDestination == WatchDestination.NOTIFICATIONS -> WatchIconCategory.NOTIFICATIONS
      app.builtInDestination == WatchDestination.CONTROL_CENTER -> WatchIconCategory.CONTROL
      app.builtInDestination == WatchDestination.TIMER -> WatchIconCategory.TIMER
      app.builtInDestination == WatchDestination.FLASHLIGHT -> WatchIconCategory.FLASHLIGHT
      app.builtInDestination == WatchDestination.SETTINGS -> WatchIconCategory.SETTINGS
      else -> null
    }
  }

  val pkg = app.packageName.orEmpty().lowercase()
  val lbl = app.label.lowercase()
  return when {
    pkg.contains("vending") || lbl.contains("play store") || lbl.contains("app store") || lbl == "store" ->
      WatchIconCategory.STORE
    pkg.contains("music") || pkg.contains("spotify") || pkg.contains("player") || lbl.contains("music") || lbl.contains("musik") ->
      WatchIconCategory.MUSIC
    pkg.contains("dialer") || pkg.contains("telecom") || lbl == "phone" || lbl == "telepon" ->
      WatchIconCategory.PHONE
    pkg.contains("messaging") || pkg.contains("mms") || pkg.contains("whatsapp") || lbl.contains("message") || lbl.contains("pesan") ->
      WatchIconCategory.MESSAGES
    pkg.contains("settings") || lbl.contains("settings") || lbl.contains("setelan") || lbl.contains("pengaturan") ->
      WatchIconCategory.SETTINGS
    pkg.contains("camera") || lbl.contains("camera") || lbl.contains("kamera") ->
      WatchIconCategory.CAMERA
    pkg.contains("gallery") || pkg.contains("photos") || lbl.contains("photos") || lbl.contains("galeri") || lbl.contains("foto") ->
      WatchIconCategory.PHOTOS
    pkg.contains("maps") || lbl.contains("maps") || lbl.contains("peta") ->
      WatchIconCategory.MAPS
    pkg.contains("calendar") || lbl.contains("calendar") || lbl.contains("kalender") ->
      WatchIconCategory.CALENDAR
    pkg.contains("deskclock") || lbl == "clock" || lbl == "jam" ->
      WatchIconCategory.CLOCK
    pkg.contains("weather") || lbl.contains("weather") || lbl.contains("cuaca") ->
      WatchIconCategory.WEATHER
    pkg.contains("calculator") || lbl.contains("calc") || lbl.contains("kalkulator") ->
      WatchIconCategory.CALCULATOR
    pkg.contains("chrome") || pkg.contains("browser") || lbl.contains("chrome") || lbl.contains("browser") ->
      WatchIconCategory.BROWSER
    else -> null
  }
}

@Composable
fun WatchStyledCircleIcon(
  category: WatchIconCategory,
  label: String,
  nowMillis: Long,
  powerSaverMode: Boolean,
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current
  val localeId = Locale.Builder().setLanguage("id").setRegion("ID").build()

  if (powerSaverMode) {
    Box(
      modifier = modifier.clip(CircleShape).background(Color(0xFF102014)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector =
          when (category) {
            WatchIconCategory.MUSIC -> Icons.Filled.MusicNote
            WatchIconCategory.PHONE -> Icons.Filled.Call
            WatchIconCategory.MESSAGES -> Icons.Filled.ChatBubble
            WatchIconCategory.HEART -> Icons.Filled.Favorite
            WatchIconCategory.NOTIFICATIONS -> Icons.Filled.Notifications
            WatchIconCategory.CONTROL -> Icons.Filled.Tune
            WatchIconCategory.FLASHLIGHT -> Icons.Filled.FlashlightOn
            WatchIconCategory.SETTINGS -> Icons.Filled.Settings
            WatchIconCategory.WEATHER -> Icons.Filled.WbSunny
            WatchIconCategory.BROWSER -> Icons.Filled.Public
            WatchIconCategory.MAPS -> Icons.Filled.DirectionsCar
            else -> Icons.Filled.Settings
          },
        contentDescription = label,
        tint = PowerSaverGreen,
        modifier = Modifier.fillMaxSize(0.52f),
      )
    }
    return
  }

  when (category) {
    WatchIconCategory.ACTIVITY -> {
      Box(
        modifier = modifier.clip(CircleShape).background(Color(0xFF0A0A0D)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize(0.76f)) {
          val s = size.minDimension * 0.14f
          val rings =
            listOf(
              Triple(WatchActivityMove, 0.96f, 305f),
              Triple(WatchActivityExercise, 0.68f, 265f),
              Triple(WatchActivityStand, 0.40f, 230f),
            )
          rings.forEach { (color, scale, sweep) ->
            val diameter = size.minDimension * scale
            val inset = (size.minDimension - diameter) / 2f
            drawArc(
              color = color.copy(alpha = 0.22f),
              startAngle = -90f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = Offset(inset, inset),
              size = Size(diameter, diameter),
              style = Stroke(width = s, cap = StrokeCap.Round),
            )
            drawArc(
              color = color,
              startAngle = -90f,
              sweepAngle = sweep,
              useCenter = false,
              topLeft = Offset(inset, inset),
              size = Size(diameter, diameter),
              style = Stroke(width = s, cap = StrokeCap.Round),
            )
          }
        }
      }
    }

    WatchIconCategory.HEART -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.radialGradient(listOf(Color(0xFF3A0B18), Color(0xFF14050A)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Favorite,
          contentDescription = label,
          tint = Color(0xFFFF2D55),
          modifier = Modifier.fillMaxSize(0.56f),
        )
      }
    }

    WatchIconCategory.MUSIC -> {
      // Vibrant coral-crimson Apple Music inspired circle with centered white music note
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                colors = listOf(Color(0xFFFF4D6D), Color(0xFFFA1D3B), Color(0xFFD91432))
              )
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.MusicNote,
          contentDescription = label,
          tint = Color.White,
          modifier = Modifier.fillMaxSize(0.60f),
        )
      }
    }

    WatchIconCategory.STORE -> {
      // Crisp ocean-blue App Store style circle with geometric white 3-bar "A" triangle
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                colors = listOf(Color(0xFF36C2FF), Color(0xFF0A84FF), Color(0xFF0055D4))
              )
            ),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
          val stroke = size.minDimension * 0.13f
          val cx = size.width / 2f
          val topY = size.height * 0.16f
          val botY = size.height * 0.84f
          // Left leg
          drawLine(
            color = Color.White,
            start = Offset(cx + size.width * 0.04f, topY),
            end = Offset(size.width * 0.22f, botY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
          )
          // Right leg
          drawLine(
            color = Color.White,
            start = Offset(cx - size.width * 0.04f, topY),
            end = Offset(size.width * 0.78f, botY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
          )
          // Crossbar
          drawLine(
            color = Color.White,
            start = Offset(size.width * 0.14f, size.height * 0.64f),
            end = Offset(size.width * 0.86f, size.height * 0.64f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
          )
        }
      }
    }

    WatchIconCategory.PHONE -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(Color(0xFF5CE66D), Color(0xFF28CD41)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Call,
          contentDescription = label,
          tint = Color.White,
          modifier = Modifier.fillMaxSize(0.56f),
        )
      }
    }

    WatchIconCategory.MESSAGES -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(Color(0xFF64E878), Color(0xFF24B33D)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.ChatBubble,
          contentDescription = label,
          tint = Color.White,
          modifier = Modifier.fillMaxSize(0.52f),
        )
      }
    }

    WatchIconCategory.SETTINGS -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(Color(0xFF8E95A3), Color(0xFF4A4E59)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Settings,
          contentDescription = label,
          tint = Color(0xFFF2F4F8),
          modifier = Modifier.fillMaxSize(0.62f),
        )
      }
    }

    WatchIconCategory.CAMERA -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.radialGradient(listOf(Color(0xFF4A4F5A), Color(0xFF1D1F24)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize(0.76f)) {
          val center = Offset(size.width / 2f, size.height / 2f)
          drawCircle(color = Color(0xFF101319), radius = size.minDimension * 0.44f, center = center)
          drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xFF1E5AA8), Color(0xFF0A1428))),
            radius = size.minDimension * 0.30f,
            center = center,
          )
          drawCircle(
            color = Color(0xAA7CD3FF),
            radius = size.minDimension * 0.08f,
            center = Offset(center.x - size.width * 0.1f, center.y - size.height * 0.1f),
          )
        }
      }
    }

    WatchIconCategory.PHOTOS -> {
      // Crisp white circle with 8-petal colorful flower wheel
      Box(
        modifier = modifier.clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize(0.78f)) {
          val colors =
            listOf(
              Color(0xFFFF3B30),
              Color(0xFFFF9500),
              Color(0xFFFFCC00),
              Color(0xFF34C759),
              Color(0xFF00C7BE),
              Color(0xFF007AFF),
              Color(0xFF5856D6),
              Color(0xFFAF52DE),
            )
          val center = Offset(size.width / 2f, size.height / 2f)
          val petalW = size.width * 0.24f
          val petalH = size.height * 0.40f
          colors.forEachIndexed { idx, color ->
            rotate(degrees = idx * 45f, pivot = center) {
              drawRoundRect(
                color = color.copy(alpha = 0.85f),
                topLeft = Offset(center.x - petalW / 2f, center.y - petalH * 1.15f),
                size = Size(petalW, petalH),
                cornerRadius = CornerRadius(petalW / 2f, petalW / 2f),
              )
            }
          }
        }
      }
    }

    WatchIconCategory.CALENDAR -> {
      val dayName = SimpleDateFormat("EEE", localeId).format(Date(nowMillis)).uppercase()
      val dayNum = SimpleDateFormat("d", localeId).format(Date(nowMillis))
      Box(
        modifier = modifier.clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = dayName.take(3),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = m.sp(8f),
                lineHeight = m.sp(8.5f),
              ),
            color = Color(0xFFFF3B30),
          )
          Text(
            text = dayNum,
            style =
              MaterialTheme.typography.titleMedium.copy(
                fontFamily = WatchDisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = m.sp(17f),
                lineHeight = m.sp(18f),
              ),
            color = Color(0xFF14161B),
          )
        }
      }
    }

    WatchIconCategory.TIMER -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(Color(0xFF1C1C22)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize(0.84f)) {
          val center = Offset(size.width / 2f, size.height / 2f)
          val r = size.minDimension / 2f
          drawArc(
            color = Color(0xFFFF9F0A),
            startAngle = -90f,
            sweepAngle = 240f,
            useCenter = false,
            style = Stroke(width = size.minDimension * 0.12f, cap = StrokeCap.Round),
          )
          drawLine(
            color = Color.White,
            start = center,
            end = Offset(center.x, center.y - r * 0.56f),
            strokeWidth = size.minDimension * 0.08f,
            cap = StrokeCap.Round,
          )
          drawCircle(color = Color(0xFFFF9F0A), radius = size.minDimension * 0.08f, center = center)
        }
      }
    }

    WatchIconCategory.CLOCK -> {
      val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
      val hr = cal.get(Calendar.HOUR)
      val min = cal.get(Calendar.MINUTE)
      Box(
        modifier = modifier.clip(CircleShape).background(Color(0xFF14161B)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize(0.84f)) {
          val center = Offset(size.width / 2f, size.height / 2f)
          val r = size.minDimension * 0.45f
          drawCircle(color = Color(0xFF282C35), radius = r, center = center)
          val hrAngle = ((hr + min / 60f) * 30f - 90f) * (PI / 180.0)
          val minAngle = (min * 6f - 90f) * (PI / 180.0)
          drawLine(
            color = Color.White,
            start = center,
            end =
              Offset(
                center.x + (r * 0.52f * cos(hrAngle)).toFloat(),
                center.y + (r * 0.52f * sin(hrAngle)).toFloat(),
              ),
            strokeWidth = size.minDimension * 0.08f,
            cap = StrokeCap.Round,
          )
          drawLine(
            color = Color(0xFFFF9F0A),
            start = center,
            end =
              Offset(
                center.x + (r * 0.78f * cos(minAngle)).toFloat(),
                center.y + (r * 0.78f * sin(minAngle)).toFloat(),
              ),
            strokeWidth = size.minDimension * 0.06f,
            cap = StrokeCap.Round,
          )
        }
      }
    }

    WatchIconCategory.MAPS -> {
      Box(
        modifier = modifier.clip(CircleShape).background(Color(0xFFE9F4EC)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          // Green park & blue route
          drawRect(
            color = Color(0xFF7AD98A),
            topLeft = Offset(0f, 0f),
            size = Size(size.width * 0.52f, size.height * 0.52f),
          )
          drawLine(
            color = Color(0xFF0A84FF),
            start = Offset(size.width * 0.12f, size.height * 0.85f),
            end = Offset(size.width * 0.85f, size.height * 0.15f),
            strokeWidth = size.minDimension * 0.15f,
            cap = StrokeCap.Round,
          )
          drawCircle(
            color = Color.White,
            radius = size.minDimension * 0.19f,
            center = Offset(size.width * 0.56f, size.height * 0.44f),
          )
          drawCircle(
            color = Color(0xFFFF3B30),
            radius = size.minDimension * 0.12f,
            center = Offset(size.width * 0.56f, size.height * 0.44f),
          )
        }
      }
    }

    WatchIconCategory.WEATHER -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(Color(0xFF28A3FF), Color(0xFF0066CC)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.WbSunny,
          contentDescription = label,
          tint = Color(0xFFFFD60A),
          modifier = Modifier.fillMaxSize(0.56f),
        )
      }
    }

    WatchIconCategory.CALCULATOR -> {
      Box(
        modifier = modifier.clip(CircleShape).background(Color(0xFF24262C)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
          val w = size.width
          val h = size.height
          val r = w * 0.20f
          drawCircle(color = Color(0xFF6E7380), radius = r, center = Offset(w * 0.28f, h * 0.28f))
          drawCircle(color = Color(0xFF6E7380), radius = r, center = Offset(w * 0.72f, h * 0.28f))
          drawCircle(color = Color(0xFF6E7380), radius = r, center = Offset(w * 0.28f, h * 0.72f))
          drawCircle(color = Color(0xFFFF9F0A), radius = r, center = Offset(w * 0.72f, h * 0.72f))
        }
      }
    }

    WatchIconCategory.NOTIFICATIONS -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(Color(0xFF5E5CE6), Color(0xFF0A84FF)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Notifications,
          contentDescription = label,
          tint = Color.White,
          modifier = Modifier.fillMaxSize(0.54f),
        )
      }
    }

    WatchIconCategory.CONTROL -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(Color(0xFF32ADE6), Color(0xFF0A84FF)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Tune,
          contentDescription = label,
          tint = Color.White,
          modifier = Modifier.fillMaxSize(0.54f),
        )
      }
    }

    WatchIconCategory.FLASHLIGHT -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(Color(0xFFE5E7EB)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.FlashlightOn,
          contentDescription = label,
          tint = Color(0xFF14161B),
          modifier = Modifier.fillMaxSize(0.56f),
        )
      }
    }

    WatchIconCategory.BROWSER -> {
      Box(
        modifier =
          modifier
            .clip(CircleShape)
            .background(
              Brush.radialGradient(listOf(Color(0xFF32D7FF), Color(0xFF007AFF)))
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Public,
          contentDescription = label,
          tint = Color.White,
          modifier = Modifier.fillMaxSize(0.58f),
        )
      }
    }
  }
}
