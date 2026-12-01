package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.WatchNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class WatchNotificationListenerService : NotificationListenerService() {

  override fun onListenerConnected() {
    super.onListenerConnected()
    instance = this
    refreshActiveNotifications()
  }

  override fun onListenerDisconnected() {
    super.onListenerDisconnected()
    if (instance === this) {
      instance = null
    }
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    super.onNotificationPosted(sbn)
    refreshActiveNotifications()
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    super.onNotificationRemoved(sbn)
    refreshActiveNotifications()
  }

  private fun refreshActiveNotifications() {
    val active = runCatching { activeNotifications }.getOrNull() ?: return
    val pm = applicationContext.packageManager
    val mapped =
      active
        .asSequence()
        .filter { sbn ->
          val flags = sbn.notification.flags
          (flags and Notification.FLAG_GROUP_SUMMARY) == 0
        }
        .map { sbn ->
          val extras = sbn.notification.extras
          val title =
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
          val text =
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
              ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
          val appInfo =
            runCatching { pm.getApplicationInfo(sbn.packageName, 0) }.getOrNull()
          val appName =
            appInfo?.let { pm.getApplicationLabel(it).toString() } ?: sbn.packageName
          val icon = runCatching { pm.getApplicationIcon(sbn.packageName) }.getOrNull()
          WatchNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = title.ifBlank { appName },
            text = text.ifBlank { "Ketuk untuk membuka" },
            timestampMillis = sbn.postTime,
            isClearable = sbn.isClearable,
            contentIntent = sbn.notification.contentIntent,
            appIcon = icon,
          )
        }
        .sortedByDescending { it.timestampMillis }
        .toList()

    _notifications.value = mapped
  }

  companion object {
    private const val CHANNEL_ID = "kronos_watch_alerts"
    private var instance: WatchNotificationListenerService? = null

    private val _notifications = MutableStateFlow<List<WatchNotification>>(emptyList())
    val notifications: StateFlow<List<WatchNotification>> = _notifications.asStateFlow()

    fun isNotificationAccessEnabled(context: Context): Boolean {
      return NotificationManagerCompat.getEnabledListenerPackages(context)
        .contains(context.packageName)
    }

    fun dismissNotification(key: String) {
      val service = instance
      if (service != null) {
        runCatching { service.cancelNotification(key) }
      }
      _notifications.value = _notifications.value.filterNot { it.key == key }
    }

    fun clearAllClearable() {
      val service = instance
      if (service != null) {
        _notifications.value
          .filter { it.isClearable }
          .forEach { runCatching { service.cancelNotification(it.key) } }
      } else {
        _notifications.value = emptyList()
      }
    }

    fun postWatchTestNotification(context: Context): Boolean {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted =
          ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return false
      }
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            "Notifikasi Kronos Watch",
            NotificationManager.IMPORTANCE_DEFAULT,
          )
        nm.createNotificationChannel(channel)
      }
      val openIntent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
      val pendingIntent =
        PendingIntent.getActivity(
          context,
          101,
          openIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      val notif =
        NotificationCompat.Builder(context, CHANNEL_ID)
          .setSmallIcon(R.mipmap.ic_launcher)
          .setContentTitle("Kronos Watch")
          .setContentText("Notifikasi responsif aktif dan siap digunakan.")
          .setPriority(NotificationCompat.PRIORITY_DEFAULT)
          .setAutoCancel(true)
          .setContentIntent(pendingIntent)
          .build()
      nm.notify(1001, notif)
      return true
    }
  }
}
