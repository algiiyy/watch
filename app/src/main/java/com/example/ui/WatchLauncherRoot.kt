package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.model.WatchDestination
import com.example.ui.components.ChargingPopupOverlay
import com.example.ui.components.NotificationPopupOverlay
import com.example.ui.components.PermissionsSetupOverlay
import com.example.ui.components.buildRequiredRuntimePermissions
import com.example.ui.screens.AppLauncherScreen
import com.example.ui.screens.ControlCenterScreen
import com.example.ui.screens.FlashlightScreen
import com.example.ui.screens.HealthScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TimerStopwatchScreen
import com.example.ui.screens.WallpaperCompanionScreen
import com.example.ui.screens.WatchFaceHomeScreen
import com.example.ui.theme.KronosWatchTheme
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchMetrics
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.viewmodel.WatchLauncherViewModel
import com.example.viewmodel.WatchUiState
import kotlin.math.abs

@Composable
fun WatchLauncherRoot(
  state: WatchUiState,
  viewModel: WatchLauncherViewModel,
  modifier: Modifier = Modifier,
) {
  // Always render directly in native smartwatch scale (fullscreen edge-to-edge without phone frame)
  BoxWithConstraints(
    modifier = modifier.fillMaxSize().background(WatchBlack).safeDrawingPadding(),
    contentAlignment = Alignment.Center,
  ) {
    val widthScale = maxWidth / 184.dp
    val heightScale = maxHeight / 227.dp
    val resolvedScale = minOf(widthScale, heightScale).coerceIn(0.88f, 2.2f)
    val metrics =
      WatchMetrics(
        widthDp = maxWidth,
        heightDp = maxHeight,
        scale = resolvedScale,
        isCompactWatch = true,
      )

    KronosWatchTheme(
      powerSaverMode = state.preferences.powerSaverEnabled,
      watchMetrics = metrics,
    ) {
      WatchScreenHost(state = state, viewModel = viewModel)
    }
  }
}

@Composable
private fun WatchScreenHost(
  state: WatchUiState,
  viewModel: WatchLauncherViewModel,
) {
  var dragX by remember { mutableFloatStateOf(0f) }
  var dragY by remember { mutableFloatStateOf(0f) }
  var hasLaunchedInitialPermissions by rememberSaveable { mutableStateOf(false) }

  val runtimePermissionsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshSystemControlState()
      viewModel.refreshPermissionsAndSensors()
      viewModel.refreshMusicSync()
      viewModel.refreshBluetoothNotifSync()
    }

  LaunchedEffect(state.preferences.onboardingPermissionsDismissed) {
    if (!hasLaunchedInitialPermissions &&
      !state.preferences.onboardingPermissionsDismissed &&
      !state.permissionStatus.allRuntimeGranted
    ) {
      hasLaunchedInitialPermissions = true
      val perms = buildRequiredRuntimePermissions()
      if (perms.isNotEmpty()) {
        runtimePermissionsLauncher.launch(perms)
      }
    }
  }

  val homeSwipeModifier =
    if (state.destination == WatchDestination.HOME && !state.isFacePickerOpen) {
      Modifier.pointerInput(Unit) {
        detectDragGestures(
          onDragStart = {
            dragX = 0f
            dragY = 0f
          },
          onDragEnd = {
            val threshold = 42f
            if (abs(dragY) > abs(dragX)) {
              if (dragY > threshold) {
                viewModel.navigateTo(WatchDestination.NOTIFICATIONS)
              } else if (dragY < -threshold) {
                viewModel.navigateTo(WatchDestination.CONTROL_CENTER)
              }
            } else {
              if (dragX < -threshold) {
                viewModel.navigateTo(WatchDestination.APP_LAUNCHER)
              } else if (dragX > threshold) {
                viewModel.navigateTo(WatchDestination.HEALTH)
              }
            }
            dragX = 0f
            dragY = 0f
          },
          onDragCancel = {
            dragX = 0f
            dragY = 0f
          },
          onDrag = { _, dragAmount ->
            dragX += dragAmount.x
            dragY += dragAmount.y
          },
        )
      }
    } else {
      Modifier
    }

  Box(modifier = Modifier.fillMaxSize().background(WatchBlack).then(homeSwipeModifier)) {
    AnimatedContent(
      targetState = state.destination,
      transitionSpec = {
        watchTransitionSpec(
          from = initialState,
          to = targetState,
          reducedMotion = state.preferences.powerSaverEnabled,
        )
      },
      label = "watch_screen_transition",
      modifier = Modifier.fillMaxSize(),
    ) { dest ->
      when (dest) {
        WatchDestination.LOCK_SCREEN ->
          LockScreen(
            nowMillis = state.nowMillis,
            batteryPercent = state.systemControl.batteryPercent,
            isCharging = state.systemControl.isCharging,
            unreadCount = state.notifications.size,
            pinLockEnabled = state.preferences.pinLockEnabled,
            enteredPin = state.enteredPin,
            pinError = state.pinError,
            powerSaverMode = state.preferences.powerSaverEnabled,
            onUnlockDirect = viewModel::unlockDirect,
            onPinDigit = viewModel::onPinDigit,
            onPinBackspace = viewModel::onPinBackspace,
            onOpenChargingPopup = viewModel::openChargingPopup,
          )

        WatchDestination.HOME ->
          WatchFaceHomeScreen(
            nowMillis = state.nowMillis,
            faceStyle = state.preferences.watchFaceStyle,
            customWallpaperPath = state.preferences.customWallpaperPath,
            wallpaperUpdatedAt = state.preferences.wallpaperUpdatedAt,
            powerSaverMode = state.preferences.powerSaverEnabled,
            isFacePickerOpen = state.isFacePickerOpen,
            unreadCount = state.notifications.size,
            health = state.health,
            systemControl = state.systemControl,
            onNavigate = viewModel::navigateTo,
            onToggleFacePicker = viewModel::toggleFacePicker,
            onSelectWatchFace = viewModel::selectWatchFace,
            onOpenWallpaperCompanion = viewModel::openWallpaperCompanion,
          )

        WatchDestination.APP_LAUNCHER ->
          AppLauncherScreen(
            nowMillis = state.nowMillis,
            apps = state.installedApps,
            drawerStyle = state.preferences.appDrawerStyle,
            useWatchStyleIcons = state.preferences.useWatchStyleIcons,
            searchQuery = state.appSearchQuery,
            powerSaverMode = state.preferences.powerSaverEnabled,
            onSearchQueryChange = viewModel::updateAppSearchQuery,
            onToggleDrawerStyle = viewModel::setAppDrawerStyle,
            onAppClick = viewModel::onAppClicked,
            onBack = { viewModel.navigateTo(WatchDestination.HOME) },
          )

        WatchDestination.NOTIFICATIONS ->
          NotificationsScreen(
            nowMillis = state.nowMillis,
            notifications = state.notifications,
            notificationAccessEnabled = state.notificationAccessEnabled,
            bluetoothNotifSync = state.bluetoothNotifSync,
            onDismissNotification = viewModel::dismissNotification,
            onClearAll = viewModel::clearAllNotifications,
            onSendTestNotification = viewModel::sendTestNotification,
            onRefreshAccess = viewModel::refreshSystemControlState,
            onBack = { viewModel.navigateTo(WatchDestination.HOME) },
          )

        WatchDestination.CONTROL_CENTER ->
          ControlCenterScreen(
            nowMillis = state.nowMillis,
            systemControl = state.systemControl,
            musicSync = state.musicSync,
            powerSaverMode = state.preferences.powerSaverEnabled,
            onTogglePowerSaver = viewModel::togglePowerSaver,
            onToggleFlashlight = viewModel::toggleFlashlight,
            onToggleDnd = viewModel::toggleDndIfPermitted,
            onBrightnessChange = viewModel::setBrightness,
            onLockWatch = viewModel::lockWatch,
            onNavigate = viewModel::navigateTo,
            onRefreshSystemState = viewModel::refreshSystemControlState,
            onRefreshMusicSync = viewModel::refreshMusicSync,
            onConnectBluetoothRemote = viewModel::connectBluetoothRemote,
            onMusicPlayPause = viewModel::onMusicPlayPause,
            onMusicNext = viewModel::onMusicNext,
            onMusicPrevious = viewModel::onMusicPrevious,
            onMusicVolumeUp = viewModel::onMusicVolumeUp,
            onMusicVolumeDown = viewModel::onMusicVolumeDown,
            onOpenChargingPopup = viewModel::openChargingPopup,
            onBack = { viewModel.navigateTo(WatchDestination.HOME) },
          )

        WatchDestination.HEALTH ->
          HealthScreen(
            nowMillis = state.nowMillis,
            health = state.health,
            powerSaverMode = state.preferences.powerSaverEnabled,
            onPermissionsUpdated = viewModel::refreshPermissionsAndSensors,
            onStartHeartMeasure = viewModel::startHeartRateMeasurement,
            onStopHeartMeasure = viewModel::stopHeartRateMeasurement,
            onBack = { viewModel.navigateTo(WatchDestination.HOME) },
          )

        WatchDestination.SETTINGS ->
          SettingsScreen(
            nowMillis = state.nowMillis,
            preferences = state.preferences,
            bluetoothNotifSync = state.bluetoothNotifSync,
            notificationAccessEnabled = state.notificationAccessEnabled,
            onSelectWatchFace = viewModel::selectWatchFace,
            onSelectDrawerStyle = viewModel::setAppDrawerStyle,
            onSetUseWatchStyleIcons = viewModel::setUseWatchStyleIcons,
            onOpenWallpaperCompanion = viewModel::openWallpaperCompanion,
            onOpenPermissionsSetup = viewModel::openPermissionsSheet,
            onSetPhoneBridgeMode = viewModel::setPhoneBridgeMode,
            onSendBridgeTest = viewModel::sendBridgeTestNotification,
            onTogglePowerSaver = viewModel::togglePowerSaver,
            onSetPinLockEnabled = viewModel::setPinLockEnabled,
            onSetPinCode = viewModel::updatePinCode,
            onSetStepGoal = viewModel::updateStepGoal,
            onBack = { viewModel.navigateTo(WatchDestination.HOME) },
          )

        WatchDestination.TIMER ->
          TimerStopwatchScreen(
            nowMillis = state.nowMillis,
            timerState = state.timer,
            onSelectPreset = viewModel::setTimerPreset,
            onToggleTimer = viewModel::toggleTimerRunning,
            onToggleStopwatch = viewModel::toggleStopwatch,
            onLapOrResetStopwatch = viewModel::lapOrResetStopwatch,
            onBack = { viewModel.navigateTo(WatchDestination.HOME) },
          )

        WatchDestination.FLASHLIGHT ->
          FlashlightScreen(
            onBack = {
              if (state.systemControl.isFlashlightOn) {
                viewModel.toggleFlashlight()
              }
              viewModel.navigateTo(WatchDestination.CONTROL_CENTER)
            }
          )

        WatchDestination.WALLPAPER_COMPANION ->
          WallpaperCompanionScreen(
            nowMillis = state.nowMillis,
            companionUrl = state.companionUrl,
            hasCustomWallpaper = state.preferences.customWallpaperPath.isNotBlank(),
            onPickLocalImage = viewModel::importLocalWallpaperUri,
            onBack = viewModel::closeWallpaperCompanion,
          )
      }
    }

    // Apple Watch-style Charging Pop-up Overlay
    ChargingPopupOverlay(
      visible = state.showChargingPopup,
      nowMillis = state.nowMillis,
      batteryPercent = state.systemControl.batteryPercent,
      chargingSourceLabel = state.systemControl.chargingSourceLabel,
      isPinned = state.chargingPopupPinned,
      powerSaverMode = state.preferences.powerSaverEnabled,
      onTogglePin = viewModel::toggleChargingPopupPinned,
      onDismiss = viewModel::dismissChargingPopup,
    )

    // Apple Watch-style Smooth Slide-Up Notification Pop-up Overlay
    NotificationPopupOverlay(
      notification = state.activePopupNotification,
      powerSaverMode = state.preferences.powerSaverEnabled,
      onOpenNotification = viewModel::openNotificationFromPopup,
      onDismiss = viewModel::dismissNotificationPopup,
    )

    // First-launch & Settings Permissions Setup Overlay
    PermissionsSetupOverlay(
      visible = state.showPermissionsSheet,
      status = state.permissionStatus,
      powerSaverMode = state.preferences.powerSaverEnabled,
      onRequestRuntimePermissions = {
        val perms = buildRequiredRuntimePermissions()
        if (perms.isNotEmpty()) {
          runtimePermissionsLauncher.launch(perms)
        }
      },
      onDismiss = { viewModel.dismissPermissionsSheet(rememberDismissed = true) },
    )

    // Floating status toast pill inside the watch frame
    AnimatedVisibility(
      visible = state.statusBannerMessage != null,
      enter = fadeIn(tween(150)) + slideInVertically { -it },
      exit = fadeOut(tween(150)) + slideOutVertically { -it },
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
    ) {
      state.statusBannerMessage?.let { msg ->
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(WatchSurfaceElevated.copy(alpha = 0.94f))
              .border(1.dp, WatchCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
              .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.labelSmall,
            color = WatchTextPrimary,
          )
        }
      }
    }
  }
}

private fun watchTransitionSpec(
  from: WatchDestination,
  to: WatchDestination,
  reducedMotion: Boolean,
): ContentTransform {
  if (reducedMotion) {
    return fadeIn(tween(120)).togetherWith(fadeOut(tween(120)))
  }
  val springSpec =
    spring<androidx.compose.ui.unit.IntOffset>(
      dampingRatio = 0.84f,
      stiffness = Spring.StiffnessMediumLow,
    )
  val fadeSpec = tween<Float>(210)

  return when {
    from == WatchDestination.LOCK_SCREEN && to == WatchDestination.HOME ->
      (fadeIn(fadeSpec) + scaleIn(initialScale = 0.86f))
        .togetherWith(fadeOut(fadeSpec) + slideOutVertically { -it / 3 })

    to == WatchDestination.LOCK_SCREEN ->
      (fadeIn(fadeSpec) + scaleIn(initialScale = 1.08f))
        .togetherWith(fadeOut(fadeSpec) + scaleOut(targetScale = 0.9f))

    to == WatchDestination.NOTIFICATIONS ->
      (slideInVertically(springSpec) { -it } + fadeIn(fadeSpec))
        .togetherWith(slideOutVertically(springSpec) { it / 4 } + fadeOut(fadeSpec))

    from == WatchDestination.NOTIFICATIONS && to == WatchDestination.HOME ->
      (slideInVertically(springSpec) { it / 4 } + fadeIn(fadeSpec))
        .togetherWith(slideOutVertically(springSpec) { -it } + fadeOut(fadeSpec))

    to == WatchDestination.CONTROL_CENTER ->
      (slideInVertically(springSpec) { it } + fadeIn(fadeSpec))
        .togetherWith(slideOutVertically(springSpec) { -it / 4 } + fadeOut(fadeSpec))

    from == WatchDestination.CONTROL_CENTER && to == WatchDestination.HOME ->
      (slideInVertically(springSpec) { -it / 4 } + fadeIn(fadeSpec))
        .togetherWith(slideOutVertically(springSpec) { it } + fadeOut(fadeSpec))

    to == WatchDestination.APP_LAUNCHER ->
      fadeIn(tween(110))
        .togetherWith(
          scaleOut(targetScale = 0.84f, animationSpec = tween(180)) +
            slideOutHorizontally(tween(180)) { -it / 4 } +
            fadeOut(tween(160))
        )

    from == WatchDestination.APP_LAUNCHER && to == WatchDestination.HOME ->
      (scaleIn(initialScale = 0.86f, animationSpec = spring(dampingRatio = 0.72f)) + fadeIn(tween(200)))
        .togetherWith(scaleOut(targetScale = 0.72f, animationSpec = tween(170)) + fadeOut(fadeSpec))

    to == WatchDestination.HEALTH ->
      (slideInHorizontally(springSpec) { -it } + fadeIn(fadeSpec))
        .togetherWith(slideOutHorizontally(springSpec) { it / 3 } + fadeOut(fadeSpec))

    from == WatchDestination.HEALTH && to == WatchDestination.HOME ->
      (slideInHorizontally(springSpec) { it / 3 } + fadeIn(fadeSpec))
        .togetherWith(slideOutHorizontally(springSpec) { -it } + fadeOut(fadeSpec))

    else ->
      (scaleIn(initialScale = 0.90f) + fadeIn(fadeSpec))
        .togetherWith(scaleOut(targetScale = 0.94f) + fadeOut(fadeSpec))
  }
}
