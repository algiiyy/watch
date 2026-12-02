package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.session.MediaSession
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.WatchSyncHub
import com.example.model.WatchNotification
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class WatchNotificationListenerService : NotificationListenerService() {

  override fun onListenerConnected() {
    super.onListenerConnected()
    instance = this
    refreshActiveNotifications(emitPopups = false)
  }

  override fun onListenerDisconnected() {
    super.onListenerDisconnected()
    if (instance === this) {
      instance = null
    }
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    super.onNotificationPosted(sbn)
    refreshActiveNotifications(emitPopups = false)
    if (sbn != null) {
      val flags = sbn.notification.flags
      val isSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
      val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
      val isOwnOngoing = sbn.packageName == applicationContext.packageName && isOngoing
      if (!isSummary && !isOngoing && !isOwnOngoing) {
        val mapped = mapStatusBarNotification(sbn)
        val signature = "${sbn.postTime}|${mapped.title}|${mapped.text}"
        val prevSig = seenNotificationSignatures[sbn.key]
        if (prevSig != signature) {
          seenNotificationSignatures[sbn.key] = signature
          _incomingNotifications.tryEmit(mapped)
          runCatching { WatchSyncHub.get(applicationContext).onSystemNotificationPosted(mapped) }
        }
      }
    }
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    super.onNotificationRemoved(sbn)
    sbn?.key?.let { seenNotificationSignatures.remove(it) }
    refreshActiveNotifications(emitPopups = false)
  }

  private fun refreshActiveNotifications(emitPopups: Boolean) {
    val active = runCatching { activeNotifications }.getOrNull() ?: return
    val mapped =
      active
        .asSequence()
        .filter { sbn ->
          val flags = sbn.notification.flags
          val isSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
          val isOwnOngoing =
            sbn.packageName == applicationContext.packageName &&
              (flags and Notification.FLAG_ONGOING_EVENT) != 0
          !isSummary && !isOwnOngoing
        }
        .map { sbn ->
          val item = mapStatusBarNotification(sbn)
          if (!emitPopups) {
            seenNotificationSignatures.putIfAbsent(sbn.key, "${sbn.postTime}|${item.title}|${item.text}")
          }
          item
        }
        .sortedByDescending { it.timestampMillis }
        .toList()

    _notifications.value = mapped

    val mediaToken =
      active.firstNotNullOfOrNull { sbn ->
        val extras = sbn.notification.extras ?: return@firstNotNullOfOrNull null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
          @Suppress("DEPRECATION")
          extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
        }
      }
    _activeMediaToken.value = mediaToken
    runCatching { WatchSyncHub.get(applicationContext).onMediaTokenUpdated(mediaToken) }
  }

  private fun mapStatusBarNotification(sbn: StatusBarNotification): WatchNotification {
    val pm = applicationContext.packageManager
    val extras = sbn.notification.extras ?: Bundle.EMPTY

    // Support WhatsApp / Telegram / Instagram MessagingStyle notifications
    var title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    var text =
      extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

    @Suppress("DEPRECATION")
    val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
    if (!messages.isNullOrEmpty()) {
      val lastBundle = messages.lastOrNull() as? Bundle
      val msgText = lastBundle?.getCharSequence("text")?.toString()?.trim().orEmpty()
      val msgSender = lastBundle?.getCharSequence("sender")?.toString()?.trim().orEmpty()
      if (msgText.isNotBlank()) {
        text = msgText
      }
      if (msgSender.isNotBlank() && (title.isBlank() || title.contains("pesan", ignoreCase = true))) {
        title = msgSender
      }
    }

    if (text.isBlank()) {
      val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
      val lastLine = lines?.lastOrNull()?.toString()?.trim().orEmpty()
      if (lastLine.isNotBlank()) {
        text = lastLine
      }
    }

    val appInfo = runCatching { pm.getApplicationInfo(sbn.packageName, 0) }.getOrNull()
    val appName = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: sbn.packageName
    val icon = runCatching { pm.getApplicationIcon(sbn.packageName) }.getOrNull()
    val avatar = extractAvatarBitmap(sbn.notification)

    return WatchNotification(
      key = sbn.key,
      packageName = sbn.packageName,
      appName = appName,
      title = title.ifBlank { appName },
      text = text.ifBlank { "Ketuk untuk membuka" },
      timestampMillis = sbn.postTime,
      isClearable = sbn.isClearable,
      contentIntent = sbn.notification.contentIntent,
      appIcon = icon,
      avatarBitmap = avatar,
      isFromBluetooth = false,
    )
  }

  private fun extractAvatarBitmap(notification: Notification): Bitmap? {
    val largeIconBitmap =
      runCatching {
          val icon = notification.getLargeIcon()
          if (icon != null) {
            drawableToBitmap(icon.loadDrawable(applicationContext))
          } else {
            @Suppress("DEPRECATION")
            notification.extras?.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
          }
        }
        .getOrNull()
    return largeIconBitmap?.let { bmp ->
      runCatching { Bitmap.createScaledBitmap(bmp, 96, 96, true) }.getOrNull()
    }
  }

  private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
    if (drawable == null) return null
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
      return drawable.bitmap
    }
    val w = drawable.intrinsicWidth.coerceIn(48, 128)
    val h = drawable.intrinsicHeight.coerceIn(48, 128)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
  }

  companion object {
    private const val CHANNEL_ID = "kronos_watch_alerts"
    private var instance: WatchNotificationListenerService? = null
    private val seenNotificationSignatures = ConcurrentHashMap<String, String>()

    private val _notifications = MutableStateFlow<List<WatchNotification>>(emptyList())
    val notifications: StateFlow<List<WatchNotification>> = _notifications.asStateFlow()

    private val _incomingNotifications = MutableSharedFlow<WatchNotification>(extraBufferCapacity = 24)
    val incomingNotifications: SharedFlow<WatchNotification> = _incomingNotifications.asSharedFlow()

    private val _activeMediaToken = MutableStateFlow<MediaSession.Token?>(null)
    val activeMediaToken: StateFlow<MediaSession.Token?> = _activeMediaToken.asStateFlow()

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
          .setContentTitle("WhatsApp • Fransis")
          .setContentText("Pesan baru masuk dan siap tampil di jam.")
          .setPriority(NotificationCompat.PRIORITY_DEFAULT)
          .setAutoCancel(true)
          .setContentIntent(pendingIntent)
          .build()
      nm.notify(1001, notif)
      return true
    }
  }
}
