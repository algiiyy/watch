package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.model.WatchPermissionStatus
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchBatteryAmber
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchPurple
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary

fun buildRequiredRuntimePermissions(): Array<String> {
  val list = mutableListOf(Manifest.permission.BODY_SENSORS)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    list.add(Manifest.permission.ACTIVITY_RECOGNITION)
  }
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    list.add(Manifest.permission.BLUETOOTH_CONNECT)
    list.add(Manifest.permission.BLUETOOTH_SCAN)
    list.add(Manifest.permission.BLUETOOTH_ADVERTISE)
  }
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    list.add(Manifest.permission.POST_NOTIFICATIONS)
  }
  return list.toTypedArray()
}

@Composable
fun PermissionsSetupOverlay(
  visible: Boolean,
  status: WatchPermissionStatus,
  powerSaverMode: Boolean,
  onRequestRuntimePermissions: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = visible, onBack = onDismiss)

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 3 },
    exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 3 },
    modifier = modifier.fillMaxSize(),
  ) {
    val m = LocalWatchMetrics.current
    val context = LocalContext.current
    val scroll = rememberScrollState()

    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .background(WatchBlack.copy(alpha = 0.96f))
          .padding(horizontal = m.dp(8f), vertical = m.dp(8f))
          .testTag("permissions_setup_overlay"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = m.dp(4f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            modifier =
              Modifier
                .size(m.dp(24f))
                .clip(CircleShape)
                .background((if (powerSaverMode) PowerSaverGreen else WatchCyan).copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Security,
              contentDescription = null,
              tint = if (powerSaverMode) PowerSaverGreen else WatchCyan,
              modifier = Modifier.size(m.dp(14f)),
            )
          }
          Spacer(modifier = Modifier.width(m.dp(6f)))
          Column {
            Text(
              text = "Izin Jam Pintar",
              style = MaterialTheme.typography.titleMedium.copy(fontSize = m.sp(12.5f)),
              color = WatchTextPrimary,
            )
            Text(
              text = "Agar notif, Bluetooth & sensor aktif",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
              color = WatchTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f).verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(m.dp(5f)),
      ) {
        PermissionRowCard(
          icon = Icons.Filled.NotificationsActive,
          accent = WatchCyan,
          title = "Notifikasi & Pop-up",
          subtitle = "Tampilkan pop-up & baca notifikasi",
          granted = status.notificationAccessEnabled && status.postNotificationsGranted,
          actionText =
            if (!status.notificationAccessEnabled) "Aktifkan Akses"
            else "Izinkan",
          onClick = {
            if (!status.postNotificationsGranted) {
              onRequestRuntimePermissions()
            } else {
              runCatching {
                context.startActivity(
                  Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
              }
            }
          },
          testTag = "permissions_notif_access_btn",
        )

        PermissionRowCard(
          icon = Icons.Filled.Bluetooth,
          accent = WatchCyan,
          title = "Bluetooth Sync",
          subtitle = "Sinkron notif & kontrol Apple Music",
          granted = status.bluetoothGranted,
          actionText = "Izinkan",
          onClick = onRequestRuntimePermissions,
          testTag = "permissions_bt_btn",
        )

        PermissionRowCard(
          icon = Icons.Filled.Favorite,
          accent = Color(0xFFFF2D55),
          title = "Sensor Kesehatan",
          subtitle = "Langkah kaki & detak jantung",
          granted = status.bodySensorsGranted && status.activityRecognitionGranted,
          actionText = "Izinkan",
          onClick = onRequestRuntimePermissions,
          testTag = "permissions_health_btn",
        )

        PermissionRowCard(
          icon = Icons.Filled.DoNotDisturbOn,
          accent = WatchPurple,
          title = "Mode Senyap (DND)",
          subtitle = "Kontrol Jangan Ganggu dari jam",
          granted = status.dndPolicyAccessEnabled,
          actionText = "Buka",
          onClick = {
            runCatching {
              context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              )
            }
          },
          testTag = "permissions_dnd_btn",
        )
      }

      Spacer(modifier = Modifier.height(m.dp(6f)))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(m.dp(6f)),
      ) {
        Box(
          modifier =
            Modifier
              .weight(0.9f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(50))
              .background(WatchSurfaceElevated)
              .clickable(onClick = onDismiss)
              .padding(vertical = m.dp(6f))
              .testTag("permissions_skip_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (status.allEssentialGranted) "Selesai" else "Nanti",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10f)),
            color = WatchTextSecondary,
          )
        }

        Box(
          modifier =
            Modifier
              .weight(1.3f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(50))
              .background(if (powerSaverMode) PowerSaverGreen else WatchCyan)
              .clickable {
                if (!status.allRuntimeGranted) {
                  onRequestRuntimePermissions()
                } else if (!status.notificationAccessEnabled) {
                  runCatching {
                    context.startActivity(
                      Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                  }
                } else {
                  onDismiss()
                }
              }
              .padding(vertical = m.dp(6f))
              .testTag("permissions_request_all_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text =
              when {
                !status.allRuntimeGranted -> "Izinkan Semua"
                !status.notificationAccessEnabled -> "Akses Notif"
                else -> "Siap Dipakai"
              },
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = m.sp(10f),
              ),
            color = WatchBlack,
          )
        }
      }
    }
  }
}

@Composable
private fun PermissionRowCard(
  icon: ImageVector,
  accent: Color,
  title: String,
  subtitle: String,
  granted: Boolean,
  actionText: String,
  onClick: () -> Unit,
  testTag: String,
) {
  val m = LocalWatchMetrics.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(m.dp(14f)))
        .background(WatchSurface)
        .border(
          0.8.dp,
          if (granted) WatchBatteryGreen.copy(alpha = 0.45f) else Color(0x22FFFFFF),
          RoundedCornerShape(m.dp(14f)),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = m.dp(8f), vertical = m.dp(6f))
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (granted) WatchBatteryGreen else accent,
        modifier = Modifier.size(m.dp(16f)),
      )
      Spacer(modifier = Modifier.width(m.dp(6f)))
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.2f)),
          color = WatchTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.2f)),
          color = WatchTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Spacer(modifier = Modifier.width(m.dp(4f)))
    if (granted) {
      Icon(
        imageVector = Icons.Filled.CheckCircle,
        contentDescription = "Aktif",
        tint = WatchBatteryGreen,
        modifier = Modifier.size(m.dp(16f)),
      )
    } else {
      Box(
        modifier =
          Modifier
            .clip(RoundedCornerShape(50))
            .background(WatchBatteryAmber.copy(alpha = 0.22f))
            .padding(horizontal = m.dp(6f), vertical = m.dp(2.5f))
      ) {
        Text(
          text = actionText,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.3f)),
          color = WatchBatteryAmber,
        )
      }
    }
  }
}
