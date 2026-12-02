package com.example.model

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable

enum class WatchDestination {
  LOCK_SCREEN,
  HOME,
  APP_LAUNCHER,
  NOTIFICATIONS,
  CONTROL_CENTER,
  HEALTH,
  SETTINGS,
  TIMER,
  FLASHLIGHT,
  WALLPAPER_COMPANION,
}

enum class WatchFaceStyle(val labelId: String, val subtitle: String) {
  MODULAR_ULTRA("Modular Ultra", "Digital + Cincin Aktivitas"),
  SOLARIS_DIAL("Solaris", "Dial Kosmik & Detik Halus"),
  CHRONO_KLASIK("Chrono Klasik", "Analog Presisi & Sub-dial"),
  MINIMAL_BOLD("Minimalis", "Angka Besar OLED"),
  CUSTOM_WALLPAPER("Wallpaper Custom", "Foto dari HP / Galeri"),
}

enum class AppDrawerStyle(val displayName: String) {
  HONEYCOMB_GRID("Honeycomb"),
  WATCH_LIST("Daftar"),
}

data class WatchAppItem(
  val id: String,
  val label: String,
  val packageName: String? = null,
  val activityName: String? = null,
  val iconDrawable: Drawable? = null,
  val builtInDestination: WatchDestination? = null,
  val accentColorHex: Long = 0xFF00D4FF,
)

data class WatchNotification(
  val key: String,
  val packageName: String,
  val appName: String,
  val title: String,
  val text: String,
  val timestampMillis: Long,
  val isClearable: Boolean,
  val contentIntent: PendingIntent? = null,
  val appIcon: Drawable? = null,
  val avatarBitmap: Bitmap? = null,
  val isFromBluetooth: Boolean = false,
)

data class HealthSnapshot(
  val stepsToday: Int = 0,
  val stepGoal: Int = 6000,
  val stepSensorAvailable: Boolean = false,
  val stepPermissionGranted: Boolean = false,
  val heartRateBpm: Int = 0,
  val lastHeartMeasureMillis: Long = 0L,
  val isMeasuringHeart: Boolean = false,
  val heartSensorAvailable: Boolean = false,
  val heartPermissionGranted: Boolean = false,
  val heartHistory: List<Int> = emptyList(),
  val heartStatusMessage: String? = null,
) {
  val stepProgress: Float
    get() = if (stepGoal <= 0) 0f else (stepsToday.toFloat() / stepGoal.toFloat()).coerceIn(0f, 1.25f)

  val distanceKm: Float
    get() = stepsToday * 0.00074f

  val caloriesKcal: Int
    get() = (stepsToday * 0.042f).toInt()
}

data class SystemControlState(
  val batteryPercent: Int = 85,
  val isCharging: Boolean = false,
  val chargingSourceLabel: String = "",
  val isWifiConnected: Boolean = false,
  val isBluetoothEnabled: Boolean = false,
  val isDndEnabled: Boolean = false,
  val isFlashlightOn: Boolean = false,
  val isSystemPowerSave: Boolean = false,
  val screenBrightness: Float = 0.75f,
)

data class MusicSyncState(
  val isBluetoothEnabled: Boolean = false,
  val hasBluetoothPermission: Boolean = true,
  val hasNotificationAccess: Boolean = false,
  val connectedDeviceName: String = "",
  val hasPairedDevices: Boolean = false,
  val isHidSupported: Boolean = false,
  val isHidConnected: Boolean = false,
  val isAmsConnected: Boolean = false,
  val isBridgeMusicConnected: Boolean = false,
  val hasActiveSession: Boolean = false,
  val syncModeLabel: String = "",
  val trackTitle: String = "",
  val artistName: String = "",
  val sourceAppName: String = "",
  val isPlaying: Boolean = false,
  val albumArt: Bitmap? = null,
  val volumePercent: Int = 60,
)

data class WatchPermissionStatus(
  val postNotificationsGranted: Boolean = false,
  val bluetoothGranted: Boolean = false,
  val bodySensorsGranted: Boolean = false,
  val activityRecognitionGranted: Boolean = false,
  val notificationAccessEnabled: Boolean = false,
  val dndPolicyAccessEnabled: Boolean = false,
) {
  val allRuntimeGranted: Boolean
    get() =
      postNotificationsGranted &&
        bluetoothGranted &&
        bodySensorsGranted &&
        activityRecognitionGranted

  val allEssentialGranted: Boolean
    get() = allRuntimeGranted && notificationAccessEnabled
}

data class BluetoothNotifSyncState(
  val isBluetoothEnabled: Boolean = false,
  val hasBluetoothPermission: Boolean = false,
  val isListeningRfcomm: Boolean = false,
  val isGattServerRunning: Boolean = false,
  val isAncsConnected: Boolean = false,
  val isBridgeSocketConnected: Boolean = false,
  val connectedPhoneName: String = "",
  val syncedCount: Int = 0,
  val statusLabel: String = "Siap menerima via Bluetooth",
)
