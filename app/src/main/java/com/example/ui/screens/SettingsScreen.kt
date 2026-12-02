package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.WatchPreferences
import com.example.model.AppDrawerStyle
import com.example.model.BluetoothNotifSyncState
import com.example.model.WatchFaceStyle
import com.example.ui.components.WatchHeaderBar
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary

@Composable
fun SettingsScreen(
  nowMillis: Long,
  preferences: WatchPreferences,
  bluetoothNotifSync: BluetoothNotifSyncState = BluetoothNotifSyncState(),
  notificationAccessEnabled: Boolean = false,
  onSelectWatchFace: (WatchFaceStyle) -> Unit,
  onSelectDrawerStyle: (AppDrawerStyle) -> Unit,
  onSetUseWatchStyleIcons: (Boolean) -> Unit,
  onOpenWallpaperCompanion: () -> Unit,
  onOpenPermissionsSetup: () -> Unit = {},
  onSetPhoneBridgeMode: (Boolean) -> Unit = {},
  onSendBridgeTest: () -> Unit = {},
  onTogglePowerSaver: () -> Unit,
  onSetPinLockEnabled: (Boolean) -> Unit,
  onSetPinCode: (String) -> Unit,
  onSetStepGoal: (Int) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  val context = LocalContext.current
  val scrollState = rememberScrollState()

  Column(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    WatchHeaderBar(
      title = "Pengaturan",
      nowMillis = nowMillis,
      onBack = onBack,
      backTestTag = "settings_back_button",
    )

    Column(
      modifier =
        Modifier
          .weight(1f)
          .verticalScroll(scrollState)
          .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
      verticalArrangement = Arrangement.spacedBy(m.dp(7f)),
    ) {
      // Battery Saver toggle card
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .padding(horizontal = m.dp(10f), vertical = m.dp(6f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = Icons.Filled.BatterySaver,
            contentDescription = null,
            tint = PowerSaverGreen,
            modifier = Modifier.size(m.dp(16f)),
          )
          Spacer(modifier = Modifier.width(m.dp(6f)))
          Column {
            Text(
              text = "Hemat Baterai",
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
              color = WatchTextPrimary,
            )
            Text(
              text = "OLED hitam & kurangi animasi",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
              color = WatchTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Switch(
          checked = preferences.powerSaverEnabled,
          onCheckedChange = { onTogglePowerSaver() },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = WatchBlack,
              checkedTrackColor = PowerSaverGreen,
            ),
          modifier = Modifier.testTag("settings_power_saver_switch"),
        )
      }

      // PIN Lock toggle & quick PIN presets
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .padding(horizontal = m.dp(10f), vertical = m.dp(6f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(5f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = null,
              tint = WatchCyan,
              modifier = Modifier.size(m.dp(15f)),
            )
            Spacer(modifier = Modifier.width(m.dp(6f)))
            Column {
              Text(
                text = "Kunci PIN Layar",
                style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
                color = WatchTextPrimary,
              )
              Text(
                text = "PIN aktif: ${preferences.pinCode}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
                color = WatchTextSecondary,
              )
            }
          }
          Switch(
            checked = preferences.pinLockEnabled,
            onCheckedChange = onSetPinLockEnabled,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = WatchBlack,
                checkedTrackColor = WatchCyan,
              ),
            modifier = Modifier.testTag("settings_pin_switch"),
          )
        }
        if (preferences.pinLockEnabled) {
          Row(horizontalArrangement = Arrangement.spacedBy(m.dp(4f))) {
            listOf("1234", "0000", "2580").forEach { pin ->
              val selected = preferences.pinCode == pin
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) WatchCyan.copy(alpha = 0.22f) else WatchSurfaceElevated)
                    .clickable { onSetPinCode(pin) }
                    .padding(vertical = m.dp(4f)),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = pin,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
                  color = if (selected) WatchCyan else WatchTextSecondary,
                )
              }
            }
          }
        }
      }

      // Watch Face selector
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .padding(m.dp(8f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(4f)),
      ) {
        Text(
          text = "Tampilan Jam",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
          color = WatchCyan,
        )
        WatchFaceStyle.entries.forEach { face ->
          val active = preferences.watchFaceStyle == face
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(m.dp(10f)))
                .background(if (active) WatchCyan.copy(alpha = 0.16f) else WatchSurfaceElevated)
                .border(
                  0.8.dp,
                  if (active) WatchCyan else Color.Transparent,
                  RoundedCornerShape(m.dp(10f)),
                )
                .clickable { onSelectWatchFace(face) }
                .padding(horizontal = m.dp(8f), vertical = m.dp(5f)),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = face.labelId,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
              color = WatchTextPrimary,
            )
            if (active) {
              Text(
                text = "Aktif",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
                color = WatchCyan,
              )
            }
          }
        }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(m.dp(10f)))
              .background(WatchCyan.copy(alpha = 0.14f))
              .clickable(onClick = onOpenWallpaperCompanion)
              .padding(horizontal = m.dp(8f), vertical = m.dp(6f))
              .testTag("settings_open_companion_qr_btn"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.QrCode2,
            contentDescription = null,
            tint = WatchCyan,
            modifier = Modifier.size(m.dp(15f)),
          )
          Spacer(modifier = Modifier.width(m.dp(6f)))
          Text(
            text = "Wallpaper & Atur lewat HP (QR)",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10f)),
            color = WatchCyan,
          )
        }
      }

      // App Drawer Layout selector
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .padding(m.dp(8f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(4f)),
      ) {
        Text(
          text = "Gaya Menu Aplikasi",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
          color = WatchTextPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(m.dp(6f))) {
          AppDrawerStyle.entries.forEach { style ->
            val selected = preferences.appDrawerStyle == style
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(50))
                  .background(if (selected) WatchCyan else WatchSurfaceElevated)
                  .clickable { onSelectDrawerStyle(style) }
                  .padding(vertical = m.dp(5f)),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = style.displayName,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
                color = if (selected) WatchBlack else WatchTextPrimary,
              )
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = m.dp(4f)),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Ikon Gaya WatchOS",
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
              color = WatchTextPrimary,
            )
            Text(
              text = "Ikon bulat seragam untuk app populer",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
              color = WatchTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Switch(
            checked = preferences.useWatchStyleIcons,
            onCheckedChange = onSetUseWatchStyleIcons,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = WatchBlack,
                checkedTrackColor = WatchCyan,
              ),
            modifier = Modifier.testTag("settings_watch_icons_switch"),
          )
        }
      }

      // Daily Step Goal selector
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .padding(m.dp(8f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(4f)),
      ) {
        Text(
          text = "Target Langkah Harian",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
          color = WatchTextPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(m.dp(4f))) {
          listOf(4000, 6000, 8000, 10000).forEach { goal ->
            val selected = preferences.stepGoal == goal
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(50))
                  .background(if (selected) PowerSaverGreen else WatchSurfaceElevated)
                  .clickable { onSetStepGoal(goal) }
                  .padding(vertical = m.dp(5f)),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "${goal / 1000}rb",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
                color = if (selected) WatchBlack else WatchTextPrimary,
              )
            }
          }
        }
      }

      // Permissions & Bluetooth Phone Notification Sync card
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurface)
            .padding(m.dp(8f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(m.dp(10f)))
              .background(WatchCyan.copy(alpha = 0.14f))
              .clickable(onClick = onOpenPermissionsSetup)
              .padding(horizontal = m.dp(8f), vertical = m.dp(6f))
              .testTag("settings_open_permissions_btn"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.Security,
            contentDescription = null,
            tint = WatchCyan,
            modifier = Modifier.size(m.dp(15f)),
          )
          Spacer(modifier = Modifier.width(m.dp(6f)))
          Column {
            Text(
              text = "Izin Jam & Notifikasi",
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10f)),
              color = WatchCyan,
            )
            Text(
              text = bluetoothNotifSync.statusLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.2f)),
              color = WatchTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Filled.Bluetooth,
              contentDescription = null,
              tint = WatchCyan,
              modifier = Modifier.size(m.dp(15f)),
            )
            Spacer(modifier = Modifier.width(m.dp(6f)))
            Column {
              Text(
                text = "Mode Bridge HP Android",
                style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10f)),
                color = WatchTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Aktifkan jika app ini dipasang di HP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.2f)),
                color = WatchTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Switch(
            checked = preferences.phoneBridgeModeEnabled,
            onCheckedChange = onSetPhoneBridgeMode,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = WatchBlack,
                checkedTrackColor = WatchCyan,
              ),
            modifier = Modifier.testTag("settings_phone_bridge_switch"),
          )
        }

        if (preferences.phoneBridgeModeEnabled) {
          if (!notificationAccessEnabled) {
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(m.dp(10f)))
                  .background(Color(0x33FF9F0A))
                  .border(0.8.dp, Color(0x88FF9F0A), RoundedCornerShape(m.dp(10f)))
                  .clickable {
                    runCatching {
                      context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                      )
                    }
                  }
                  .padding(horizontal = m.dp(8f), vertical = m.dp(6f))
                  .testTag("settings_bridge_notif_access_btn"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Wajib: Aktifkan Akses Notifikasi HP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
                color = Color(0xFFFFD60A),
              )
            }
          }

          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(m.dp(10f)))
                .background(
                  if (bluetoothNotifSync.isBridgeSocketConnected) PowerSaverGreen.copy(alpha = 0.22f)
                  else WatchSurfaceElevated
                )
                .border(
                  0.8.dp,
                  if (bluetoothNotifSync.isBridgeSocketConnected) PowerSaverGreen else WatchCyan.copy(alpha = 0.5f),
                  RoundedCornerShape(m.dp(10f)),
                )
                .clickable(onClick = onSendBridgeTest)
                .padding(horizontal = m.dp(8f), vertical = m.dp(6f))
                .testTag("settings_bridge_test_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text =
                if (bluetoothNotifSync.isBridgeSocketConnected) "Kirim Tes Notif ke Jam (Aktif)"
                else "Tes Kirim Notif ke Jam via BT",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
              color =
                if (bluetoothNotifSync.isBridgeSocketConnected) PowerSaverGreen
                else WatchCyan,
            )
          }
        }
      }

      // Set as Default Home Launcher
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(m.dp(14f)))
            .background(WatchSurfaceElevated)
            .clickable {
              runCatching {
                context.startActivity(
                  Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
              }
            }
            .padding(horizontal = m.dp(10f), vertical = m.dp(7f))
            .testTag("settings_default_launcher_btn"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Home,
          contentDescription = null,
          tint = WatchCyan,
          modifier = Modifier.size(m.dp(15f)),
        )
        Spacer(modifier = Modifier.width(m.dp(6f)))
        Text(
          text = "Jadikan Launcher Utama",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
          color = WatchTextPrimary,
        )
      }

      // Hardware display spec badge
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(12f)))
            .background(WatchSurface)
            .padding(horizontal = m.dp(10f), vertical = m.dp(6f)),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Watch,
          contentDescription = null,
          tint = WatchTextSecondary,
          modifier = Modifier.size(m.dp(14f)),
        )
        Spacer(modifier = Modifier.width(m.dp(6f)))
        Text(
          text = "Dioptimalkan: 240 × 296 px • 209 DPI",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
          color = WatchTextSecondary,
        )
      }
    }
  }
}
