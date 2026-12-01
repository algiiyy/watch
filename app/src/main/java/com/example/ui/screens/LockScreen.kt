package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.components.formatIndonesianShortDate
import com.example.ui.components.formatTimeHHMM
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBatteryRed
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import kotlin.math.roundToInt

@Composable
fun LockScreen(
  nowMillis: Long,
  batteryPercent: Int,
  isCharging: Boolean,
  unreadCount: Int,
  pinLockEnabled: Boolean,
  enteredPin: String,
  pinError: Boolean,
  powerSaverMode: Boolean,
  onUnlockDirect: () -> Unit,
  onPinDigit: (Char) -> Unit,
  onPinBackspace: () -> Unit,
  onOpenChargingPopup: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current
  var showKeypad by remember(pinLockEnabled) { mutableStateOf(false) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }

  val shakeOffset = remember { Animatable(0f) }
  LaunchedEffect(pinError) {
    if (pinError) {
      for (dx in listOf(-10f, 10f, -7f, 7f, 0f)) {
        shakeOffset.animateTo(dx, spring(stiffness = Spring.StiffnessHigh))
      }
    }
  }

  val backgroundBrush =
    if (powerSaverMode) {
      Brush.verticalGradient(listOf(WatchBlack, WatchBlack))
    } else {
      Brush.radialGradient(
        colors = listOf(Color(0xFF102236), Color(0xFF06090F), WatchBlack)
      )
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(backgroundBrush)
        .pointerInput(pinLockEnabled, showKeypad) {
          detectVerticalDragGestures(
            onDragEnd = {
              if (dragOffsetY < -48f) {
                if (pinLockEnabled) {
                  showKeypad = true
                } else {
                  onUnlockDirect()
                }
              }
              dragOffsetY = 0f
            },
            onDragCancel = { dragOffsetY = 0f },
            onVerticalDrag = { _, dragAmount ->
              dragOffsetY = (dragOffsetY + dragAmount).coerceAtMost(0f)
            },
          )
        }
        .padding(horizontal = m.dp(10f), vertical = m.dp(8f))
  ) {
    if (showKeypad && pinLockEnabled) {
      Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = if (pinError) "PIN salah" else "Masukkan PIN",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11.5f)),
            color = if (pinError) WatchBatteryRed else WatchTextSecondary,
          )
          Spacer(modifier = Modifier.height(m.dp(5f)))
          Row(
            modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            horizontalArrangement = Arrangement.spacedBy(m.dp(8f)),
          ) {
            repeat(4) { idx ->
              val filled = idx < enteredPin.length
              Box(
                modifier =
                  Modifier
                    .size(m.dp(9f))
                    .clip(CircleShape)
                    .background(
                      when {
                        pinError -> WatchBatteryRed
                        filled -> MaterialTheme.colorScheme.primary
                        else -> WatchSurfaceElevated
                      }
                    )
                    .border(
                      width = 1.dp,
                      color = if (filled) Color.Transparent else Color(0x44FFFFFF),
                      shape = CircleShape,
                    )
              )
            }
          }
        }

        Column(
          verticalArrangement = Arrangement.spacedBy(m.dp(4f)),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
          rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(m.dp(6f))) {
              row.forEach { digit ->
                PinCircleKey(
                  label = digit.toString(),
                  onClick = { onPinDigit(digit) },
                  testTag = "pin_key_$digit",
                )
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(m.dp(6f))) {
            Box(
              modifier =
                Modifier
                  .size(m.dp(34f))
                  .clip(CircleShape)
                  .clickable { showKeypad = false }
                  .testTag("pin_cancel_button"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Batal",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
                color = WatchTextSecondary,
              )
            }
            PinCircleKey(
              label = "0",
              onClick = { onPinDigit('0') },
              testTag = "pin_key_0",
            )
            Box(
              modifier =
                Modifier
                  .size(m.dp(34f))
                  .clip(CircleShape)
                  .background(WatchSurfaceElevated.copy(alpha = 0.65f))
                  .clickable(onClick = onPinBackspace)
                  .testTag("pin_backspace_button"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Hapus digit",
                tint = WatchTextPrimary,
                modifier = Modifier.size(m.dp(15f)),
              )
            }
          }
        }
      }
    } else {
      Column(
        modifier = Modifier.fillMaxSize().offset { IntOffset(0, (dragOffsetY * 0.35f).roundToInt()) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Top status pill
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(RoundedCornerShape(50))
                .background(WatchSurfaceElevated.copy(alpha = 0.72f))
                .padding(horizontal = m.dp(7f), vertical = m.dp(3f)),
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = "Terkunci",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(m.dp(11f)),
            )
            Spacer(modifier = Modifier.width(m.dp(3f)))
            Text(
              text = if (pinLockEnabled) "PIN" else "Kunci",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
              color = WatchTextPrimary,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(RoundedCornerShape(50))
                .background(
                  if (isCharging) WatchBatteryGreen.copy(alpha = 0.18f)
                  else WatchSurfaceElevated.copy(alpha = 0.72f)
                )
                .then(
                  if (isCharging) Modifier.clickable(onClick = onOpenChargingPopup) else Modifier
                )
                .padding(horizontal = m.dp(7f), vertical = m.dp(3f))
                .testTag("lock_battery_pill"),
          ) {
            Icon(
              imageVector =
                if (isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
              contentDescription = "Baterai $batteryPercent%",
              tint = if (batteryPercent <= 20) WatchBatteryRed else WatchBatteryGreen,
              modifier = Modifier.size(m.dp(12f)),
            )
            Text(
              text = "$batteryPercent%",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
              color = WatchTextPrimary,
            )
          }
        }

        // Center clock & date
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = formatIndonesianShortDate(nowMillis).uppercase(),
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontSize = m.sp(11f),
                letterSpacing = m.sp(1.0f),
              ),
            color = if (powerSaverMode) MaterialTheme.colorScheme.primary else WatchCyan,
          )
          Text(
            text = formatTimeHHMM(nowMillis),
            style =
              MaterialTheme.typography.displayLarge.copy(
                fontFamily = WatchDisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = m.sp(48f),
                lineHeight = m.sp(50f),
              ),
            color = WatchTextPrimary,
          )
          if (unreadCount > 0) {
            Spacer(modifier = Modifier.height(m.dp(6f)))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(50))
                  .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                  .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    RoundedCornerShape(50),
                  )
                  .padding(horizontal = m.dp(9f), vertical = m.dp(3f)),
            ) {
              Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = "Notifikasi belum dibaca",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(m.dp(11f)),
              )
              Spacer(modifier = Modifier.width(m.dp(4f)))
              Text(
                text = "$unreadCount Notifikasi",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
                color = WatchTextPrimary,
              )
            }
          }
        }

        // Bottom unlock pill
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(50))
              .background(WatchSurfaceElevated.copy(alpha = 0.85f))
              .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(50))
              .clickable {
                if (pinLockEnabled) showKeypad = true else onUnlockDirect()
              }
              .padding(horizontal = m.dp(10f), vertical = m.dp(7f))
              .testTag("lock_unlock_button"),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.KeyboardArrowUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(m.dp(15f)),
          )
          Spacer(modifier = Modifier.width(m.dp(4f)))
          Text(
            text = if (pinLockEnabled) "Masukkan PIN" else "Buka Jam",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
            color = WatchTextPrimary,
          )
        }
      }
    }
  }
}

@Composable
private fun PinCircleKey(
  label: String,
  onClick: () -> Unit,
  testTag: String,
) {
  val m = LocalWatchMetrics.current
  Box(
    modifier =
      Modifier
        .size(m.dp(34f))
        .clip(CircleShape)
        .background(WatchSurfaceElevated.copy(alpha = 0.92f))
        .border(0.8.dp, Color(0x22FFFFFF), CircleShape)
        .clickable(onClick = onClick)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style =
        MaterialTheme.typography.titleMedium.copy(
          fontFamily = WatchDisplayFont,
          fontSize = m.sp(15f),
        ),
      color = WatchTextPrimary,
    )
  }
}
