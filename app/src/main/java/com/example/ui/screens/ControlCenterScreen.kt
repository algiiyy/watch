package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.SystemControlState
import com.example.model.WatchDestination
import com.example.ui.components.WatchHeaderBar
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchBatteryAmber
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBatteryRed
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchBlue
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchPurple
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary

@Composable
fun ControlCenterScreen(
  nowMillis: Long,
  systemControl: SystemControlState,
  powerSaverMode: Boolean,
  onTogglePowerSaver: () -> Unit,
  onToggleFlashlight: () -> Unit,
  onToggleDnd: () -> Boolean,
  onBrightnessChange: (Float) -> Unit,
  onLockWatch: () -> Unit,
  onNavigate: (WatchDestination) -> Unit,
  onRefreshSystemState: () -> Unit,
  onOpenChargingPopup: () -> Unit = {},
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  val context = LocalContext.current
  val scrollState = rememberScrollState()

  val batteryColor =
    when {
      powerSaverMode -> PowerSaverGreen
      systemControl.batteryPercent <= 20 -> WatchBatteryRed
      systemControl.batteryPercent <= 45 -> WatchBatteryAmber
      else -> WatchBatteryGreen
    }

  Column(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    WatchHeaderBar(
      title = "Kontrol",
      nowMillis = nowMillis,
      onBack = onBack,
      backTestTag = "control_back_button",
    )

    Column(
      modifier =
        Modifier
          .weight(1f)
          .verticalScroll(scrollState)
          .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
      verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
    ) {
      // Top Battery & Power Saver Hero Pill
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(16f)))
            .background(WatchSurface)
            .border(
              1.dp,
              if (powerSaverMode) PowerSaverGreen.copy(alpha = 0.55f) else Color(0x1EFFFFFF),
              RoundedCornerShape(m.dp(16f)),
            )
            .clickable(onClick = onTogglePowerSaver)
            .padding(horizontal = m.dp(10f), vertical = m.dp(7f))
            .testTag("control_battery_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector =
              if (systemControl.isCharging) Icons.Filled.BatteryChargingFull
              else Icons.Filled.BatterySaver,
            contentDescription = "Status Baterai",
            tint = batteryColor,
            modifier = Modifier.size(m.dp(18f)),
          )
          Spacer(modifier = Modifier.width(m.dp(6f)))
          Column {
            Text(
              text = "${systemControl.batteryPercent}%",
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontFamily = WatchDisplayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = m.sp(15f),
                ),
              color = batteryColor,
            )
            Text(
              text =
                if (powerSaverMode) "Hemat Baterai Aktif"
                else if (systemControl.isCharging) "Sedang Mengisi"
                else "Ketuk untuk Hemat",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
              color = WatchTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(
                if (powerSaverMode) PowerSaverGreen.copy(alpha = 0.22f)
                else WatchSurfaceElevated
              )
              .padding(horizontal = m.dp(8f), vertical = m.dp(3f)),
        ) {
          Text(
            text = if (powerSaverMode) "ON" else "OFF",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
            color = if (powerSaverMode) PowerSaverGreen else WatchTextSecondary,
          )
        }
      }

      if (systemControl.isCharging) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(50))
              .background(WatchBatteryGreen.copy(alpha = 0.16f))
              .border(1.dp, WatchBatteryGreen.copy(alpha = 0.45f), RoundedCornerShape(50))
              .clickable(onClick = onOpenChargingPopup)
              .padding(horizontal = m.dp(10f), vertical = m.dp(5f))
              .testTag("control_charging_popup_btn"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.BatteryChargingFull,
            contentDescription = "Tampilkan Pop-up Charging",
            tint = WatchBatteryGreen,
            modifier = Modifier.size(m.dp(13f)),
          )
          Spacer(modifier = Modifier.width(m.dp(5f)))
          Text(
            text = "Tampilkan Layar Charging",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
            color = WatchBatteryGreen,
          )
        }
      }

      // 2-column watchOS Control Center tiles
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(m.dp(6f)),
      ) {
        ControlCenterPillTile(
          icon = Icons.Filled.Wifi,
          label = "Wi-Fi",
          isActive = systemControl.isWifiConnected,
          activeColor = WatchBlue,
          powerSaverMode = powerSaverMode,
          onClick = {
            val intent =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
              } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
              }
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            onRefreshSystemState()
          },
          testTag = "control_wifi",
          modifier = Modifier.weight(1f),
        )
        ControlCenterPillTile(
          icon = Icons.Filled.Bluetooth,
          label = "Bluetooth",
          isActive = systemControl.isBluetoothEnabled,
          activeColor = WatchCyan,
          powerSaverMode = powerSaverMode,
          onClick = {
            runCatching {
              context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              )
            }
            onRefreshSystemState()
          },
          testTag = "control_bluetooth",
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(m.dp(6f)),
      ) {
        ControlCenterPillTile(
          icon = Icons.Filled.BatterySaver,
          label = "Hemat Daya",
          isActive = powerSaverMode,
          activeColor = PowerSaverGreen,
          powerSaverMode = powerSaverMode,
          onClick = onTogglePowerSaver,
          testTag = "control_power_saver",
          modifier = Modifier.weight(1f),
        )
        ControlCenterPillTile(
          icon = Icons.Filled.DoNotDisturbOn,
          label = "Senyap",
          isActive = systemControl.isDndEnabled,
          activeColor = WatchPurple,
          powerSaverMode = powerSaverMode,
          onClick = {
            if (!onToggleDnd()) {
              runCatching {
                context.startActivity(
                  Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
              }
            }
          },
          testTag = "control_dnd",
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(m.dp(6f)),
      ) {
        ControlCenterPillTile(
          icon = Icons.Filled.FlashlightOn,
          label = "Senter",
          isActive = systemControl.isFlashlightOn,
          activeColor = WatchTextPrimary,
          powerSaverMode = powerSaverMode,
          onClick = onToggleFlashlight,
          testTag = "control_flashlight",
          modifier = Modifier.weight(1f),
        )
        ControlCenterPillTile(
          icon = Icons.Filled.Lock,
          label = "Kunci",
          isActive = false,
          activeColor = WatchBatteryAmber,
          powerSaverMode = powerSaverMode,
          onClick = onLockWatch,
          testTag = "control_lock",
          modifier = Modifier.weight(1f),
        )
      }

      // Brightness Slider Pill
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .padding(horizontal = m.dp(10f), vertical = m.dp(5f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.BrightnessHigh,
              contentDescription = "Kecerahan",
              tint = WatchBatteryAmber,
              modifier = Modifier.size(m.dp(13f)),
            )
            Spacer(modifier = Modifier.width(m.dp(4f)))
            Text(
              text = "Kecerahan",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
              color = WatchTextSecondary,
            )
          }
          Text(
            text = "${(systemControl.screenBrightness * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
            color = WatchTextPrimary,
          )
        }
        Slider(
          value = systemControl.screenBrightness,
          onValueChange = onBrightnessChange,
          valueRange = 0.1f..1f,
          colors =
            SliderDefaults.colors(
              thumbColor = MaterialTheme.colorScheme.primary,
              activeTrackColor = MaterialTheme.colorScheme.primary,
              inactiveTrackColor = WatchSurfaceElevated,
            ),
          modifier = Modifier.height(m.dp(24f)).testTag("control_brightness_slider"),
        )
      }

      // Quick Settings row
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .clickable { onNavigate(WatchDestination.SETTINGS) }
            .padding(horizontal = m.dp(10f), vertical = m.dp(8f))
            .testTag("control_open_settings"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Settings,
          contentDescription = "Pengaturan Jam",
          tint = WatchTextSecondary,
          modifier = Modifier.size(m.dp(14f)),
        )
        Spacer(modifier = Modifier.width(m.dp(6f)))
        Text(
          text = "Pengaturan Jam",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
          color = WatchTextPrimary,
        )
      }
    }
  }
}

@Composable
private fun ControlCenterPillTile(
  icon: ImageVector,
  label: String,
  isActive: Boolean,
  activeColor: Color,
  powerSaverMode: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current
  val resolvedActive = if (powerSaverMode) PowerSaverGreen else activeColor
  val bg = if (isActive) resolvedActive.copy(alpha = 0.88f) else WatchSurfaceElevated
  val fg =
    if (isActive && (resolvedActive == WatchTextPrimary || resolvedActive == PowerSaverGreen))
      WatchBlack
    else if (isActive) Color.White
    else WatchTextPrimary

  Column(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(m.dp(16f)))
        .background(bg)
        .clickable(onClick = onClick)
        .padding(vertical = m.dp(8f), horizontal = m.dp(6f))
        .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = fg,
      modifier = Modifier.size(m.dp(18f)),
    )
    Spacer(modifier = Modifier.height(m.dp(3f)))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
      color = fg,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
