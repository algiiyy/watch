package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.MusicSyncState
import com.example.service.WatchNotificationListenerService
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Real Bluetooth & MediaSession music sync bridge for smartwatch Control Center:
 * 1. Reads live MediaSession metadata + transport controls (covers Android AVRCP Sink & local players).
 * 2. Connects to Apple Media Service (AMS) over BLE GATT when paired to an iOS/AMS device.
 * 3. Dispatches hardware media key events and STREAM_MUSIC volume via AudioManager as universal fallback.
 */
class MusicSyncManager(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val bluetoothManager =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val mediaSessionManager =
    context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

  private val _state = MutableStateFlow(MusicSyncState())
  val state: StateFlow<MusicSyncState> = _state.asStateFlow()

  private var activeController: MediaController? = null
  private var amsGatt: BluetoothGatt? = null
  private var amsRemoteCommandChar: BluetoothGattCharacteristic? = null
  private var amsEntityUpdateChar: BluetoothGattCharacteristic? = null
  private var connectedAmsAddress: String? = null
  private var amsWriteStep = 0

  private var a2dpProxy: BluetoothProfile? = null
  private var headsetProxy: BluetoothProfile? = null
  private var a2dpSinkProxy: BluetoothProfile? = null

  private val listenerComponent =
    ComponentName(context, WatchNotificationListenerService::class.java)

  private val mediaControllerCallback =
    object : MediaController.Callback() {
      override fun onMetadataChanged(metadata: MediaMetadata?) {
        syncFromActiveController()
      }

      override fun onPlaybackStateChanged(state: PlaybackState?) {
        syncFromActiveController()
      }

      override fun onSessionDestroyed() {
        activeController = null
        refreshMediaSessions()
      }
    }

  private val activeSessionsListener =
    MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
      attachPreferredController(controllers.orEmpty())
    }

  private var sessionListenerRegistered = false

  private val bluetoothReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        when (intent?.action) {
          BluetoothAdapter.ACTION_STATE_CHANGED,
          BluetoothDevice.ACTION_ACL_CONNECTED,
          BluetoothDevice.ACTION_ACL_DISCONNECTED,
          "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED",
          "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED",
          "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED" -> {
            refreshBluetoothConnection()
            refreshMediaSessions()
          }
          "android.media.VOLUME_CHANGED_ACTION" -> updateVolumePercent()
        }
      }
    }

  init {
    registerReceivers()
    initBluetoothProfileProxies()
    refreshAll()
  }

  fun hasBluetoothConnectPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun refreshAll() {
    updateVolumePercent()
    refreshBluetoothConnection()
    refreshMediaSessions()
  }

  private fun registerReceivers() {
    val filter =
      IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
        addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
        addAction("android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED")
        addAction("android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED")
        addAction("android.media.VOLUME_CHANGED_ACTION")
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    } else {
      context.registerReceiver(bluetoothReceiver, filter)
    }
  }

  private fun initBluetoothProfileProxies() {
    val adapter = bluetoothManager?.adapter ?: return
    val serviceListener =
      object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
          when (profile) {
            BluetoothProfile.A2DP -> a2dpProxy = proxy
            BluetoothProfile.HEADSET -> headsetProxy = proxy
            PROFILE_A2DP_SINK -> a2dpSinkProxy = proxy
          }
          refreshBluetoothConnection()
        }

        override fun onServiceDisconnected(profile: Int) {
          when (profile) {
            BluetoothProfile.A2DP -> a2dpProxy = null
            BluetoothProfile.HEADSET -> headsetProxy = null
            PROFILE_A2DP_SINK -> a2dpSinkProxy = null
          }
          refreshBluetoothConnection()
        }
      }
    runCatching { adapter.getProfileProxy(context, serviceListener, BluetoothProfile.A2DP) }
    runCatching { adapter.getProfileProxy(context, serviceListener, BluetoothProfile.HEADSET) }
    runCatching { adapter.getProfileProxy(context, serviceListener, PROFILE_A2DP_SINK) }
  }

  @SuppressLint("MissingPermission")
  fun refreshBluetoothConnection() {
    val hasPerm = hasBluetoothConnectPermission()
    val adapter = bluetoothManager?.adapter
    val btEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    if (!btEnabled || !hasPerm) {
      disconnectAmsGatt()
      _state.update {
        it.copy(
          isBluetoothEnabled = btEnabled,
          hasBluetoothPermission = hasPerm,
          connectedDeviceName = "",
          isAmsConnected = false,
        )
      }
      return
    }

    val connectedDevices = mutableListOf<BluetoothDevice>()

    runCatching {
      bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT)?.let { connectedDevices.addAll(it) }
    }
    runCatching { a2dpSinkProxy?.connectedDevices?.let { connectedDevices.addAll(it) } }
    runCatching { a2dpProxy?.connectedDevices?.let { connectedDevices.addAll(it) } }
    runCatching { headsetProxy?.connectedDevices?.let { connectedDevices.addAll(it) } }

    runCatching {
      adapter?.bondedDevices?.forEach { device ->
        val isAclConnected =
          runCatching {
              val method = BluetoothDevice::class.java.getMethod("isConnected")
              method.invoke(device) as? Boolean == true
            }
            .getOrDefault(false)
        if (isAclConnected) {
          connectedDevices.add(device)
        }
      }
    }

    val uniqueConnected = connectedDevices.distinctBy { it.address }
    val primaryDevice = uniqueConnected.firstOrNull()
    val deviceName =
      primaryDevice?.let { runCatching { it.name }.getOrNull()?.takeIf { n -> n.isNotBlank() } ?: "Perangkat Bluetooth" }
        .orEmpty()

    _state.update {
      it.copy(
        isBluetoothEnabled = true,
        hasBluetoothPermission = true,
        connectedDeviceName = deviceName,
      )
    }

    if (primaryDevice != null && connectedAmsAddress != primaryDevice.address) {
      connectAmsIfSupported(primaryDevice)
    } else if (primaryDevice == null) {
      disconnectAmsGatt()
    }
  }

  @SuppressLint("MissingPermission")
  private fun connectAmsIfSupported(device: BluetoothDevice) {
    if (!hasBluetoothConnectPermission()) return
    val type = runCatching { device.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)
    if (type == BluetoothDevice.DEVICE_TYPE_CLASSIC) return

    disconnectAmsGatt()
    connectedAmsAddress = device.address
    runCatching {
      amsGatt =
        device.connectGatt(
          context,
          false,
          amsGattCallback,
          BluetoothDevice.TRANSPORT_LE,
        )
    }
  }

  @SuppressLint("MissingPermission")
  private fun disconnectAmsGatt() {
    connectedAmsAddress = null
    amsRemoteCommandChar = null
    amsEntityUpdateChar = null
    runCatching {
      amsGatt?.disconnect()
      amsGatt?.close()
    }
    amsGatt = null
    _state.update { it.copy(isAmsConnected = false) }
  }

  private val amsGattCallback =
    object : BluetoothGattCallback() {
      @SuppressLint("MissingPermission")
      override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (newState == BluetoothProfile.STATE_CONNECTED && hasBluetoothConnectPermission()) {
          runCatching { gatt.discoverServices() }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
          disconnectAmsGatt()
        }
      }

      @SuppressLint("MissingPermission")
      override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (status != BluetoothGatt.GATT_SUCCESS || !hasBluetoothConnectPermission()) return
        val amsService = gatt.getService(AMS_SERVICE_UUID) ?: return
        amsRemoteCommandChar = amsService.getCharacteristic(AMS_REMOTE_COMMAND_UUID)
        val entityUpdate = amsService.getCharacteristic(AMS_ENTITY_UPDATE_UUID)
        amsEntityUpdateChar = entityUpdate
        _state.update { it.copy(isAmsConnected = true, hasActiveSession = true) }

        if (entityUpdate != null) {
          runCatching {
            gatt.setCharacteristicNotification(entityUpdate, true)
            val cccd = entityUpdate.getDescriptor(CCCD_UUID)
            if (cccd != null) {
              amsWriteStep = 0
              @Suppress("DEPRECATION")
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
              } else {
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                gatt.writeDescriptor(cccd)
              }
            }
          }
        }
      }

      @SuppressLint("MissingPermission")
      override fun onDescriptorWrite(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int,
      ) {
        if (status != BluetoothGatt.GATT_SUCCESS || !hasBluetoothConnectPermission()) return
        subscribeNextAmsEntity(gatt)
      }

      @SuppressLint("MissingPermission")
      override fun onCharacteristicWrite(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int,
      ) {
        if (characteristic.uuid == AMS_ENTITY_UPDATE_UUID && amsWriteStep < 2) {
          subscribeNextAmsEntity(gatt)
        }
      }

      @Suppress("DEPRECATION")
      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
      ) {
        handleAmsEntityUpdate(characteristic.value ?: return)
      }

      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
      ) {
        handleAmsEntityUpdate(value)
      }
    }

  @SuppressLint("MissingPermission")
  private fun subscribeNextAmsEntity(gatt: BluetoothGatt) {
    val char = amsEntityUpdateChar ?: return
    val payload =
      when (amsWriteStep++) {
        // Track entity (2): artist (0), album (1), title (2), duration (3)
        0 -> byteArrayOf(0x02, 0x00, 0x02)
        // Player entity (0): name (0), playback info (1)
        1 -> byteArrayOf(0x00, 0x00, 0x01)
        else -> return
      }
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        gatt.writeCharacteristic(char, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
      } else {
        @Suppress("DEPRECATION")
        char.value = payload
        @Suppress("DEPRECATION")
        gatt.writeCharacteristic(char)
      }
    }
  }

  private fun handleAmsEntityUpdate(data: ByteArray) {
    if (data.size < 3) return
    val entityId = data[0].toInt() and 0xFF
    val attrId = data[1].toInt() and 0xFF
    val valueStr = String(data, 3, data.size - 3, Charsets.UTF_8).trim()
    when (entityId) {
      0 -> {
        if (attrId == 0 && valueStr.isNotBlank()) {
          _state.update { it.copy(sourceAppName = valueStr, hasActiveSession = true) }
        } else if (attrId == 1 && valueStr.isNotEmpty()) {
          // Format: PlaybackState,PlaybackRate,ElapsedTime
          val playing = valueStr.startsWith("1")
          _state.update { it.copy(isPlaying = playing, hasActiveSession = true) }
        }
      }
      2 -> {
        when (attrId) {
          0 -> _state.update { it.copy(artistName = valueStr, hasActiveSession = true) }
          2 -> _state.update { it.copy(trackTitle = valueStr, hasActiveSession = true) }
        }
      }
    }
  }

  fun refreshMediaSessions() {
    val notifEnabled = WatchNotificationListenerService.isNotificationAccessEnabled(context)
    _state.update { it.copy(hasNotificationAccess = notifEnabled) }

    val msm = mediaSessionManager
    if (!notifEnabled || msm == null) {
      return
    }

    if (!sessionListenerRegistered) {
      runCatching {
        msm.addOnActiveSessionsChangedListener(
          activeSessionsListener,
          listenerComponent,
        )
        sessionListenerRegistered = true
      }
    }

    val controllers =
      runCatching { msm.getActiveSessions(listenerComponent) }.getOrNull().orEmpty()
    attachPreferredController(controllers)
  }

  private fun attachPreferredController(controllers: List<MediaController>) {
    val preferred =
      controllers.firstOrNull { ctrl ->
        val state = ctrl.playbackState?.state
        state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
      } ?: controllers.firstOrNull()

    if (activeController?.sessionToken != preferred?.sessionToken) {
      runCatching { activeController?.unregisterCallback(mediaControllerCallback) }
      activeController = preferred
      runCatching { preferred?.registerCallback(mediaControllerCallback) }
    }
    syncFromActiveController()
  }

  private fun syncFromActiveController() {
    val controller = activeController
    if (controller == null) {
      _state.update { current ->
        if (current.isAmsConnected) current
        else
          current.copy(
            hasActiveSession = false,
            isPlaying = false,
          )
      }
      return
    }

    val meta = controller.metadata
    val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
    val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim().orEmpty()
    val rawArt =
      meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    val scaledArt =
      rawArt?.let { bmp ->
        runCatching { Bitmap.createScaledBitmap(bmp, 96, 96, true) }.getOrNull()
      }

    val pbState = controller.playbackState?.state
    val isPlaying =
      pbState == PlaybackState.STATE_PLAYING || pbState == PlaybackState.STATE_BUFFERING

    val appLabel =
      runCatching {
          val pm = context.packageManager
          val info = pm.getApplicationInfo(controller.packageName, 0)
          pm.getApplicationLabel(info).toString()
        }
        .getOrDefault(controller.packageName)

    _state.update {
      it.copy(
        hasActiveSession = true,
        trackTitle = title.ifBlank { it.trackTitle },
        artistName = artist.ifBlank { it.artistName },
        sourceAppName = appLabel,
        isPlaying = isPlaying,
        albumArt = scaledArt ?: it.albumArt,
      )
    }
  }

  fun togglePlayPause() {
    val controller = activeController
    if (controller != null) {
      val currentlyPlaying =
        controller.playbackState?.state == PlaybackState.STATE_PLAYING ||
          controller.playbackState?.state == PlaybackState.STATE_BUFFERING
      if (currentlyPlaying) {
        controller.transportControls.pause()
      } else {
        controller.transportControls.play()
      }
      _state.update { it.copy(isPlaying = !currentlyPlaying) }
      return
    }

    if (sendAmsCommand(AMS_CMD_TOGGLE_PLAY_PAUSE)) {
      _state.update { it.copy(isPlaying = !it.isPlaying) }
      return
    }

    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    _state.update { it.copy(isPlaying = !it.isPlaying) }
  }

  fun skipNext() {
    val controller = activeController
    if (controller != null) {
      controller.transportControls.skipToNext()
      return
    }
    if (sendAmsCommand(AMS_CMD_NEXT_TRACK)) return
    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
  }

  fun skipPrevious() {
    val controller = activeController
    if (controller != null) {
      controller.transportControls.skipToPrevious()
      return
    }
    if (sendAmsCommand(AMS_CMD_PREVIOUS_TRACK)) return
    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
  }

  fun volumeUp() {
    sendAmsCommand(AMS_CMD_VOLUME_UP)
    runCatching {
      audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
    }
    updateVolumePercent()
  }

  fun volumeDown() {
    sendAmsCommand(AMS_CMD_VOLUME_DOWN)
    runCatching {
      audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
    }
    updateVolumePercent()
  }

  private fun updateVolumePercent() {
    val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val pct = ((current * 100f) / max).toInt().coerceIn(0, 100)
    _state.update { it.copy(volumePercent = pct) }
  }

  private fun dispatchMediaKey(keyCode: Int) {
    val eventTime = SystemClock.uptimeMillis()
    runCatching {
      audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
      audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
    }
  }

  @SuppressLint("MissingPermission")
  private fun sendAmsCommand(commandId: Byte): Boolean {
    val gatt = amsGatt ?: return false
    val char = amsRemoteCommandChar ?: return false
    if (!hasBluetoothConnectPermission()) return false
    return runCatching {
        val payload = byteArrayOf(commandId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          gatt.writeCharacteristic(char, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
            android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else {
          @Suppress("DEPRECATION")
          char.value = payload
          @Suppress("DEPRECATION")
          gatt.writeCharacteristic(char)
        }
      }
      .getOrDefault(false)
  }

  fun release() {
    runCatching { context.unregisterReceiver(bluetoothReceiver) }
    runCatching { activeController?.unregisterCallback(mediaControllerCallback) }
    if (sessionListenerRegistered) {
      runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener) }
    }
    val adapter = bluetoothManager?.adapter
    a2dpProxy?.let { runCatching { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) } }
    headsetProxy?.let { runCatching { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, it) } }
    a2dpSinkProxy?.let { runCatching { adapter?.closeProfileProxy(PROFILE_A2DP_SINK, it) } }
    disconnectAmsGatt()
  }

  companion object {
    private const val PROFILE_A2DP_SINK = 11
    private val AMS_SERVICE_UUID = UUID.fromString("89D3502B-0F36-433A-8EF4-C502AD55F8DC")
    private val AMS_REMOTE_COMMAND_UUID = UUID.fromString("9B3C81D8-57B1-4A8A-B8DF-0E56F7CA51C2")
    private val AMS_ENTITY_UPDATE_UUID = UUID.fromString("2F7CABCE-808D-411F-9A0C-BB92BA96C102")
    private val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private const val AMS_CMD_TOGGLE_PLAY_PAUSE: Byte = 0x02
    private const val AMS_CMD_NEXT_TRACK: Byte = 0x03
    private const val AMS_CMD_PREVIOUS_TRACK: Byte = 0x04
    private const val AMS_CMD_VOLUME_UP: Byte = 0x05
    private const val AMS_CMD_VOLUME_DOWN: Byte = 0x06
  }
}
