package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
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
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.model.MusicSyncState
import com.example.service.WatchNotificationListenerService
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MusicCommandResult(
  val handled: Boolean,
  val channel: String,
  val hintMessage: String? = null,
)

/**
 * Multi-layer Bluetooth & MediaSession music sync controller:
 * 1. MediaSessionManager + WatchNotificationListenerService token (Apple Music on watch or BT AVRCP Sink).
 * 2. BluetoothHidDevice Consumer Control (API 28+): acts as a true Bluetooth media remote to control
 *    Apple Music / Spotify on a paired Android Phone or iPhone directly over Bluetooth.
 * 3. Apple Media Service (AMS) BLE GATT client when paired with an iOS device exposing AMS.
 * 4. AudioManager media key & volume dispatch fallback.
 */
class MusicSyncManager(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val bluetoothManager =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val mediaSessionManager =
    context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

  private val _state = MutableStateFlow(MusicSyncState())
  val state: StateFlow<MusicSyncState> = _state.asStateFlow()

  private val hidExecutor = Executors.newSingleThreadExecutor()

  private var activeController: MediaController? = null
  private var amsGatt: BluetoothGatt? = null
  private var amsRemoteCommandChar: BluetoothGattCharacteristic? = null
  private var amsEntityUpdateChar: BluetoothGattCharacteristic? = null
  private var connectedAmsAddress: String? = null
  private var amsWriteStep = 0

  private var a2dpProxy: BluetoothProfile? = null
  private var headsetProxy: BluetoothProfile? = null
  private var a2dpSinkProxy: BluetoothProfile? = null
  private var avrcpControllerProxy: BluetoothProfile? = null
  private var proxiesRequested = false

  private var hidDeviceProxy: BluetoothHidDevice? = null
  private var hidAppRegistered = false
  private var hidConnectedHost: BluetoothDevice? = null
  private var hidProxyRequested = false
  private var pendingHidConnectDevice: BluetoothDevice? = null

  var onSendBridgeMediaCommand: ((String) -> Boolean)? = null
  var onLocalMediaStateChanged: ((MusicSyncState) -> Unit)? = null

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
          BluetoothDevice.ACTION_BOND_STATE_CHANGED,
          "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED",
          "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED",
          "android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED",
          "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED",
          BluetoothHidDevice.ACTION_CONNECTION_STATE_CHANGED -> {
            refreshAll()
          }
          "android.media.VOLUME_CHANGED_ACTION" -> updateVolumePercent()
        }
      }
    }

  init {
    registerReceivers()
    ensureBluetoothProxiesInitialized()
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
    ensureBluetoothProxiesInitialized()
    updateVolumePercent()
    refreshBluetoothConnection()
    refreshMediaSessions()
  }

  fun onMediaTokenFromNotification(token: MediaSession.Token?) {
    refreshMediaSessions()
    if (token != null && activeController == null) {
      val controller = runCatching { MediaController(context, token) }.getOrNull()
      if (controller != null) {
        attachPreferredController(listOf(controller))
      }
    }
  }

  private fun registerReceivers() {
    val filter =
      IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
        addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
        addAction("android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED")
        addAction("android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED")
        addAction("android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          addAction(BluetoothHidDevice.ACTION_CONNECTION_STATE_CHANGED)
        }
        addAction("android.media.VOLUME_CHANGED_ACTION")
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_EXPORTED)
    } else {
      context.registerReceiver(bluetoothReceiver, filter)
    }
  }

  private fun ensureBluetoothProxiesInitialized() {
    val adapter = bluetoothManager?.adapter ?: return
    val btEnabled = runCatching { adapter.isEnabled }.getOrDefault(false)
    if (!btEnabled || !hasBluetoothConnectPermission()) return

    if (!proxiesRequested) {
      proxiesRequested = true
      val serviceListener =
        object : BluetoothProfile.ServiceListener {
          override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            when (profile) {
              BluetoothProfile.A2DP -> a2dpProxy = proxy
              BluetoothProfile.HEADSET -> headsetProxy = proxy
              PROFILE_A2DP_SINK -> a2dpSinkProxy = proxy
              PROFILE_AVRCP_CONTROLLER -> avrcpControllerProxy = proxy
            }
            refreshBluetoothConnection()
          }

          override fun onServiceDisconnected(profile: Int) {
            when (profile) {
              BluetoothProfile.A2DP -> a2dpProxy = null
              BluetoothProfile.HEADSET -> headsetProxy = null
              PROFILE_A2DP_SINK -> a2dpSinkProxy = null
              PROFILE_AVRCP_CONTROLLER -> avrcpControllerProxy = null
            }
            refreshBluetoothConnection()
          }
        }
      runCatching { adapter.getProfileProxy(context, serviceListener, BluetoothProfile.A2DP) }
      runCatching { adapter.getProfileProxy(context, serviceListener, BluetoothProfile.HEADSET) }
      runCatching { adapter.getProfileProxy(context, serviceListener, PROFILE_A2DP_SINK) }
      runCatching { adapter.getProfileProxy(context, serviceListener, PROFILE_AVRCP_CONTROLLER) }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !hidProxyRequested) {
      hidProxyRequested = true
      initHidProfileProxy(adapter)
    }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun initHidProfileProxy(adapter: BluetoothAdapter) {
    val hidSupported =
      runCatching {
          adapter.getProfileProxy(
            context,
            object : BluetoothProfile.ServiceListener {
              @SuppressLint("MissingPermission")
              override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
                val hid = proxy as? BluetoothHidDevice ?: return
                hidDeviceProxy = hid
                _state.update { it.copy(isHidSupported = true) }
                registerHidRemoteApp(hid)
              }

              override fun onServiceDisconnected(profile: Int) {
                hidDeviceProxy = null
                hidAppRegistered = false
                hidConnectedHost = null
                _state.update { it.copy(isHidConnected = false) }
                updateSyncModeLabel()
              }
            },
            BluetoothProfile.HID_DEVICE,
          )
        }
        .getOrDefault(false)

    _state.update { it.copy(isHidSupported = hidSupported) }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  @SuppressLint("MissingPermission")
  private fun registerHidRemoteApp(hid: BluetoothHidDevice) {
    if (!hasBluetoothConnectPermission() || hidAppRegistered) return
    val sdp =
      BluetoothHidDeviceAppSdpSettings(
        "Kronos Watch Remote",
        "Media Control Remote",
        "Kronos",
        BluetoothHidDevice.SUBCLASS1_COMBO,
        CONSUMER_CONTROL_HID_DESCRIPTOR,
      )

    val callback =
      object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
          hidAppRegistered = registered
          if (registered) {
            val connectedHid =
              runCatching {
                  hid.getDevicesMatchingConnectionStates(intArrayOf(BluetoothProfile.STATE_CONNECTED))
                    .firstOrNull()
                }
                .getOrNull() ?: pluggedDevice
            if (connectedHid != null) {
              hidConnectedHost = connectedHid
              _state.update { it.copy(isHidConnected = true) }
            } else {
              pendingHidConnectDevice?.let { target ->
                pendingHidConnectDevice = null
                runCatching { hid.connect(target) }
              }
            }
            refreshBluetoothConnection()
          } else {
            hidConnectedHost = null
            _state.update { it.copy(isHidConnected = false) }
          }
          updateSyncModeLabel()
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
          if (state == BluetoothProfile.STATE_CONNECTED && device != null) {
            hidConnectedHost = device
            _state.update { it.copy(isHidConnected = true) }
          } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
            if (hidConnectedHost?.address == device?.address) {
              hidConnectedHost = null
              _state.update { it.copy(isHidConnected = false) }
            }
          }
          refreshBluetoothConnection()
          updateSyncModeLabel()
        }
      }

    runCatching { hid.registerApp(sdp, null, null, hidExecutor, callback) }
  }

  @SuppressLint("MissingPermission")
  fun connectBluetoothRemote(): String {
    if (!hasBluetoothConnectPermission()) {
      return "Izinkan akses Bluetooth terlebih dahulu."
    }
    val adapter = bluetoothManager?.adapter
    if (adapter == null || !adapter.isEnabled) {
      return "Aktifkan Bluetooth di jam dan HP terlebih dahulu."
    }

    ensureBluetoothProxiesInitialized()
    val candidates = collectCandidateBluetoothDevices(adapter)
    if (candidates.isEmpty()) {
      return "Belum ada HP yang dipasangkan. Pasangkan HP lewat Setelan Bluetooth."
    }

    val target = candidates.first()
    connectAmsIfSupported(target)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val hid = hidDeviceProxy
      if (hid != null && hidAppRegistered) {
        val currentConnected =
          runCatching {
              hid.getDevicesMatchingConnectionStates(intArrayOf(BluetoothProfile.STATE_CONNECTED))
                .firstOrNull()
            }
            .getOrNull()
        if (currentConnected != null) {
          hidConnectedHost = currentConnected
          _state.update { it.copy(isHidConnected = true) }
          updateSyncModeLabel()
          return "Remote Bluetooth sudah terhubung ke ${safeDeviceName(currentConnected)}."
        }
        val started = runCatching { hid.connect(target) }.getOrDefault(false)
        if (started) {
          return "Menghubungkan Remote Musik ke ${safeDeviceName(target)}…"
        }
      } else {
        pendingHidConnectDevice = target
        return "Menyiapkan Remote Bluetooth untuk ${safeDeviceName(target)}…"
      }
    }

    return "Aktifkan 'Perangkat Input' di Bluetooth HP atau nyalakan Mode Bridge HP."
  }

  @SuppressLint("MissingPermission")
  fun refreshBluetoothConnection() {
    val hasPerm = hasBluetoothConnectPermission()
    val adapter = bluetoothManager?.adapter
    val btEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    if (!btEnabled || !hasPerm) {
      disconnectAmsGatt()
      hidConnectedHost = null
      _state.update {
        it.copy(
          isBluetoothEnabled = btEnabled,
          hasBluetoothPermission = hasPerm,
          connectedDeviceName = "",
          hasPairedDevices = false,
          isHidConnected = false,
          isAmsConnected = false,
        )
      }
      updateSyncModeLabel()
      return
    }

    val connectedDevices = mutableListOf<BluetoothDevice>()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      runCatching {
        hidDeviceProxy
          ?.getDevicesMatchingConnectionStates(intArrayOf(BluetoothProfile.STATE_CONNECTED))
          ?.let { connected ->
            hidConnectedHost = connected.firstOrNull()
            connectedDevices.addAll(connected)
          }
      }
    }

    runCatching {
      bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT)?.let { connectedDevices.addAll(it) }
    }
    runCatching { avrcpControllerProxy?.connectedDevices?.let { connectedDevices.addAll(it) } }
    runCatching { a2dpSinkProxy?.connectedDevices?.let { connectedDevices.addAll(it) } }
    runCatching { a2dpProxy?.connectedDevices?.let { connectedDevices.addAll(it) } }
    runCatching { headsetProxy?.connectedDevices?.let { connectedDevices.addAll(it) } }

    val bonded = runCatching { adapter?.bondedDevices.orEmpty().toList() }.getOrDefault(emptyList())
    bonded.forEach { device ->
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

    val uniqueConnected = connectedDevices.distinctBy { it.address }
    val primaryDevice = uniqueConnected.firstOrNull()
    val deviceName = primaryDevice?.let { safeDeviceName(it) }.orEmpty()

    _state.update {
      it.copy(
        isBluetoothEnabled = true,
        hasBluetoothPermission = true,
        connectedDeviceName = deviceName,
        hasPairedDevices = bonded.isNotEmpty(),
        isHidConnected = hidConnectedHost != null,
      )
    }

    if (primaryDevice != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hidConnectedHost == null && hidAppRegistered) {
        runCatching { hidDeviceProxy?.connect(primaryDevice) }
      }
      if (connectedAmsAddress != primaryDevice.address) {
        connectAmsIfSupported(primaryDevice)
      }
    } else {
      disconnectAmsGatt()
    }

    updateSyncModeLabel()
  }

  @SuppressLint("MissingPermission")
  private fun collectCandidateBluetoothDevices(adapter: BluetoothAdapter): List<BluetoothDevice> {
    val list = mutableListOf<BluetoothDevice>()
    val bonded = runCatching { adapter.bondedDevices.orEmpty().toList() }.getOrDefault(emptyList())
    // Prioritize ACL-connected bonded devices first
    bonded.forEach { device ->
      val acl =
        runCatching {
            BluetoothDevice::class.java.getMethod("isConnected").invoke(device) as? Boolean == true
          }
          .getOrDefault(false)
      if (acl) list.add(device)
    }
    list.addAll(bonded)
    return list.distinctBy { it.address }
  }

  @SuppressLint("MissingPermission")
  private fun safeDeviceName(device: BluetoothDevice): String {
    return runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Perangkat BT"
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
    updateSyncModeLabel()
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
        updateSyncModeLabel()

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
        // Track entity (2): artist (0), album (1), title (2)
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
      updateSyncModeLabel()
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
      runCatching { msm.getActiveSessions(listenerComponent) }.getOrNull().orEmpty().toMutableList()

    if (controllers.isEmpty()) {
      WatchNotificationListenerService.activeMediaToken.value?.let { token ->
        runCatching { MediaController(context, token) }.getOrNull()?.let { controllers.add(it) }
      }
    }

    attachPreferredController(controllers)
  }

  private fun attachPreferredController(controllers: List<MediaController>) {
    val preferred =
      controllers.firstOrNull { ctrl ->
        val state = ctrl.playbackState?.state
        state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
      }
        ?: controllers.firstOrNull { ctrl ->
          ctrl.packageName.contains("apple", ignoreCase = true) ||
            ctrl.packageName.contains("music", ignoreCase = true) ||
            ctrl.packageName.contains("bluetooth", ignoreCase = true)
        }
        ?: controllers.firstOrNull()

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
      updateSyncModeLabel()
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
    updateSyncModeLabel()
    onLocalMediaStateChanged?.invoke(_state.value)
  }

  fun setBridgeConnected(connected: Boolean) {
    _state.update { it.copy(isBridgeMusicConnected = connected) }
    updateSyncModeLabel()
  }

  fun applyBridgeMediaState(
    title: String,
    artist: String,
    app: String,
    isPlaying: Boolean,
    volumePercent: Int,
  ) {
    _state.update {
      it.copy(
        isBridgeMusicConnected = true,
        hasActiveSession = true,
        trackTitle = title.ifBlank { it.trackTitle },
        artistName = artist.ifBlank { it.artistName },
        sourceAppName = app.ifBlank { it.sourceAppName },
        isPlaying = isPlaying,
        volumePercent = volumePercent.coerceIn(0, 100),
      )
    }
    updateSyncModeLabel()
  }

  fun executeIncomingRemoteMediaCommand(cmd: String) {
    when (cmd.uppercase()) {
      CMD_PLAY_PAUSE -> {
        val controller = activeController
        if (controller != null) {
          val playing =
            controller.playbackState?.state == PlaybackState.STATE_PLAYING ||
              controller.playbackState?.state == PlaybackState.STATE_BUFFERING
          if (playing) {
            controller.transportControls.pause()
            dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PAUSE)
          } else {
            controller.transportControls.play()
            dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PLAY)
          }
        } else {
          dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
      }
      CMD_NEXT -> {
        val controller = activeController
        if (controller != null) {
          controller.transportControls.skipToNext()
          dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_NEXT)
        } else {
          dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
      }
      CMD_PREV -> {
        val controller = activeController
        if (controller != null) {
          controller.transportControls.skipToPrevious()
          dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        } else {
          dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
      }
      CMD_VOL_UP -> {
        runCatching {
          audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
        }
      }
      CMD_VOL_DOWN -> {
        runCatching {
          audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
        }
      }
    }
    updateVolumePercent()
    refreshMediaSessions()
    onLocalMediaStateChanged?.invoke(_state.value)
  }

  private fun updateSyncModeLabel() {
    val s = _state.value
    val label =
      when {
        s.isHidConnected -> "Remote BT Aktif"
        s.isBridgeMusicConnected -> "Bridge Musik Aktif"
        s.isAmsConnected -> "BLE Apple Sync"
        s.hasActiveSession -> "Media Sinkron"
        s.connectedDeviceName.isNotBlank() -> "BT Terpasang • Remote Belum Aktif"
        !s.hasBluetoothPermission -> "Perlu Izin BT"
        s.isBluetoothEnabled -> "BT Siap"
        else -> "BT Mati"
      }
    _state.update { it.copy(syncModeLabel = label) }
  }

  fun togglePlayPause(): MusicCommandResult {
    val controller = activeController
    if (controller != null) {
      val currentlyPlaying =
        controller.playbackState?.state == PlaybackState.STATE_PLAYING ||
          controller.playbackState?.state == PlaybackState.STATE_BUFFERING
      if (currentlyPlaying) {
        controller.transportControls.pause()
        dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PAUSE)
      } else {
        controller.transportControls.play()
        dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PLAY)
      }
      _state.update { it.copy(isPlaying = !currentlyPlaying) }
      return MusicCommandResult(handled = true, channel = "MediaSession")
    }

    if (sendHidConsumerKey(HID_MASK_PLAY_PAUSE)) {
      _state.update { it.copy(isPlaying = !it.isPlaying) }
      return MusicCommandResult(handled = true, channel = "HID")
    }

    if (onSendBridgeMediaCommand?.invoke(CMD_PLAY_PAUSE) == true) {
      _state.update { it.copy(isPlaying = !it.isPlaying) }
      return MusicCommandResult(handled = true, channel = "Bridge")
    }

    if (sendAmsCommand(AMS_CMD_TOGGLE_PLAY_PAUSE)) {
      _state.update { it.copy(isPlaying = !it.isPlaying) }
      return MusicCommandResult(handled = true, channel = "AMS")
    }

    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    val hint =
      when {
        !hasBluetoothConnectPermission() -> "Izinkan Bluetooth dulu di kartu musik."
        _state.value.connectedDeviceName.isNotBlank() ->
          "Ketuk 'Hubung Remote' atau aktifkan Mode Bridge HP di Pengaturan HP."
        else -> "Pasangkan HP via Bluetooth atau aktifkan Mode Bridge HP."
      }
    return MusicCommandResult(handled = false, channel = "AudioKey", hintMessage = hint)
  }

  fun skipNext(): MusicCommandResult {
    val controller = activeController
    if (controller != null) {
      controller.transportControls.skipToNext()
      dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_NEXT)
      return MusicCommandResult(handled = true, channel = "MediaSession")
    }
    if (sendHidConsumerKey(HID_MASK_NEXT)) {
      return MusicCommandResult(handled = true, channel = "HID")
    }
    if (onSendBridgeMediaCommand?.invoke(CMD_NEXT) == true) {
      return MusicCommandResult(handled = true, channel = "Bridge")
    }
    if (sendAmsCommand(AMS_CMD_NEXT_TRACK)) {
      return MusicCommandResult(handled = true, channel = "AMS")
    }
    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    return MusicCommandResult(
      handled = false,
      channel = "AudioKey",
      hintMessage =
        if (!_state.value.isHidConnected && !_state.value.isBridgeMusicConnected)
          "Remote belum aktif. Ketuk 'Hubung Remote' atau gunakan Bridge HP."
        else null,
    )
  }

  fun skipPrevious(): MusicCommandResult {
    val controller = activeController
    if (controller != null) {
      controller.transportControls.skipToPrevious()
      dispatchControllerKey(controller, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
      return MusicCommandResult(handled = true, channel = "MediaSession")
    }
    if (sendHidConsumerKey(HID_MASK_PREV)) {
      return MusicCommandResult(handled = true, channel = "HID")
    }
    if (onSendBridgeMediaCommand?.invoke(CMD_PREV) == true) {
      return MusicCommandResult(handled = true, channel = "Bridge")
    }
    if (sendAmsCommand(AMS_CMD_PREVIOUS_TRACK)) {
      return MusicCommandResult(handled = true, channel = "AMS")
    }
    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    return MusicCommandResult(handled = false, channel = "AudioKey")
  }

  fun volumeUp() {
    sendHidConsumerKey(HID_MASK_VOL_UP)
    onSendBridgeMediaCommand?.invoke(CMD_VOL_UP)
    sendAmsCommand(AMS_CMD_VOLUME_UP)
    runCatching {
      audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
    }
    updateVolumePercent()
  }

  fun volumeDown() {
    sendHidConsumerKey(HID_MASK_VOL_DOWN)
    onSendBridgeMediaCommand?.invoke(CMD_VOL_DOWN)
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

  private fun dispatchControllerKey(controller: MediaController, keyCode: Int) {
    val t = SystemClock.uptimeMillis()
    runCatching {
      controller.dispatchMediaButtonEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0))
      controller.dispatchMediaButtonEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0))
    }
  }

  private fun dispatchMediaKey(keyCode: Int) {
    val eventTime = SystemClock.uptimeMillis()
    runCatching {
      audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
      audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
    }
  }

  @SuppressLint("MissingPermission")
  private fun sendHidConsumerKey(mask: Byte): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    val hid = hidDeviceProxy ?: return false
    val host = hidConnectedHost ?: return false
    if (!hidAppRegistered || !hasBluetoothConnectPermission()) return false

    return runCatching {
        val future =
          hidExecutor.submit<Boolean> {
            val pressed = runCatching { hid.sendReport(host, HID_REPORT_ID, byteArrayOf(mask)) }.getOrDefault(false)
            if (pressed) {
              runCatching {
                Thread.sleep(60L)
                hid.sendReport(host, HID_REPORT_ID, byteArrayOf(0x00))
              }
            }
            pressed
          }
        future.get(250L, TimeUnit.MILLISECONDS)
      }
      .getOrDefault(false)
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
    avrcpControllerProxy?.let {
      runCatching { adapter?.closeProfileProxy(PROFILE_AVRCP_CONTROLLER, it) }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      hidDeviceProxy?.let { hid ->
        runCatching {
          if (hasBluetoothConnectPermission() && hidAppRegistered) {
            hid.unregisterApp()
          }
          adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
        }
      }
    }
    hidExecutor.shutdownNow()
    disconnectAmsGatt()
  }

  companion object {
    private const val PROFILE_A2DP_SINK = 11
    private const val PROFILE_AVRCP_CONTROLLER = 12

    // Standard Bluetooth HID Consumer Control Report Descriptor with Report ID 1
    private val CONSUMER_CONTROL_HID_DESCRIPTOR =
      byteArrayOf(
        0x05.toByte(), 0x0C.toByte(), // Usage Page (Consumer Devices)
        0x09.toByte(), 0x01.toByte(), // Usage (Consumer Control)
        0xA1.toByte(), 0x01.toByte(), // Collection (Application)
        0x85.toByte(), 0x01.toByte(), //   Report ID (1)
        0x15.toByte(), 0x00.toByte(), //   Logical Minimum (0)
        0x25.toByte(), 0x01.toByte(), //   Logical Maximum (1)
        0x75.toByte(), 0x01.toByte(), //   Report Size (1)
        0x95.toByte(), 0x05.toByte(), //   Report Count (5)
        0x09.toByte(), 0xCD.toByte(), //   Usage (Play/Pause)
        0x09.toByte(), 0xB5.toByte(), //   Usage (Scan Next Track)
        0x09.toByte(), 0xB6.toByte(), //   Usage (Scan Previous Track)
        0x09.toByte(), 0xE9.toByte(), //   Usage (Volume Increment)
        0x09.toByte(), 0xEA.toByte(), //   Usage (Volume Decrement)
        0x81.toByte(), 0x02.toByte(), //   Input (Data, Variable, Absolute)
        0x75.toByte(), 0x03.toByte(), //   Report Size (3) - padding
        0x95.toByte(), 0x01.toByte(), //   Report Count (1)
        0x81.toByte(), 0x01.toByte(), //   Input (Constant)
        0xC0.toByte(),                // End Collection
      )

    private const val HID_REPORT_ID = 1
    private const val HID_MASK_PLAY_PAUSE: Byte = 0x01
    private const val HID_MASK_NEXT: Byte = 0x02
    private const val HID_MASK_PREV: Byte = 0x04
    private const val HID_MASK_VOL_UP: Byte = 0x08
    private const val HID_MASK_VOL_DOWN: Byte = 0x10

    const val CMD_PLAY_PAUSE = "PLAY_PAUSE"
    const val CMD_NEXT = "NEXT"
    const val CMD_PREV = "PREV"
    const val CMD_VOL_UP = "VOL_UP"
    const val CMD_VOL_DOWN = "VOL_DOWN"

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
