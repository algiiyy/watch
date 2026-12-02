package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Bluetooth
import com.example.model.BluetoothNotifSyncState
import com.example.model.WatchNotification
import com.example.ui.components.DrawableAppIcon
import com.example.ui.components.WatchHeaderBar
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun NotificationsScreen(
  nowMillis: Long,
  notifications: List<WatchNotification>,
  notificationAccessEnabled: Boolean,
  bluetoothNotifSync: BluetoothNotifSyncState = BluetoothNotifSyncState(),
  onDismissNotification: (String) -> Unit,
  onClearAll: () -> Unit,
  onSendTestNotification: () -> Boolean,
  onRefreshAccess: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  val context = LocalContext.current

  val postNotifLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        onSendTestNotification()
      }
    }

  Column(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    WatchHeaderBar(
      title = "Notifikasi",
      nowMillis = nowMillis,
      onBack = onBack,
      backTestTag = "notifications_back_button",
    )

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("notifications_list"),
      contentPadding = PaddingValues(horizontal = m.dp(8f), vertical = m.dp(4f)),
      verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
    ) {
      item(key = "bt_sync_status_pill") {
        val btActive = bluetoothNotifSync.isListeningRfcomm || bluetoothNotifSync.isAncsConnected
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(50))
              .background(WatchSurface)
              .border(
                0.8.dp,
                if (btActive) WatchBatteryGreen.copy(alpha = 0.4f) else Color(0x22FFFFFF),
                RoundedCornerShape(50),
              )
              .padding(horizontal = m.dp(9f), vertical = m.dp(5f))
              .testTag("notifications_bt_sync_status"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Filled.Bluetooth,
              contentDescription = null,
              tint = if (btActive) WatchBatteryGreen else WatchCyan,
              modifier = Modifier.size(m.dp(13f)),
            )
            Spacer(modifier = Modifier.width(m.dp(5f)))
            Text(
              text = bluetoothNotifSync.statusLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
              color = WatchTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (bluetoothNotifSync.syncedCount > 0) {
            Text(
              text = "${bluetoothNotifSync.syncedCount}",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
              color = WatchBatteryGreen,
            )
          }
        }
      }

      if (!notificationAccessEnabled) {
        item(key = "notif_permission_card") {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(m.dp(14f)))
                .background(WatchSurface)
                .border(1.dp, WatchCyan.copy(alpha = 0.45f), RoundedCornerShape(m.dp(14f)))
                .padding(m.dp(9f)),
            verticalArrangement = Arrangement.spacedBy(m.dp(5f)),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = WatchCyan,
                modifier = Modifier.size(m.dp(15f)),
              )
              Spacer(modifier = Modifier.width(m.dp(5f)))
              Text(
                text = "Akses Notifikasi",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = m.sp(12f)),
                color = WatchTextPrimary,
              )
            }
            Text(
              text = "Izinkan Kronos Watch membaca notifikasi sistem agar tampil real-time.",
              style = MaterialTheme.typography.bodyMedium.copy(fontSize = m.sp(10f)),
              color = WatchTextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(m.dp(6f))) {
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable {
                      runCatching {
                        context.startActivity(
                          Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                      }
                      onRefreshAccess()
                    }
                    .padding(vertical = m.dp(6f))
                    .testTag("open_notif_listener_settings"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "Buka Izin",
                  style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
                  color = WatchBlack,
                )
              }
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(WatchSurfaceElevated)
                    .clickable {
                      if (!onSendTestNotification() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                      }
                    }
                    .padding(vertical = m.dp(6f))
                    .testTag("send_test_notification"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "Tes Lokal",
                  style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
                  color = WatchTextPrimary,
                )
              }
            }
          }
        }
      }

      if (notifications.isEmpty()) {
        item(key = "notif_empty") {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(vertical = m.dp(20f), horizontal = m.dp(8f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
          ) {
            Icon(
              imageVector = Icons.Filled.NotificationsNone,
              contentDescription = null,
              tint = WatchTextSecondary,
              modifier = Modifier.size(m.dp(28f)),
            )
            Text(
              text = "Tidak ada notifikasi baru",
              style = MaterialTheme.typography.bodyMedium.copy(fontSize = m.sp(11.5f)),
              color = WatchTextSecondary,
              textAlign = TextAlign.Center,
            )
            if (notificationAccessEnabled) {
              Box(
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(WatchSurfaceElevated)
                    .clickable {
                      if (!onSendTestNotification() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                      }
                    }
                    .padding(horizontal = m.dp(12f), vertical = m.dp(6f))
                    .testTag("empty_test_notif_btn"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "Tes Notifikasi",
                  style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
                  color = WatchCyan,
                )
              }
            }
          }
        }
      } else {
        items(notifications, key = { it.key }) { notif ->
          NotificationWatchCard(
            notification = notif,
            nowMillis = nowMillis,
            onDismiss = { onDismissNotification(notif.key) },
            onClick = {
              runCatching { notif.contentIntent?.send() }
            },
          )
        }

        item(key = "clear_all_btn") {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .background(WatchSurfaceElevated)
                .clickable(onClick = onClearAll)
                .padding(vertical = m.dp(7f))
                .testTag("notifications_clear_all"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Hapus Semua",
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
              color = WatchTextPrimary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun NotificationWatchCard(
  notification: WatchNotification,
  nowMillis: Long,
  onDismiss: () -> Unit,
  onClick: () -> Unit,
) {
  val m = LocalWatchMetrics.current
  var swipeX by remember { mutableFloatStateOf(0f) }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .offset { IntOffset(swipeX.roundToInt(), 0) }
        .clip(RoundedCornerShape(m.dp(14f)))
        .background(WatchSurface)
        .border(0.8.dp, Color(0x20FFFFFF), RoundedCornerShape(m.dp(14f)))
        .pointerInput(notification.key) {
          detectHorizontalDragGestures(
            onDragEnd = {
              if (abs(swipeX) > 75f && notification.isClearable) {
                onDismiss()
              } else {
                swipeX = 0f
              }
            },
            onDragCancel = { swipeX = 0f },
            onHorizontalDrag = { _, dragAmount ->
              if (notification.isClearable) {
                swipeX += dragAmount
              }
            },
          )
        }
        .clickable(onClick = onClick)
        .padding(m.dp(8f))
        .testTag("notif_card_${notification.key}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        DrawableAppIcon(
          drawable = notification.appIcon,
          contentDescription = notification.appName,
          fallbackLetter = notification.appName,
          modifier = Modifier.size(m.dp(16f)).clip(CircleShape),
        )
        Spacer(modifier = Modifier.width(m.dp(5f)))
        Text(
          text =
            if (notification.isFromBluetooth) "${notification.appName} • BT"
            else notification.appName,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = formatRelativeTime(notification.timestampMillis, nowMillis),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
          color = WatchTextSecondary,
        )
        if (notification.isClearable) {
          Spacer(modifier = Modifier.width(m.dp(4f)))
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Hapus notifikasi",
            tint = WatchTextSecondary,
            modifier =
              Modifier
                .size(m.dp(14f))
                .clickable(onClick = onDismiss),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(m.dp(3f)))
    Text(
      text = notification.title,
      style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
      color = WatchTextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = notification.text,
      style = MaterialTheme.typography.bodyMedium.copy(fontSize = m.sp(10f)),
      color = WatchTextSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
