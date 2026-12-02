package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.WatchSyncHub

/**
 * Keeps Bluetooth RFCOMM & BLE GATT sync alive when Phone Bridge mode is enabled.
 */
class BluetoothSyncForegroundService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val hub = WatchSyncHub.get(applicationContext)
    hub.bluetoothSyncManager.refreshAndEnsureServers()

    if (!hasRequiredConnectedDevicePermission()) {
      stopSelf()
      return START_NOT_STICKY
    }

    createNotificationChannel()
    val openIntent =
      Intent(this, MainActivity::class.java).apply { this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
    val pendingIntent =
      PendingIntent.getActivity(
        this,
        202,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("Kronos Watch Bluetooth Sync")
        .setContentText("Sinkronisasi notifikasi & musik aktif")
        .setOngoing(true)
        .setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setContentIntent(pendingIntent)
        .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }

    return START_STICKY
  }

  private fun hasRequiredConnectedDevicePermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          "Sinkronisasi Bluetooth Kronos",
          NotificationManager.IMPORTANCE_MIN,
        )
      nm.createNotificationChannel(channel)
    }
  }

  companion object {
    private const val CHANNEL_ID = "kronos_bt_bridge"
    private const val NOTIFICATION_ID = 2002
    private const val ACTION_STOP = "com.example.service.STOP_BT_SYNC"

    fun startIfPermitted(context: Context) {
      val hasBt =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        } else {
          true
        }
      if (!hasBt) return
      val intent = Intent(context, BluetoothSyncForegroundService::class.java)
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      }
    }

    fun stop(context: Context) {
      runCatching {
        context.stopService(Intent(context, BluetoothSyncForegroundService::class.java))
      }
    }
  }
}
