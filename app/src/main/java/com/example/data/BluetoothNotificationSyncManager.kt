package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.example.model.BluetoothNotifSyncState
import com.example.model.MusicSyncState
import com.example.model.WatchNotification
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/**
 * Bidirectional Bluetooth notification & media sync engine:
 * - Watch Receiver Mode:
 *   1. Persistent Bluetooth Classic RFCOMM/SPP server (`KRONOS_NOTIF_UUID`) receiving live
 *      notifications + Apple Music/media state from paired Android Phone Bridge AND sending
 *      media remote commands (`PLAY_PAUSE`, `NEXT`, `PREV`, `VOL_UP`, `VOL_DOWN`) back to Phone.
 *   2. BLE GATT server (`KRONOS_GATT_SERVICE_UUID`) + BLE advertising.
 *   3. BLE ANCS GATT client (`7905F431-...`) for paired iPhone native notifications.
 * - Optional Phone Bridge Sender Mode (when installed on Android Phone):
 *   Maintains persistent RFCOMM connection to paired Watch, forwards WhatsApp/social notifications
 *   & media Now Playing state in <20ms, and executes remote music commands from the Watch.
 */
class BluetoothNotificationSyncManager(private val context: Context) {

  private val bluetoothManager =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

  private val _syncState = MutableStateFlow(BluetoothNotifSyncState())
  val syncState: StateFlow<BluetoothNotifSyncState> = _syncState.asStateFlow()

  private val _bluetoothNotifications = MutableStateFlow<List<WatchNotification>>(emptyList())
  val bluetoothNotifications: StateFlow<List<WatchNotification>> =
    _bluetoothNotifications.asStateFlow()

  private val _incomingPopup = MutableSharedFlow<WatchNotification>(extraBufferCapacity = 24)
  val incomingPopup: SharedFlow<WatchNotification> = _incomingPopup.asSharedFlow()

  var onBridgeConnectionChanged: ((Boolean) -> Unit)? = null
  var onBridgeMediaStateReceived:
    ((title: String, artist: String, app: String, isPlaying: Boolean, volumePercent: Int) -> Unit)? =
    null
  var onBridgeMediaCommandReceived: ((cmd: String) -> Unit)? = null

  private val serverExecutor = Executors.newCachedThreadPool()
  private val ioWriterExecutor = Executors.newSingleThreadExecutor()

  private val isRunningServer = AtomicBoolean(false)
  private val isRunningBridgeClient = AtomicBoolean(false)

  @Volatile private var rfcommServerSocket: BluetoothServerSocket? = null
  @Volatile private var activeBridgeSocket: BluetoothSocket? = null
  @Volatile private var activeBridgeOutput: OutputStream? = null

  private var gattServer: BluetoothGattServer? = null
  private var bleAdvertiser: BluetoothLeAdvertiser? = null
  private var isAdvertising = false
  @Volatile var phoneBridgeMode: Boolean = false
    private set

  // BLE ANCS state (for paired iPhone)
  private var ancsGatt: BluetoothGatt? = null
  private var ancsAddress: String? = null
  private var ancsControlPoint: BluetoothGattCharacteristic? = null
  private var ancsDataSource: BluetoothGattCharacteristic? = null
  private var ancsNotifSource: BluetoothGattCharacteristic? = null
  private var ancsDescriptorStep = 0
  private val ancsBuffer = ByteArrayOutputStream()
  private val gattWriteBuffer = StringBuilder()

  private val btReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        when (intent?.action) {
          BluetoothAdapter.ACTION_STATE_CHANGED,
          BluetoothDevice.ACTION_ACL_CONNECTED,
          BluetoothDevice.ACTION_ACL_DISCONNECTED,
          BluetoothDevice.ACTION_BOND_STATE_CHANGED -> refreshAndEnsureServers()
        }
      }
    }

  init {
    registerBtReceiver()
    refreshAndEnsureServers()
  }

  fun setPhoneBridgeMode(enabled: Boolean) {
    if (phoneBridgeMode == enabled) return
    phoneBridgeMode = enabled
    closeActiveBridgeSocket()
    if (enabled) {
      stopWatchServers()
      disconnectAncs()
    } else {
      isRunningBridgeClient.set(false)
    }
    refreshAndEnsureServers()
  }

  fun hasBluetoothConnectPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun hasBluetoothAdvertisePermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun registerBtReceiver() {
    val filter =
      IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
        addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED)
    } else {
      context.registerReceiver(btReceiver, filter)
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshAndEnsureServers() {
    val adapter = bluetoothManager?.adapter
    val btEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
    val hasConnect = hasBluetoothConnectPermission()

    if (!btEnabled || !hasConnect || adapter == null) {
      stopWatchServers()
      closeActiveBridgeSocket()
      disconnectAncs()
      isRunningBridgeClient.set(false)
      _syncState.update {
        it.copy(
          isBluetoothEnabled = btEnabled,
          hasBluetoothPermission = hasConnect,
          isListeningRfcomm = false,
          isGattServerRunning = false,
          isAncsConnected = false,
          isBridgeSocketConnected = false,
          connectedPhoneName = "",
          statusLabel =
            when {
              !hasConnect -> "Izinkan Bluetooth untuk sinkronisasi"
              !btEnabled -> "Bluetooth mati"
              else -> "Bluetooth tidak tersedia"
            },
        )
      }
      return
    }

    val bonded = runCatching { adapter.bondedDevices.orEmpty().toList() }.getOrDefault(emptyList())
    val connectedPhone =
      bonded.firstOrNull { isAclConnected(it) } ?: bonded.firstOrNull()

    val phoneName =
      connectedPhone?.let { runCatching { it.name }.getOrNull()?.takeIf { n -> n.isNotBlank() } }
        .orEmpty()

    if (phoneBridgeMode) {
      ensurePhoneBridgeClientLoop(adapter)
    } else {
      startRfcommServerIfNeeded(adapter)
      startGattServerIfNeeded()
      if (connectedPhone != null && ancsAddress != connectedPhone.address) {
        val devType =
          runCatching { connectedPhone.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)
        if (devType != BluetoothDevice.DEVICE_TYPE_CLASSIC) {
          connectAncsClient(connectedPhone)
        }
      }
    }

    val socketLive = activeBridgeSocket?.isConnected == true
    _syncState.update { current ->
      val modeStatus =
        when {
          phoneBridgeMode && socketLive ->
            "Bridge HP Aktif -> ${current.connectedPhoneName.ifBlank { phoneName }}"
          phoneBridgeMode ->
            if (bonded.isEmpty()) "Pasangkan Bluetooth HP & Jam dulu"
            else "Menghubungkan ke Jam (${phoneName.ifBlank { "BT" }})…"
          socketLive ->
            "Tersinkron BT dengan ${current.connectedPhoneName.ifBlank { phoneName }}"
          current.isAncsConnected -> "Terhubung iPhone ANCS ($phoneName)"
          current.isListeningRfcomm && phoneName.isNotBlank() ->
            "Siap terima notif ($phoneName)"
          current.isListeningRfcomm -> "Menunggu Bridge HP / iPhone via BT"
          else -> "Bluetooth aktif"
        }
      current.copy(
        isBluetoothEnabled = true,
        hasBluetoothPermission = true,
        isBridgeSocketConnected = socketLive,
        connectedPhoneName = current.connectedPhoneName.ifBlank { phoneName },
        statusLabel = modeStatus,
      )
    }
  }

  private fun isAclConnected(device: BluetoothDevice): Boolean {
    return runCatching {
        BluetoothDevice::class.java.getMethod("isConnected").invoke(device) as? Boolean == true
      }
      .getOrDefault(false)
  }

  @SuppressLint("MissingPermission")
  private fun startRfcommServerIfNeeded(adapter: BluetoothAdapter) {
    if (isRunningServer.get() || !hasBluetoothConnectPermission()) return
    isRunningServer.set(true)
    serverExecutor.execute {
      try {
        val server =
          adapter.listenUsingRfcommWithServiceRecord("KronosNotifSync", KRONOS_NOTIF_UUID)
        rfcommServerSocket = server
        _syncState.update { it.copy(isListeningRfcomm = true) }

        while (isRunningServer.get() && !phoneBridgeMode) {
          val client = runCatching { server.accept() }.getOrNull() ?: break
          attachActiveBridgeSocket(client)
        }
      } catch (_: Throwable) {
      } finally {
        isRunningServer.set(false)
        _syncState.update { it.copy(isListeningRfcomm = false) }
      }
    }
  }

  @SuppressLint("MissingPermission")
  private fun ensurePhoneBridgeClientLoop(adapter: BluetoothAdapter) {
    if (isRunningBridgeClient.get() || !hasBluetoothConnectPermission()) return
    isRunningBridgeClient.set(true)
    serverExecutor.execute {
      try {
        while (isRunningBridgeClient.get() && phoneBridgeMode && adapter.isEnabled) {
          if (activeBridgeSocket?.isConnected == true) {
            Thread.sleep(2_000L)
            continue
          }
          val bonded = runCatching { adapter.bondedDevices.orEmpty().toList() }.getOrDefault(emptyList())
          val sorted = bonded.sortedByDescending { isAclConnected(it) }
          var connected = false
          for (device in sorted) {
            if (!phoneBridgeMode || !isRunningBridgeClient.get()) break
            // Avoid wasting 12s blocking on devices that aren't even ACL-connected unless there is only 1 bonded device
            if (!isAclConnected(device) && sorted.size > 1) continue
            val sock =
              runCatching {
                  val s = device.createRfcommSocketToServiceRecord(KRONOS_NOTIF_UUID)
                  s.connect()
                  s
                }
                .getOrNull()
            if (sock != null) {
              attachActiveBridgeSocket(sock)
              connected = true
              break
            }
          }
          if (!connected) {
            // If no ACL-connected device succeeded, try remaining bonded devices once every 5s
            for (device in sorted) {
              if (!phoneBridgeMode || !isRunningBridgeClient.get()) break
              if (isAclConnected(device)) continue
              val sock =
                runCatching {
                    val s = device.createRfcommSocketToServiceRecord(KRONOS_NOTIF_UUID)
                    s.connect()
                    s
                  }
                  .getOrNull()
              if (sock != null) {
                attachActiveBridgeSocket(sock)
                connected = true
                break
              }
            }
          }
          Thread.sleep(if (connected) 1_500L else 4_000L)
        }
      } catch (_: Throwable) {
      } finally {
        isRunningBridgeClient.set(false)
      }
    }
  }

  @SuppressLint("MissingPermission")
  private fun attachActiveBridgeSocket(socket: BluetoothSocket) {
    closeActiveBridgeSocket()
    activeBridgeSocket = socket
    activeBridgeOutput = runCatching { socket.outputStream }.getOrNull()
    val remoteName =
      runCatching { socket.remoteDevice?.name }.getOrNull()?.takeIf { it.isNotBlank() }.orEmpty()

    _syncState.update {
      it.copy(
        isBridgeSocketConnected = true,
        connectedPhoneName = remoteName.ifBlank { it.connectedPhoneName },
        statusLabel =
          if (phoneBridgeMode) "Bridge HP Aktif -> ${remoteName.ifBlank { "Jam" }}"
          else "Tersinkron BT dengan ${remoteName.ifBlank { "HP" }}",
      )
    }
    onBridgeConnectionChanged?.invoke(true)

    serverExecutor.execute {
      try {
        val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
        while (socket.isConnected) {
          val line = reader.readLine() ?: break
          if (line.isNotBlank()) {
            handleIncomingJsonPayload(line)
          }
        }
      } catch (_: Throwable) {
      } finally {
        if (activeBridgeSocket === socket) {
          closeActiveBridgeSocket()
          refreshAndEnsureServers()
        }
      }
    }
  }

  private fun closeActiveBridgeSocket() {
    val wasConnected = activeBridgeSocket != null
    runCatching { activeBridgeOutput?.close() }
    runCatching { activeBridgeSocket?.close() }
    activeBridgeOutput = null
    activeBridgeSocket = null
    if (wasConnected) {
      _syncState.update { it.copy(isBridgeSocketConnected = false) }
      onBridgeConnectionChanged?.invoke(false)
    }
  }

  @SuppressLint("MissingPermission")
  private fun startGattServerIfNeeded() {
    if (gattServer != null || !hasBluetoothConnectPermission()) return
    val server =
      runCatching { bluetoothManager?.openGattServer(context, gattServerCallback) }.getOrNull()
        ?: return

    val service =
      BluetoothGattService(
        KRONOS_GATT_SERVICE_UUID,
        BluetoothGattService.SERVICE_TYPE_PRIMARY,
      )
    val writeChar =
      BluetoothGattCharacteristic(
        KRONOS_GATT_NOTIF_CHAR_UUID,
        BluetoothGattCharacteristic.PROPERTY_WRITE or
          BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
        BluetoothGattCharacteristic.PERMISSION_WRITE,
      )
    service.addCharacteristic(writeChar)
    val added = runCatching { server.addService(service) }.getOrDefault(false)
    if (added) {
      gattServer = server
      _syncState.update { it.copy(isGattServerRunning = true) }
      startBleAdvertisingIfPermitted()
    } else {
      runCatching { server.close() }
    }
  }

  @SuppressLint("MissingPermission")
  private fun startBleAdvertisingIfPermitted() {
    if (isAdvertising || !hasBluetoothAdvertisePermission()) return
    val adapter = bluetoothManager?.adapter ?: return
    val advertiser = runCatching { adapter.bluetoothLeAdvertiser }.getOrNull() ?: return
    bleAdvertiser = advertiser

    val settings =
      AdvertiseSettings.Builder()
        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
        .setConnectable(true)
        .setTimeout(0)
        .build()
    val data =
      AdvertiseData.Builder()
        .setIncludeDeviceName(true)
        .addServiceUuid(ParcelUuid(KRONOS_GATT_SERVICE_UUID))
        .build()

    runCatching {
      advertiser.startAdvertising(settings, data, advertiseCallback)
      isAdvertising = true
    }
  }

  private val advertiseCallback =
    object : AdvertiseCallback() {
      override fun onStartFailure(errorCode: Int) {
        isAdvertising = false
      }
    }

  private val gattServerCallback =
    object : BluetoothGattServerCallback() {
      @SuppressLint("MissingPermission")
      override fun onCharacteristicWriteRequest(
        device: BluetoothDevice?,
        requestId: Int,
        characteristic: BluetoothGattCharacteristic?,
        preparedWrite: Boolean,
        responseNeeded: Boolean,
        offset: Int,
        value: ByteArray?,
      ) {
        if (responseNeeded && hasBluetoothConnectPermission()) {
          runCatching {
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
          }
        }
        val chunk = value?.toString(Charsets.UTF_8) ?: return
        synchronized(gattWriteBuffer) {
          gattWriteBuffer.append(chunk)
          val text = gattWriteBuffer.toString()
          if (text.contains('\n')) {
            val lines = text.split('\n')
            for (i in 0 until lines.size - 1) {
              if (lines[i].isNotBlank()) handleIncomingJsonPayload(lines[i])
            }
            gattWriteBuffer.clear()
            gattWriteBuffer.append(lines.last())
          } else if (text.trimStart().startsWith("{") && text.trimEnd().endsWith("}")) {
            handleIncomingJsonPayload(text)
            gattWriteBuffer.clear()
          } else if (gattWriteBuffer.length > 4096) {
            gattWriteBuffer.clear()
          }
        }
      }
    }

  /**
   * BLE ANCS client for paired iPhones (reads WhatsApp/Instagram/Messages directly over Bluetooth).
   */
  @SuppressLint("MissingPermission")
  private fun connectAncsClient(device: BluetoothDevice) {
    if (!hasBluetoothConnectPermission()) return
    disconnectAncs()
    ancsAddress = device.address
    runCatching {
      ancsGatt = device.connectGatt(context, false, ancsGattCallback, BluetoothDevice.TRANSPORT_LE)
    }
  }

  @SuppressLint("MissingPermission")
  private fun disconnectAncs() {
    ancsAddress = null
    ancsControlPoint = null
    ancsDataSource = null
    ancsNotifSource = null
    runCatching {
      ancsGatt?.disconnect()
      ancsGatt?.close()
    }
    ancsGatt = null
    _syncState.update { it.copy(isAncsConnected = false) }
  }

  private val ancsGattCallback =
    object : BluetoothGattCallback() {
      @SuppressLint("MissingPermission")
      override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (newState == BluetoothProfile.STATE_CONNECTED && hasBluetoothConnectPermission()) {
          runCatching { gatt.discoverServices() }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
          disconnectAncs()
        }
      }

      @SuppressLint("MissingPermission")
      override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (status != BluetoothGatt.GATT_SUCCESS || !hasBluetoothConnectPermission()) return
        val ancs = gatt.getService(ANCS_SERVICE_UUID) ?: return
        ancsControlPoint = ancs.getCharacteristic(ANCS_CONTROL_POINT_UUID)
        val dataSource = ancs.getCharacteristic(ANCS_DATA_SOURCE_UUID)
        val notifSource = ancs.getCharacteristic(ANCS_NOTIFICATION_SOURCE_UUID)
        ancsDataSource = dataSource
        ancsNotifSource = notifSource
        ancsDescriptorStep = 0

        if (dataSource != null) {
          enableCharacteristicCccd(gatt, dataSource)
        } else if (notifSource != null) {
          ancsDescriptorStep = 1
          enableCharacteristicCccd(gatt, notifSource)
        }
      }

      @SuppressLint("MissingPermission")
      override fun onDescriptorWrite(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int,
      ) {
        if (status == BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION && hasBluetoothConnectPermission()) {
          runCatching { gatt.device.createBond() }
          return
        }
        if (status != BluetoothGatt.GATT_SUCCESS || !hasBluetoothConnectPermission()) return
        if (ancsDescriptorStep == 0) {
          ancsDescriptorStep = 1
          ancsNotifSource?.let { enableCharacteristicCccd(gatt, it) }
        } else {
          _syncState.update {
            it.copy(
              isAncsConnected = true,
              statusLabel = "Terhubung iPhone ANCS",
            )
          }
        }
      }

      @Suppress("DEPRECATION")
      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
      ) {
        handleAncsCharacteristicData(gatt, characteristic.uuid, characteristic.value ?: return)
      }

      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
      ) {
        handleAncsCharacteristicData(gatt, characteristic.uuid, value)
      }
    }

  @SuppressLint("MissingPermission")
  private fun enableCharacteristicCccd(gatt: BluetoothGatt, char: BluetoothGattCharacteristic) {
    runCatching {
      gatt.setCharacteristicNotification(char, true)
      val cccd = char.getDescriptor(CCCD_UUID) ?: return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
      } else {
        @Suppress("DEPRECATION")
        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        @Suppress("DEPRECATION")
        gatt.writeDescriptor(cccd)
      }
    }
  }

  @SuppressLint("MissingPermission")
  private fun handleAncsCharacteristicData(gatt: BluetoothGatt, uuid: UUID, data: ByteArray) {
    when (uuid) {
      ANCS_NOTIFICATION_SOURCE_UUID -> {
        if (data.size < 8) return
        val eventId = data[0].toInt() and 0xFF
        val uidBytes = data.copyOfRange(4, 8)
        if (eventId == 0) {
          val cp = ancsControlPoint ?: return
          val req =
            ByteBuffer.allocate(13)
              .order(ByteOrder.LITTLE_ENDIAN)
              .put(0x00)
              .put(uidBytes)
              .put(0x00)
              .put(0x01)
              .putShort(64)
              .put(0x03)
              .putShort(180)
              .array()
          synchronized(ancsBuffer) { ancsBuffer.reset() }
          runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              gatt.writeCharacteristic(cp, req, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            } else {
              @Suppress("DEPRECATION")
              cp.value = req
              @Suppress("DEPRECATION")
              gatt.writeCharacteristic(cp)
            }
          }
        }
      }
      ANCS_DATA_SOURCE_UUID -> {
        synchronized(ancsBuffer) {
          ancsBuffer.write(data)
          parseAncsDataBuffer(ancsBuffer.toByteArray())?.let { notif ->
            ancsBuffer.reset()
            publishBluetoothNotification(notif)
          }
        }
      }
    }
  }

  private fun parseAncsDataBuffer(bytes: ByteArray): WatchNotification? {
    if (bytes.size < 8 || bytes[0].toInt() != 0x00) return null
    val uid = ByteBuffer.wrap(bytes, 1, 4).order(ByteOrder.LITTLE_ENDIAN).int
    var offset = 5
    var appId = ""
    var title = ""
    var message = ""
    var attrCount = 0

    while (offset + 3 <= bytes.size) {
      val attrId = bytes[offset].toInt() and 0xFF
      val len =
        ((bytes[offset + 1].toInt() and 0xFF) or ((bytes[offset + 2].toInt() and 0xFF) shl 8))
      offset += 3
      if (offset + len > bytes.size) return null
      val value = String(bytes, offset, len, Charsets.UTF_8)
      offset += len
      attrCount++
      when (attrId) {
        0 -> appId = value
        1 -> title = value
        3 -> message = value
      }
    }

    if (attrCount < 3) return null
    val appDisplay = mapBundleIdToAppName(appId)
    return WatchNotification(
      key = "bt_ancs_${uid}_${System.currentTimeMillis()}",
      packageName = appId.ifBlank { "com.apple.ancs" },
      appName = appDisplay,
      title = title.ifBlank { appDisplay },
      text = message.ifBlank { "Pesan baru" },
      timestampMillis = System.currentTimeMillis(),
      isClearable = true,
      isFromBluetooth = true,
    )
  }

  internal fun handleIncomingJsonPayload(rawJson: String) {
    val obj = runCatching { JSONObject(rawJson.trim()) }.getOrNull() ?: return
    when (obj.optString("type", "notif").lowercase()) {
      "media_state" -> {
        onBridgeMediaStateReceived?.invoke(
          obj.optString("title", ""),
          obj.optString("artist", ""),
          obj.optString("app", ""),
          obj.optBoolean("playing", false),
          obj.optInt("vol", 60),
        )
      }
      "media_cmd" -> {
        val cmd = obj.optString("cmd", "")
        if (cmd.isNotBlank()) {
          onBridgeMediaCommandReceived?.invoke(cmd)
        }
      }
      else -> {
        parseNotificationJson(rawJson)?.let { publishBluetoothNotification(it) }
      }
    }
  }

  fun publishBluetoothNotification(notification: WatchNotification) {
    _bluetoothNotifications.update { current ->
      val deduped = current.filterNot { it.key == notification.key }
      (listOf(notification) + deduped).take(40)
    }
    _syncState.update {
      it.copy(
        syncedCount = it.syncedCount + 1,
        statusLabel = "Notif masuk: ${notification.appName}",
      )
    }
    _incomingPopup.tryEmit(notification)
  }

  fun sendMediaCommandToPhone(cmd: String): Boolean {
    if (phoneBridgeMode) return false
    val socket = activeBridgeSocket ?: return false
    if (!socket.isConnected) return false
    val json =
      JSONObject()
        .apply {
          put("type", "media_cmd")
          put("cmd", cmd)
        }
        .toString() + "\n"
    return writeBridgePayload(json)
  }

  fun forwardMediaStateToWatch(musicState: MusicSyncState) {
    if (!phoneBridgeMode) return
    val json =
      JSONObject()
        .apply {
          put("type", "media_state")
          put("title", musicState.trackTitle)
          put("artist", musicState.artistName)
          put("app", musicState.sourceAppName)
          put("playing", musicState.isPlaying)
          put("vol", musicState.volumePercent)
        }
        .toString() + "\n"
    writeBridgePayload(json)
  }

  fun forwardNotificationToPairedWatch(notification: WatchNotification) {
    if (!phoneBridgeMode || !hasBluetoothConnectPermission()) return
    if (notification.packageName == context.packageName && !notification.key.contains("bridge_test")) {
      return
    }
    val json =
      JSONObject()
        .apply {
          put("type", "notif")
          put("id", notification.key)
          put("pkg", notification.packageName)
          put("app", notification.appName)
          put("title", notification.title)
          put("text", notification.text)
          put("ts", notification.timestampMillis)
        }
        .toString() + "\n"

    val queued = writeBridgePayload(json)
    if (queued) {
      _syncState.update {
        it.copy(
          syncedCount = it.syncedCount + 1,
          statusLabel = "Terkirim ke jam: ${notification.appName}",
        )
      }
    }
  }

  fun sendTestNotificationToWatch(): Boolean {
    if (!phoneBridgeMode || activeBridgeSocket?.isConnected != true) return false
    val testNotif =
      WatchNotification(
        key = "bridge_test_${System.currentTimeMillis()}",
        packageName = "com.whatsapp",
        appName = "WhatsApp",
        title = "Tes Sinkronisasi HP",
        text = "Notifikasi WhatsApp dari HP berhasil masuk ke jam via Bluetooth!",
        timestampMillis = System.currentTimeMillis(),
        isClearable = true,
        isFromBluetooth = true,
      )
    forwardNotificationToPairedWatch(testNotif)
    return true
  }

  private fun writeBridgePayload(line: String): Boolean {
    val socket = activeBridgeSocket ?: return false
    val out = activeBridgeOutput ?: return false
    if (!socket.isConnected) return false
    val bytes = line.toByteArray(Charsets.UTF_8)
    ioWriterExecutor.execute {
      val ok =
        runCatching {
            out.write(bytes)
            out.flush()
            true
          }
          .getOrDefault(false)
      if (!ok) {
        closeActiveBridgeSocket()
        refreshAndEnsureServers()
      }
    }
    return true
  }

  fun dismissBluetoothNotification(key: String) {
    _bluetoothNotifications.update { list -> list.filterNot { it.key == key } }
  }

  fun clearAllBluetoothNotifications() {
    _bluetoothNotifications.value = emptyList()
  }

  @SuppressLint("MissingPermission")
  private fun stopWatchServers() {
    isRunningServer.set(false)
    runCatching { rfcommServerSocket?.close() }
    rfcommServerSocket = null
    if (isAdvertising && hasBluetoothAdvertisePermission()) {
      runCatching { bleAdvertiser?.stopAdvertising(advertiseCallback) }
    }
    isAdvertising = false
    runCatching { gattServer?.close() }
    gattServer = null
    _syncState.update { it.copy(isListeningRfcomm = false, isGattServerRunning = false) }
  }

  fun release() {
    runCatching { context.unregisterReceiver(btReceiver) }
    isRunningBridgeClient.set(false)
    stopWatchServers()
    closeActiveBridgeSocket()
    disconnectAncs()
    serverExecutor.shutdownNow()
    ioWriterExecutor.shutdownNow()
  }

  companion object {
    val KRONOS_NOTIF_UUID: UUID = UUID.fromString("A1B2C3D4-E5F6-4789-ABCD-0123456789EF")
    val KRONOS_GATT_SERVICE_UUID: UUID = UUID.fromString("A1B2C3D4-E5F6-4789-ABCD-0123456789EE")
    val KRONOS_GATT_NOTIF_CHAR_UUID: UUID = UUID.fromString("A1B2C3D4-E5F6-4789-ABCD-0123456789EC")

    private val ANCS_SERVICE_UUID: UUID = UUID.fromString("7905F431-B5CE-4E99-A40F-4B1E122D00D0")
    private val ANCS_NOTIFICATION_SOURCE_UUID: UUID =
      UUID.fromString("9FBF120D-6301-42D9-8C58-25E699A21DBD")
    private val ANCS_CONTROL_POINT_UUID: UUID =
      UUID.fromString("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9")
    private val ANCS_DATA_SOURCE_UUID: UUID =
      UUID.fromString("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB")
    private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    fun parseNotificationJson(rawJson: String): WatchNotification? {
      return runCatching {
          val obj = JSONObject(rawJson.trim())
          val type = obj.optString("type", "notif").lowercase()
          if (type != "notif") return null
          val pkg = obj.optString("pkg", "com.kronos.bluetooth").ifBlank { "com.kronos.bluetooth" }
          val app = obj.optString("app", "").ifBlank { mapBundleIdToAppName(pkg) }
          val title = obj.optString("title", "").ifBlank { app }
          val text = obj.optString("text", "").ifBlank { "Notifikasi baru" }
          val ts = obj.optLong("ts", System.currentTimeMillis())
          val id = obj.optString("id", "").ifBlank { "bt_${pkg}_${ts}" }
          WatchNotification(
            key = if (id.startsWith("bt_")) id else "bt_$id",
            packageName = pkg,
            appName = app,
            title = title,
            text = text,
            timestampMillis = ts,
            isClearable = true,
            isFromBluetooth = true,
          )
        }
        .getOrNull()
    }

    fun mapBundleIdToAppName(id: String): String {
      val lower = id.lowercase()
      return when {
        lower.contains("whatsapp") -> "WhatsApp"
        lower.contains("instagram") || lower.contains("burbn") -> "Instagram"
        lower.contains("telegram") || lower.contains("telegra") -> "Telegram"
        lower.contains("tiktok") || lower.contains("musically") -> "TikTok"
        lower.contains("messenger") || lower.contains("orca") -> "Messenger"
        lower.contains("facebook") || lower.contains("katana") -> "Facebook"
        lower.contains("youtube") -> "YouTube"
        lower.contains("apple.music") -> "Apple Music"
        lower.contains("spotify") -> "Spotify"
        lower.contains("mobilesms") || lower.contains("messaging") -> "Pesan"
        lower.contains("mobilephone") || lower.contains("dialer") -> "Telepon"
        lower.contains("gmail") -> "Gmail"
        else -> id.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "HP Sync" }
      }
    }
  }
}
