package com.example.viewmodel

import android.app.Application
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.data.HealthSensorManager
import com.example.data.InstalledAppsRepository
import com.example.data.WatchPreferences
import com.example.data.WatchPreferencesRepository
import com.example.data.WatchSyncHub
import com.example.model.AppDrawerStyle
import com.example.model.BluetoothNotifSyncState
import com.example.model.HealthSnapshot
import com.example.model.MusicSyncState
import com.example.model.SystemControlState
import com.example.model.WatchAppItem
import com.example.model.WatchDestination
import com.example.model.WatchFaceStyle
import com.example.model.WatchNotification
import com.example.model.WatchPermissionStatus
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.service.BluetoothSyncForegroundService
import com.example.service.CompanionSettingsPatch
import com.example.service.WatchCompanionServer
import com.example.service.WatchNotificationListenerService
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TimerUiState(
  val timerPresetSeconds: Int = 180,
  val timerRemainingSeconds: Int = 180,
  val isTimerRunning: Boolean = false,
  val stopwatchMillis: Long = 0L,
  val isStopwatchRunning: Boolean = false,
  val laps: List<Long> = emptyList(),
)

data class WatchUiState(
  val destination: WatchDestination = WatchDestination.LOCK_SCREEN,
  val previousDestination: WatchDestination = WatchDestination.HOME,
  val nowMillis: Long = System.currentTimeMillis(),
  val preferences: WatchPreferences = WatchPreferences(),
  val enteredPin: String = "",
  val pinError: Boolean = false,
  val isFacePickerOpen: Boolean = false,
  val installedApps: List<WatchAppItem> = emptyList(),
  val appSearchQuery: String = "",
  val notifications: List<WatchNotification> = emptyList(),
  val notificationAccessEnabled: Boolean = false,
  val permissionStatus: WatchPermissionStatus = WatchPermissionStatus(),
  val showPermissionsSheet: Boolean = false,
  val activePopupNotification: WatchNotification? = null,
  val bluetoothNotifSync: BluetoothNotifSyncState = BluetoothNotifSyncState(),
  val health: HealthSnapshot = HealthSnapshot(),
  val systemControl: SystemControlState = SystemControlState(),
  val musicSync: MusicSyncState = MusicSyncState(),
  val timer: TimerUiState = TimerUiState(),
  val companionUrl: String = "",
  val showChargingPopup: Boolean = false,
  val chargingPopupPinned: Boolean = false,
  val statusBannerMessage: String? = null,
)

class WatchLauncherViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val prefsRepo = WatchPreferencesRepository(appContext)
  private val appsRepo = InstalledAppsRepository(appContext)
  private val sensorManager = HealthSensorManager(appContext)
  private val syncHub = WatchSyncHub.get(appContext)
  private val musicSyncManager = syncHub.musicSyncManager
  private val bluetoothNotifSyncManager = syncHub.bluetoothSyncManager

  private val _uiState = MutableStateFlow(WatchUiState())
  val uiState: StateFlow<WatchUiState> = _uiState.asStateFlow()

  private var heartMeasurementJob: Job? = null
  private var timerJob: Job? = null
  private var stopwatchJob: Job? = null
  private var chargingPopupJob: Job? = null
  private var notificationPopupJob: Job? = null

  private val companionServer =
    WatchCompanionServer(
      context = appContext,
      getPreferences = { _uiState.value.preferences },
      onApplySettings = ::applyCompanionPatch,
      onWallpaperSaved = { path ->
        viewModelScope.launch {
          prefsRepo.setCustomWallpaper(path)
          showBanner("Wallpaper dari HP terpasang!")
        }
      },
    )

  private val systemReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
          Intent.ACTION_BATTERY_CHANGED ->
            updateBatteryFromIntent(intent, triggerPopupOnTransition = true)
          Intent.ACTION_POWER_CONNECTED -> {
            val latestBattery =
              appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (latestBattery != null) {
              updateBatteryFromIntent(latestBattery, triggerPopupOnTransition = false)
            }
            _uiState.update { state ->
              state.copy(systemControl = state.systemControl.copy(isCharging = true))
            }
            openChargingPopup()
          }
          Intent.ACTION_POWER_DISCONNECTED -> {
            _uiState.update { state ->
              state.copy(
                systemControl = state.systemControl.copy(isCharging = false, chargingSourceLabel = "")
              )
            }
            dismissChargingPopup()
          }
          PowerManager.ACTION_POWER_SAVE_MODE_CHANGED,
          AudioManager.RINGER_MODE_CHANGED_ACTION,
          NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> refreshSystemControlState()
        }
      }
    }

  init {
    registerSystemReceiver()
    refreshSystemControlState()
    refreshPermissionsAndSensors()
    loadInstalledApps()
    observePreferences()
    observeNotifications()
    observeSensors()
    observeMusicSync()
    startClockTicker()
  }

  private fun registerSystemReceiver() {
    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_BATTERY_CHANGED)
        addAction(Intent.ACTION_POWER_CONNECTED)
        addAction(Intent.ACTION_POWER_DISCONNECTED)
        addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
      }
    val stickyBattery =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        appContext.registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
      } else {
        appContext.registerReceiver(systemReceiver, filter)
      }
    stickyBattery?.let { updateBatteryFromIntent(it, triggerPopupOnTransition = false) }
  }

  private fun updateBatteryFromIntent(intent: Intent, triggerPopupOnTransition: Boolean) {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    val isCharging =
      status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL ||
        plugged != 0
    val sourceLabel =
      when (plugged) {
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Nirkabel"
        BatteryManager.BATTERY_PLUGGED_AC -> "Adaptor AC"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
        BatteryManager.BATTERY_PLUGGED_DOCK -> "Dok"
        else -> ""
      }
    val wasCharging = _uiState.value.systemControl.isCharging
    if (level >= 0 || triggerPopupOnTransition) {
      val percent =
        if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100)
        else _uiState.value.systemControl.batteryPercent
      _uiState.update { state ->
        state.copy(
          systemControl =
            state.systemControl.copy(
              batteryPercent = percent,
              isCharging = isCharging,
              chargingSourceLabel = if (isCharging) sourceLabel else "",
            )
        )
      }
      if (triggerPopupOnTransition) {
        if (!wasCharging && isCharging) {
          openChargingPopup()
        } else if (wasCharging && !isCharging) {
          dismissChargingPopup()
        }
      }
    }
  }

  fun refreshSystemControlState() {
    val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val activeNetwork = cm.activeNetwork
    val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

    val btEnabled =
      runCatching {
          val bm = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
          bm?.adapter?.isEnabled == true
        }
        .getOrDefault(false)

    val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val dndEnabled =
      nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

    val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    val systemPowerSave = pm.isPowerSaveMode

    val notifAccess = WatchNotificationListenerService.isNotificationAccessEnabled(appContext)
    val dndPolicyAccess = nm.isNotificationPolicyAccessGranted

    val postNotifGranted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    val bluetoothGranted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
          PackageManager.PERMISSION_GRANTED &&
          ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    val bodySensorsGranted =
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.BODY_SENSORS) ==
        PackageManager.PERMISSION_GRANTED
    val activityGranted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACTIVITY_RECOGNITION) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }

    val permStatus =
      WatchPermissionStatus(
        postNotificationsGranted = postNotifGranted,
        bluetoothGranted = bluetoothGranted,
        bodySensorsGranted = bodySensorsGranted,
        activityRecognitionGranted = activityGranted,
        notificationAccessEnabled = notifAccess,
        dndPolicyAccessEnabled = dndPolicyAccess,
      )

    bluetoothNotifSyncManager.refreshAndEnsureServers()

    _uiState.update { state ->
      state.copy(
        notificationAccessEnabled = notifAccess,
        permissionStatus = permStatus,
        systemControl =
          state.systemControl.copy(
            isWifiConnected = wifiConnected,
            isBluetoothEnabled = btEnabled,
            isDndEnabled = dndEnabled,
            isSystemPowerSave = systemPowerSave,
          ),
      )
    }
  }

  fun refreshPermissionsAndSensors() {
    val hasSteps = sensorManager.hasStepPermission()
    val hasHeart = sensorManager.hasHeartPermission()
    _uiState.update { state ->
      state.copy(
        health =
          state.health.copy(
            stepSensorAvailable = sensorManager.isStepSensorAvailable,
            stepPermissionGranted = hasSteps,
            heartSensorAvailable = sensorManager.isHeartSensorAvailable,
            heartPermissionGranted = hasHeart,
          )
      )
    }
    if (hasSteps) {
      sensorManager.startStepTracking(_uiState.value.preferences.powerSaverEnabled)
    }
  }

  fun loadInstalledApps() {
    viewModelScope.launch {
      val apps = appsRepo.loadAllApps()
      _uiState.update { it.copy(installedApps = apps) }
    }
  }

  private fun observePreferences() {
    viewModelScope.launch {
      prefsRepo.preferencesFlow.collect { prefs ->
        val wasPowerSaver = _uiState.value.preferences.powerSaverEnabled
        _uiState.update { state ->
          state.copy(
            preferences = prefs,
            health =
              state.health.copy(
                stepGoal = prefs.stepGoal,
                heartRateBpm =
                  if (state.health.heartRateBpm == 0) prefs.lastHeartRateBpm
                  else state.health.heartRateBpm,
                lastHeartMeasureMillis =
                  if (state.health.lastHeartMeasureMillis == 0L) prefs.lastHeartRateTimestamp
                  else state.health.lastHeartMeasureMillis,
              ),
          )
        }
        bluetoothNotifSyncManager.setPhoneBridgeMode(prefs.phoneBridgeModeEnabled)
        if (prefs.phoneBridgeModeEnabled) {
          BluetoothSyncForegroundService.startIfPermitted(appContext)
        } else {
          BluetoothSyncForegroundService.stop(appContext)
        }
        if (wasPowerSaver != prefs.powerSaverEnabled && sensorManager.hasStepPermission()) {
          sensorManager.restartStepTracking(prefs.powerSaverEnabled)
        }
      }
    }
  }

  private fun observeNotifications() {
    viewModelScope.launch {
      combine(
          WatchNotificationListenerService.notifications,
          bluetoothNotifSyncManager.bluetoothNotifications,
        ) { localList, btList ->
          (btList + localList)
            .distinctBy { it.key }
            .sortedByDescending { it.timestampMillis }
        }
        .collect { merged ->
          _uiState.update { it.copy(notifications = merged) }
        }
    }
    viewModelScope.launch {
      WatchNotificationListenerService.incomingNotifications.collect { notif ->
        // Forwarding in Bridge Mode is handled directly in background by WatchNotificationListenerService -> WatchSyncHub.
        if (!_uiState.value.preferences.phoneBridgeModeEnabled) {
          showNotificationPopup(notif)
        }
      }
    }
    viewModelScope.launch {
      bluetoothNotifSyncManager.incomingPopup.collect { btNotif ->
        showNotificationPopup(btNotif)
      }
    }
    viewModelScope.launch {
      bluetoothNotifSyncManager.syncState.collect { btSync ->
        _uiState.update { it.copy(bluetoothNotifSync = btSync) }
      }
    }
  }

  private fun observeSensors() {
    viewModelScope.launch {
      sensorManager.rawStepCounter.collect { raw ->
        if (raw != null) {
          val todaySteps = prefsRepo.resolveTodaySteps(raw)
          _uiState.update { it.copy(health = it.health.copy(stepsToday = todaySteps)) }
        }
      }
    }
    viewModelScope.launch {
      sensorManager.detectedStepDelta.collect { delta ->
        if (delta > 0) {
          _uiState.update { it.copy(health = it.health.copy(stepsToday = delta)) }
        }
      }
    }
    viewModelScope.launch {
      sensorManager.liveHeartRate.collect { bpm ->
        if (bpm != null) {
          val now = System.currentTimeMillis()
          prefsRepo.saveLastHeartRate(bpm, now)
          _uiState.update { state ->
            val updatedHistory = (state.health.heartHistory + bpm).takeLast(10)
            state.copy(
              health =
                state.health.copy(
                  heartRateBpm = bpm,
                  lastHeartMeasureMillis = now,
                  heartHistory = updatedHistory,
                  heartStatusMessage = "Pembacaan sensor aktif",
                )
            )
          }
        }
      }
    }
  }

  private fun observeMusicSync() {
    viewModelScope.launch {
      musicSyncManager.state.collect { syncState ->
        _uiState.update { it.copy(musicSync = syncState) }
      }
    }
    viewModelScope.launch {
      WatchNotificationListenerService.activeMediaToken.collect { token ->
        musicSyncManager.onMediaTokenFromNotification(token)
      }
    }
  }

  private fun startClockTicker() {
    viewModelScope.launch {
      while (isActive) {
        _uiState.update { it.copy(nowMillis = System.currentTimeMillis()) }
        val intervalMs = if (_uiState.value.preferences.powerSaverEnabled) 15_000L else 1_000L
        delay(intervalMs)
      }
    }
  }

  fun navigateTo(destination: WatchDestination) {
    _uiState.update { state ->
      if (state.destination == destination) state
      else
        state.copy(
          previousDestination = state.destination,
          destination = destination,
          isFacePickerOpen = false,
        )
    }
  }

  fun lockWatch() {
    hapticTick()
    _uiState.update {
      it.copy(
        previousDestination = it.destination,
        destination = WatchDestination.LOCK_SCREEN,
        enteredPin = "",
        pinError = false,
        isFacePickerOpen = false,
      )
    }
  }

  fun unlockDirect() {
    hapticTick()
    navigateTo(WatchDestination.HOME)
    maybePromptPermissionsOnUnlock()
  }

  fun onPinDigit(digit: Char) {
    val current = _uiState.value
    if (current.enteredPin.length >= 4) return
    hapticTick()
    val updated = current.enteredPin + digit
    if (updated.length == 4) {
      if (updated == current.preferences.pinCode) {
        _uiState.update { it.copy(enteredPin = "", pinError = false) }
        navigateTo(WatchDestination.HOME)
        maybePromptPermissionsOnUnlock()
      } else {
        hapticError()
        _uiState.update { it.copy(enteredPin = updated, pinError = true) }
        viewModelScope.launch {
          delay(450)
          _uiState.update { it.copy(enteredPin = "", pinError = false) }
        }
      }
    } else {
      _uiState.update { it.copy(enteredPin = updated, pinError = false) }
    }
  }

  fun onPinBackspace() {
    hapticTick()
    _uiState.update {
      it.copy(enteredPin = it.enteredPin.dropLast(1), pinError = false)
    }
  }

  fun toggleFacePicker(open: Boolean) {
    _uiState.update { it.copy(isFacePickerOpen = open) }
  }

  fun selectWatchFace(style: WatchFaceStyle) {
    hapticTick()
    viewModelScope.launch { prefsRepo.setWatchFaceStyle(style) }
    _uiState.update { it.copy(isFacePickerOpen = false) }
  }

  fun cycleWatchFace(delta: Int) {
    val faces = WatchFaceStyle.entries
    val currentIdx = faces.indexOf(_uiState.value.preferences.watchFaceStyle)
    val nextIdx = (currentIdx + delta + faces.size) % faces.size
    hapticTick()
    viewModelScope.launch { prefsRepo.setWatchFaceStyle(faces[nextIdx]) }
  }

  fun setAppDrawerStyle(style: AppDrawerStyle) {
    hapticTick()
    viewModelScope.launch { prefsRepo.setAppDrawerStyle(style) }
  }

  fun setUseWatchStyleIcons(enabled: Boolean) {
    hapticTick()
    viewModelScope.launch { prefsRepo.setUseWatchStyleIcons(enabled) }
  }

  fun openWallpaperCompanion() {
    hapticTick()
    navigateTo(WatchDestination.WALLPAPER_COMPANION)
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
      val url = companionServer.start(viewModelScope)
      _uiState.update { it.copy(companionUrl = url) }
    }
  }

  fun closeWallpaperCompanion() {
    navigateTo(WatchDestination.HOME)
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
      companionServer.stop()
    }
  }

  fun importLocalWallpaperUri(uri: Uri) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
      val savedPath =
        runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
              val decoded = BitmapFactory.decodeStream(stream) ?: return@use null
              val outFile = File(appContext.filesDir, "custom_wallpaper.jpg")
              FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 90, fos)
              }
              decoded.recycle()
              outFile.absolutePath
            }
          }
          .getOrNull()
      if (savedPath != null) {
        prefsRepo.setCustomWallpaper(savedPath)
        showBanner("Wallpaper berhasil dipasang!")
        navigateTo(WatchDestination.HOME)
      } else {
        showBanner("Gagal memuat foto")
      }
    }
  }

  private fun applyCompanionPatch(patch: CompanionSettingsPatch) {
    viewModelScope.launch {
      patch.watchFaceStyle?.let { prefsRepo.setWatchFaceStyle(it) }
      patch.appDrawerStyle?.let { prefsRepo.setAppDrawerStyle(it) }
      patch.useWatchStyleIcons?.let { prefsRepo.setUseWatchStyleIcons(it) }
      patch.powerSaverEnabled?.let { prefsRepo.setPowerSaverEnabled(it) }
      patch.pinLockEnabled?.let { prefsRepo.setPinLockEnabled(it) }
      patch.stepGoal?.let { prefsRepo.setStepGoal(it) }
      showBanner("Setelan diperbarui dari HP")
    }
  }

  fun updateAppSearchQuery(query: String) {
    _uiState.update { it.copy(appSearchQuery = query) }
  }

  fun onAppClicked(app: WatchAppItem) {
    hapticTick()
    if (app.builtInDestination != null) {
      navigateTo(app.builtInDestination)
    } else {
      val launched = appsRepo.launchExternalApp(app)
      if (!launched) {
        showBanner("Aplikasi tidak dapat dibuka")
      }
    }
  }

  fun togglePowerSaver() {
    hapticTick()
    val next = !_uiState.value.preferences.powerSaverEnabled
    viewModelScope.launch { prefsRepo.setPowerSaverEnabled(next) }
    showBanner(if (next) "Mode Hemat Baterai aktif" else "Mode Hemat Baterai nonaktif")
  }

  fun setPinLockEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setPinLockEnabled(enabled) }
  }

  fun updatePinCode(newPin: String) {
    viewModelScope.launch {
      prefsRepo.setPinCode(newPin)
      showBanner("PIN diperbarui")
    }
  }

  fun updateStepGoal(goal: Int) {
    viewModelScope.launch { prefsRepo.setStepGoal(goal) }
  }

  fun refreshMusicSync() {
    musicSyncManager.refreshAll()
  }

  fun connectBluetoothRemote() {
    hapticTick()
    val message = musicSyncManager.connectBluetoothRemote()
    showBanner(message)
  }

  fun onMusicPlayPause() {
    hapticTick()
    val result = musicSyncManager.togglePlayPause()
    result.hintMessage?.let { showBanner(it) }
  }

  fun onMusicNext() {
    hapticTick()
    val result = musicSyncManager.skipNext()
    result.hintMessage?.let { showBanner(it) }
  }

  fun onMusicPrevious() {
    hapticTick()
    val result = musicSyncManager.skipPrevious()
    result.hintMessage?.let { showBanner(it) }
  }

  fun onMusicVolumeUp() {
    hapticTick()
    musicSyncManager.volumeUp()
  }

  fun onMusicVolumeDown() {
    hapticTick()
    musicSyncManager.volumeDown()
  }

  fun toggleFlashlight() {
    hapticTick()
    val next = !_uiState.value.systemControl.isFlashlightOn
    var hardwareChanged = false
    runCatching {
      val camManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
      val torchCamId =
        camManager.cameraIdList.firstOrNull { id ->
          camManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ==
            true
        }
      if (torchCamId != null) {
        camManager.setTorchMode(torchCamId, next)
        hardwareChanged = true
      }
    }
    _uiState.update {
      it.copy(systemControl = it.systemControl.copy(isFlashlightOn = next))
    }
    if (next && !hardwareChanged) {
      navigateTo(WatchDestination.FLASHLIGHT)
    }
  }

  fun setBrightness(value: Float) {
    val clamped = value.coerceIn(0.1f, 1f)
    _uiState.update {
      it.copy(systemControl = it.systemControl.copy(screenBrightness = clamped))
    }
  }

  fun toggleDndIfPermitted(): Boolean {
    val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return if (nm.isNotificationPolicyAccessGranted) {
      val nextDnd = !_uiState.value.systemControl.isDndEnabled
      nm.setInterruptionFilter(
        if (nextDnd) NotificationManager.INTERRUPTION_FILTER_PRIORITY
        else NotificationManager.INTERRUPTION_FILTER_ALL
      )
      refreshSystemControlState()
      true
    } else {
      false
    }
  }

  fun dismissNotification(key: String) {
    hapticTick()
    if (key.startsWith("bt_")) {
      bluetoothNotifSyncManager.dismissBluetoothNotification(key)
    } else {
      WatchNotificationListenerService.dismissNotification(key)
    }
  }

  fun clearAllNotifications() {
    hapticTick()
    bluetoothNotifSyncManager.clearAllBluetoothNotifications()
    WatchNotificationListenerService.clearAllClearable()
  }

  fun sendTestNotification(): Boolean {
    hapticTick()
    return WatchNotificationListenerService.postWatchTestNotification(appContext)
  }

  fun maybePromptPermissionsOnUnlock() {
    val state = _uiState.value
    if (!state.preferences.onboardingPermissionsDismissed && !state.permissionStatus.allEssentialGranted) {
      _uiState.update { it.copy(showPermissionsSheet = true) }
    }
  }

  fun openPermissionsSheet() {
    hapticTick()
    refreshSystemControlState()
    _uiState.update { it.copy(showPermissionsSheet = true) }
  }

  fun dismissPermissionsSheet(rememberDismissed: Boolean = true) {
    hapticTick()
    _uiState.update { it.copy(showPermissionsSheet = false) }
    if (rememberDismissed) {
      viewModelScope.launch { prefsRepo.setOnboardingPermissionsDismissed(true) }
    }
  }

  fun setPhoneBridgeMode(enabled: Boolean) {
    hapticTick()
    viewModelScope.launch { prefsRepo.setPhoneBridgeModeEnabled(enabled) }
    bluetoothNotifSyncManager.setPhoneBridgeMode(enabled)
    if (enabled) {
      BluetoothSyncForegroundService.startIfPermitted(appContext)
      if (!_uiState.value.notificationAccessEnabled) {
        showBanner("Bridge aktif: izinkan Akses Notifikasi HP!")
      } else {
        showBanner("Mode Bridge HP aktif: notif & musik disinkron")
      }
    } else {
      BluetoothSyncForegroundService.stop(appContext)
      showBanner("Mode Jam aktif: siap terima notif dari HP")
    }
  }

  fun sendBridgeTestNotification() {
    hapticTick()
    val sent = bluetoothNotifSyncManager.sendTestNotificationToWatch()
    if (sent) {
      showBanner("Tes notif dikirim ke Jam via Bluetooth!")
    } else {
      showBanner("Jam belum tersambung BT socket. Buka Kronos di Jam dulu.")
    }
  }

  fun refreshBluetoothNotifSync() {
    bluetoothNotifSyncManager.refreshAndEnsureServers()
  }

  fun showNotificationPopup(notification: WatchNotification) {
    if (_uiState.value.systemControl.isDndEnabled) return
    vibratePattern(longArrayOf(0L, 18L, 45L, 24L))
    _uiState.update { it.copy(activePopupNotification = notification) }
    notificationPopupJob?.cancel()
    notificationPopupJob =
      viewModelScope.launch {
        delay(5_500L)
        _uiState.update { state ->
          if (state.activePopupNotification?.key == notification.key) {
            state.copy(activePopupNotification = null)
          } else {
            state
          }
        }
      }
  }

  fun dismissNotificationPopup() {
    notificationPopupJob?.cancel()
    _uiState.update { it.copy(activePopupNotification = null) }
  }

  fun openNotificationFromPopup(notification: WatchNotification) {
    dismissNotificationPopup()
    val openedIntent = runCatching { notification.contentIntent?.send(); true }.getOrDefault(false)
    if (!openedIntent) {
      navigateTo(WatchDestination.NOTIFICATIONS)
    }
  }

  fun startHeartRateMeasurement() {
    refreshPermissionsAndSensors()
    val state = _uiState.value.health
    if (!state.heartPermissionGranted) {
      showBanner("Izinkan sensor tubuh terlebih dahulu")
      return
    }
    if (!state.heartSensorAvailable) {
      _uiState.update {
        it.copy(
          health =
            it.health.copy(
              isMeasuringHeart = false,
              heartStatusMessage = "Sensor detak jantung PPG tidak ditemukan di perangkat ini.",
            )
        )
      }
      return
    }
    hapticTick()
    val started = sensorManager.startHeartRateMeasurement()
    if (started) {
      _uiState.update {
        it.copy(
          health =
            it.health.copy(
              isMeasuringHeart = true,
              heartStatusMessage = "Tempelkan jam di pergelangan…",
            )
        )
      }
      heartMeasurementJob?.cancel()
      heartMeasurementJob =
        viewModelScope.launch {
          delay(15_000L)
          stopHeartRateMeasurement()
        }
    }
  }

  fun stopHeartRateMeasurement() {
    heartMeasurementJob?.cancel()
    sensorManager.stopHeartRateMeasurement()
    _uiState.update {
      it.copy(
        health =
          it.health.copy(
            isMeasuringHeart = false,
            heartStatusMessage =
              if (it.health.heartRateBpm > 0) "Selesai diukur" else "Tidak ada sinyal PPG",
          )
      )
    }
  }

  // Timer & Stopwatch controls
  fun setTimerPreset(seconds: Int) {
    hapticTick()
    timerJob?.cancel()
    _uiState.update {
      it.copy(
        timer =
          it.timer.copy(
            timerPresetSeconds = seconds,
            timerRemainingSeconds = seconds,
            isTimerRunning = false,
          )
      )
    }
  }

  fun toggleTimerRunning() {
    hapticTick()
    val current = _uiState.value.timer
    if (current.isTimerRunning) {
      timerJob?.cancel()
      _uiState.update { it.copy(timer = it.timer.copy(isTimerRunning = false)) }
    } else {
      val startFrom =
        if (current.timerRemainingSeconds <= 0) current.timerPresetSeconds
        else current.timerRemainingSeconds
      _uiState.update {
        it.copy(
          timer = it.timer.copy(timerRemainingSeconds = startFrom, isTimerRunning = true)
        )
      }
      timerJob?.cancel()
      timerJob =
        viewModelScope.launch {
          while (isActive && _uiState.value.timer.timerRemainingSeconds > 0) {
            delay(1000L)
            val next = (_uiState.value.timer.timerRemainingSeconds - 1).coerceAtLeast(0)
            _uiState.update {
              it.copy(
                timer =
                  it.timer.copy(
                    timerRemainingSeconds = next,
                    isTimerRunning = next > 0,
                  )
              )
            }
            if (next == 0) {
              hapticError()
              showBanner("Timer selesai!")
            }
          }
        }
    }
  }

  fun toggleStopwatch() {
    hapticTick()
    val running = _uiState.value.timer.isStopwatchRunning
    if (running) {
      stopwatchJob?.cancel()
      _uiState.update { it.copy(timer = it.timer.copy(isStopwatchRunning = false)) }
    } else {
      _uiState.update { it.copy(timer = it.timer.copy(isStopwatchRunning = true)) }
      stopwatchJob?.cancel()
      stopwatchJob =
        viewModelScope.launch {
          var lastTick = System.currentTimeMillis()
          while (isActive) {
            delay(50L)
            val now = System.currentTimeMillis()
            val delta = now - lastTick
            lastTick = now
            _uiState.update {
              it.copy(
                timer = it.timer.copy(stopwatchMillis = it.timer.stopwatchMillis + delta)
              )
            }
          }
        }
    }
  }

  fun lapOrResetStopwatch() {
    hapticTick()
    val current = _uiState.value.timer
    if (current.isStopwatchRunning) {
      _uiState.update {
        it.copy(timer = it.timer.copy(laps = (listOf(current.stopwatchMillis) + it.timer.laps).take(6)))
      }
    } else {
      _uiState.update {
        it.copy(timer = it.timer.copy(stopwatchMillis = 0L, laps = emptyList()))
      }
    }
  }

  private fun showBanner(message: String) {
    _uiState.update { it.copy(statusBannerMessage = message) }
    viewModelScope.launch {
      delay(2200L)
      _uiState.update {
        if (it.statusBannerMessage == message) it.copy(statusBannerMessage = null) else it
      }
    }
  }

  fun openChargingPopup() {
    vibratePattern(longArrayOf(0L, 20L, 65L, 38L))
    _uiState.update { it.copy(showChargingPopup = true, chargingPopupPinned = false) }
    scheduleChargingAutoDismiss()
  }

  fun dismissChargingPopup() {
    chargingPopupJob?.cancel()
    _uiState.update { it.copy(showChargingPopup = false, chargingPopupPinned = false) }
  }

  fun toggleChargingPopupPinned() {
    hapticTick()
    val nextPinned = !_uiState.value.chargingPopupPinned
    _uiState.update { it.copy(chargingPopupPinned = nextPinned) }
    if (nextPinned) {
      chargingPopupJob?.cancel()
    } else {
      scheduleChargingAutoDismiss()
    }
  }

  private fun scheduleChargingAutoDismiss() {
    chargingPopupJob?.cancel()
    chargingPopupJob =
      viewModelScope.launch {
        delay(5_500L)
        if (!_uiState.value.chargingPopupPinned) {
          _uiState.update { it.copy(showChargingPopup = false) }
        }
      }
  }

  private fun hapticTick() {
    vibrate(18L)
  }

  private fun hapticError() {
    vibrate(70L)
  }

  private fun vibratePattern(timings: LongArray) {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
      } else {
        @Suppress("DEPRECATION")
        val v = appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          v.vibrate(VibrationEffect.createWaveform(timings, -1))
        } else {
          @Suppress("DEPRECATION")
          v.vibrate(timings, -1)
        }
      }
    }
  }

  private fun vibrate(ms: Long) {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator.vibrate(
          VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        )
      } else {
        @Suppress("DEPRECATION")
        val v = appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
          @Suppress("DEPRECATION")
          v.vibrate(ms)
        }
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    runCatching { appContext.unregisterReceiver(systemReceiver) }
    companionServer.stop()
    sensorManager.stopStepTracking()
    sensorManager.stopHeartRateMeasurement()
  }
}
