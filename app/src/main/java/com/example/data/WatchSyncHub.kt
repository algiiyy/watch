package com.example.data

import android.content.Context
import android.media.session.MediaSession
import com.example.model.WatchNotification

/**
 * Shared application-scoped hub connecting BluetoothNotificationSyncManager, MusicSyncManager,
 * WatchNotificationListenerService, and ViewModel so phone-watch notification & music sync
 * continue working reliably even when MainActivity is in the background.
 */
class WatchSyncHub private constructor(context: Context) {

  private val appContext = context.applicationContext
  val musicSyncManager = MusicSyncManager(appContext)
  val bluetoothSyncManager = BluetoothNotificationSyncManager(appContext)

  init {
    musicSyncManager.onSendBridgeMediaCommand = { cmd ->
      bluetoothSyncManager.sendMediaCommandToPhone(cmd)
    }
    musicSyncManager.onLocalMediaStateChanged = { state ->
      if (bluetoothSyncManager.phoneBridgeMode) {
        bluetoothSyncManager.forwardMediaStateToWatch(state)
      }
    }

    bluetoothSyncManager.onBridgeConnectionChanged = { connected ->
      musicSyncManager.setBridgeConnected(connected)
      if (connected && bluetoothSyncManager.phoneBridgeMode) {
        musicSyncManager.refreshMediaSessions()
        bluetoothSyncManager.forwardMediaStateToWatch(musicSyncManager.state.value)
      }
    }
    bluetoothSyncManager.onBridgeMediaStateReceived = { title, artist, app, isPlaying, vol ->
      musicSyncManager.applyBridgeMediaState(title, artist, app, isPlaying, vol)
    }
    bluetoothSyncManager.onBridgeMediaCommandReceived = { cmd ->
      musicSyncManager.executeIncomingRemoteMediaCommand(cmd)
    }
  }

  fun onSystemNotificationPosted(notification: WatchNotification) {
    if (bluetoothSyncManager.phoneBridgeMode) {
      bluetoothSyncManager.forwardNotificationToPairedWatch(notification)
    }
  }

  fun onMediaTokenUpdated(token: MediaSession.Token?) {
    musicSyncManager.onMediaTokenFromNotification(token)
  }

  companion object {
    @Volatile private var instance: WatchSyncHub? = null

    fun get(context: Context): WatchSyncHub {
      return instance
        ?: synchronized(this) {
          instance ?: WatchSyncHub(context.applicationContext).also { instance = it }
        }
    }
  }
}
