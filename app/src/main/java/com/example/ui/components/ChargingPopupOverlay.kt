package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchTextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChargingPopupOverlay(
  visible: Boolean,
  nowMillis: Long,
  batteryPercent: Int,
  chargingSourceLabel: String,
  isPinned: Boolean,
  powerSaverMode: Boolean,
  onTogglePin: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = visible, onBack = onDismiss)

  val enterAnim =
    if (powerSaverMode) {
      fadeIn(tween(140))
    } else {
      scaleIn(
        initialScale = 0.76f,
        animationSpec =
          spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
      ) + fadeIn(tween(180))
    }

  val exitAnim =
    if (powerSaverMode) {
      fadeOut(tween(130))
    } else {
      scaleOut(targetScale = 0.88f, animationSpec = tween(160)) + fadeOut(tween(150))
    }

  AnimatedVisibility(
    visible = visible,
    enter = enterAnim,
    exit = exitAnim,
    modifier = modifier.fillMaxSize(),
  ) {
    ChargingPopupContent(
      nowMillis = nowMillis,
      batteryPercent = batteryPercent,
      chargingSourceLabel = chargingSourceLabel,
      isPinned = isPinned,
      powerSaverMode = powerSaverMode,
      onTogglePin = onTogglePin,
      onDismiss = onDismiss,
    )
  }
}

@Composable
private fun ChargingPopupContent(
  nowMillis: Long,
  batteryPercent: Int,
  chargingSourceLabel: String,
  isPinned: Boolean,
  powerSaverMode: Boolean,
  onTogglePin: () -> Unit,
  onDismiss: () -> Unit,
) {
  val m = LocalWatchMetrics.current
  val clampedPercent = batteryPercent.coerceIn(0, 100)
  val targetSweep = (clampedPercent / 100f) * 360f

  val animatedSweep = remember { Animatable(0f) }
  LaunchedEffect(targetSweep, powerSaverMode) {
    animatedSweep.animateTo(
      targetValue = targetSweep,
      animationSpec =
        tween(
          durationMillis = if (powerSaverMode) 220 else 820,
          easing = FastOutSlowInEasing,
        ),
    )
  }

  val pulseTransition = rememberInfiniteTransition(label = "charging_bolt_pulse")
  val boltGlowAlpha by
    pulseTransition.animateFloat(
      initialValue = if (powerSaverMode) 0.9f else 0.72f,
      targetValue = 1.0f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "bolt_glow",
    )

  val ringColorPrimary = if (powerSaverMode) PowerSaverGreen else WatchBatteryGreen
  val ringColorHighlight = if (powerSaverMode) Color(0xFF53E86B) else Color(0xFF72FF96)
  val ringTrackColor = Color(0xFF13361E)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.radialGradient(
            colors =
              if (powerSaverMode) listOf(WatchBlack, WatchBlack)
              else listOf(Color(0xFF0E331A), Color(0xFF041008), WatchBlack)
          )
        )
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss,
        )
        .padding(horizontal = m.dp(10f), vertical = m.dp(8f))
        .testTag("charging_popup_overlay")
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      // Top nightstand-style header: current time + pin toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = formatTimeHHMM(nowMillis),
          style =
            MaterialTheme.typography.titleSmall.copy(
              fontFamily = WatchDisplayFont,
              fontWeight = FontWeight.SemiBold,
              fontSize = m.sp(13f),
            ),
          color = Color(0xFFD2FFE0),
        )

        Row(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(
                if (isPinned) ringColorPrimary.copy(alpha = 0.24f)
                else Color(0x26FFFFFF)
              )
              .border(
                width = 1.dp,
                color = if (isPinned) ringColorPrimary.copy(alpha = 0.75f) else Color(0x22FFFFFF),
                shape = RoundedCornerShape(50),
              )
              .clickable(onClick = onTogglePin)
              .padding(horizontal = m.dp(7f), vertical = m.dp(4f))
              .testTag("charging_popup_pin_btn"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.Bedtime,
            contentDescription = "Mode Meja",
            tint = if (isPinned) ringColorHighlight else WatchTextSecondary,
            modifier = Modifier.size(m.dp(11f)),
          )
          Spacer(modifier = Modifier.width(m.dp(3f)))
          Text(
            text = if (isPinned) "Meja ON" else "Mode Meja",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
            color = if (isPinned) Color.White else WatchTextSecondary,
            maxLines = 1,
          )
        }
      }

      // Hero watchOS circular charging ring with lightning bolt + percentage
      Box(
        modifier = Modifier.size(m.dp(126f)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val strokePx = size.minDimension * 0.105f
          val inset = strokePx * 0.65f
          val arcDiameter = size.minDimension - inset * 2f
          val arcTopLeft = Offset((size.width - arcDiameter) / 2f, (size.height - arcDiameter) / 2f)
          val arcSize = Size(arcDiameter, arcDiameter)

          // Dark emerald track
          drawArc(
            color = ringTrackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokePx),
          )

          val sweep = animatedSweep.value
          if (sweep > 0.5f) {
            if (!powerSaverMode) {
              // Subtle outer glow stroke
              drawArc(
                color = ringColorPrimary.copy(alpha = 0.24f * boltGlowAlpha),
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx * 1.48f, cap = StrokeCap.Round),
              )
            }

            // Vivid watchOS charging ring sweep
            drawArc(
              brush =
                Brush.sweepGradient(
                  colors =
                    listOf(
                      ringColorPrimary,
                      ringColorHighlight,
                      ringColorPrimary,
                    ),
                ),
              startAngle = -90f,
              sweepAngle = sweep,
              useCenter = false,
              topLeft = arcTopLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Luminous leading head dot
            val endAngleRad = (-90f + sweep) * (PI / 180.0)
            val radius = arcDiameter / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val tipCenter =
              Offset(
                x = center.x + (radius * cos(endAngleRad)).toFloat(),
                y = center.y + (radius * sin(endAngleRad)).toFloat(),
              )
            drawCircle(
              color = Color(0xFFE6FFED).copy(alpha = 0.9f),
              radius = strokePx * 0.28f,
              center = tipCenter,
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          // Crisp watchOS Lightning Bolt inside ring
          Canvas(modifier = Modifier.size(m.dp(24f))) {
            val w = size.width
            val h = size.height
            val boltPath =
              Path().apply {
                moveTo(w * 0.58f, h * 0.04f)
                lineTo(w * 0.20f, h * 0.55f)
                lineTo(w * 0.48f, h * 0.55f)
                lineTo(w * 0.38f, h * 0.96f)
                lineTo(w * 0.80f, h * 0.43f)
                lineTo(w * 0.52f, h * 0.43f)
                close()
              }
            drawPath(
              path = boltPath,
              color = ringColorHighlight.copy(alpha = boltGlowAlpha),
            )
          }

          Spacer(modifier = Modifier.height(m.dp(2f)))

          Text(
            text = "$clampedPercent%",
            style =
              MaterialTheme.typography.headlineLarge.copy(
                fontFamily = WatchDisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = m.sp(27f),
                lineHeight = m.sp(28f),
              ),
            color = Color.White,
            modifier = Modifier.testTag("charging_popup_percent"),
          )
        }
      }

      // Bottom status badge + dismiss hint
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(m.dp(2f)),
      ) {
        val statusText =
          when {
            clampedPercent >= 100 -> "Daya Penuh"
            chargingSourceLabel.isNotBlank() -> "Mengisi • $chargingSourceLabel"
            else -> "Sedang Mengisi"
          }
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(ringColorPrimary.copy(alpha = 0.16f))
              .padding(horizontal = m.dp(9f), vertical = m.dp(3f))
        ) {
          Text(
            text = statusText,
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = m.sp(10f),
              ),
            color = ringColorHighlight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = if (isPinned) "Mode Meja aktif • Ketuk untuk tutup" else "Ketuk layar untuk tutup",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
          color = WatchTextSecondary.copy(alpha = 0.8f),
          maxLines = 1,
        )
      }
    }
  }
}
