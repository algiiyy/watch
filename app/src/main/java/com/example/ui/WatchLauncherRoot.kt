package com.example.ui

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.WatchDestination
import com.example.ui.components.ChargingPopupOverlay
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
import com.example.ui.theme.WatchAmbientBackdrop
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchMetrics
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import com.example.viewmodel.WatchLauncherViewModel
import com.example.viewmodel.WatchUiState
import kotlin.math.abs

@Composable
fun WatchLauncherRoot(
  state: WatchUiState,
  viewModel: WatchLauncherViewModel,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(
    modifier = modifier.fillMaxSize().background(WatchAmbientBackdrop),
    contentAlignment = Alignment.Center,
  ) {
    val isNativeCompactWatch = maxWidth <= 280.dp
    val useFramedWatchRatio =
      !isNativeCompactWatch && state.preferences.previewWatchRatioOnLargeScreen

    if (useFramedWatchRatio) {
      Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Subtle header showing target 240x296 @ 209 DPI ratio & fullscreen toggle
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Watch,
              contentDescription = null,
              tint = WatchCyan,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Rasio Jam 240×296 • 209 DPI",
              style = MaterialTheme.typography.labelMedium,
              color = WatchTextSecondary,
            )
          }
          Row(
            modifier =
              Modifier
                .clip(RoundedCornerShape(50))
                .background(WatchSurfaceElevated)
                .clickable { viewModel.togglePreviewWatchRatio() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("toggle_preview_ratio_btn"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.AspectRatio,
              contentDescription = "Ubah ukuran layar",
              tint = WatchCyan,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Layar Penuh",
              style = MaterialTheme.typography.labelSmall,
              color = WatchTextPrimary,
            )
          }
        }

        // Watch body with Digital Crown hardware button on the right
        BoxWithConstraints(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          val watchHeight = (maxHeight * 0.78f).coerceAtMost(maxWidth * 1.15f)
          val watchWidth = watchHeight * (240f / 296f)
          val metrics =
            WatchMetrics(
              widthDp = watchWidth,
              heightDp = watchHeight,
              scale = (watchWidth / 184.dp).coerceIn(0.9f, 1.85f),
              isCompactWatch = false,
            )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .width(watchWidth)
                  .aspectRatio(240f / 296f)
                  .clip(RoundedCornerShape(metrics.dp(34f)))
                  .background(WatchBlack)
                  .border(
                    width = 3.dp,
                    brush =
                      Brush.linearGradient(
                        listOf(Color(0xFF4A505E), Color(0xFF1D2026), Color(0xFF3A404D))
                      ),
                    shape = RoundedCornerShape(metrics.dp(34f)),
                  )
                  .padding(3.dp)
                  .clip(RoundedCornerShape(metrics.dp(31f)))
            ) {
              KronosWatchTheme(
                powerSaverMode = state.preferences.powerSaverEnabled,
                watchMetrics = metrics,
              ) {
                WatchScreenHost(state = state, viewModel = viewModel)
              }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Hardware-style Digital Crown & Side Button
            Column(
              verticalArrangement = Arrangement.spacedBy(14.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier =
                  Modifier
                    .width(12.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF3E4450))
                    .border(1.dp, Color(0xFF687082), RoundedCornerShape(6.dp))
                    .clickable {
                      when (state.destination) {
                        WatchDestination.LOCK_SCREEN -> {
                          if (!state.preferences.pinLockEnabled) viewModel.unlockDirect()
                        }
                        WatchDestination.HOME -> viewModel.navigateTo(WatchDestination.APP_LAUNCHER)
                        else -> viewModel.navigateTo(WatchDestination.HOME)
                      }
                    }
                    .testTag("digital_crown_button")
              )
              Box(
                modifier =
                  Modifier
                    .width(8.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF2B303A))
                    .clickable {
                      if (state.destination != WatchDestination.LOCK_SCREEN) {
                        if (state.destination == WatchDestination.CONTROL_CENTER) {
                          viewModel.navigateTo(WatchDestination.HOME)
                        } else {
                          viewModel.navigateTo(WatchDestination.CONTROL_CENTER)
                        }
                      }
                    }
                    .testTag("side_action_button")
              )
            }
          }
        }

        // Concise gesture guide for preview mode
        Text(
          text = "Geser Atas: Kontrol • Geser Bawah: Notifikasi • Geser Kiri: Aplikasi • Geser Kanan: Kesehatan • Tahan Jam: Ganti Face",
          style = MaterialTheme.typography.labelSmall,
          color = WatchTextSecondary,
          modifier = Modifier.widthIn(max = 520.dp),
        )
      }
    } else {
      // Fullscreen mode (automatic on real 240x296 @ 209 DPI smartwatch, or toggled fullscreen)
      val metrics =
        WatchMetrics(
          widthDp = maxWidth,
          heightDp = maxHeight,
          scale = (maxWidth / 184.dp).coerceIn(0.88f, 1.95f),
          isCompactWatch = isNativeCompactWatch,
        )
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .then(if (isNativeCompactWatch) Modifier else Modifier.safeDrawingPadding())
      ) {
        KronosWatchTheme(
          powerSaverMode = state.preferences.powerSaverEnabled,
          watchMetrics = metrics,
        ) {
          WatchScreenHost(state = state, viewModel = viewModel)
        }

        if (!isNativeCompactWatch) {
          Box(
            modifier =
              Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .clip(CircleShape)
                .background(WatchSurfaceElevated.copy(alpha = 0.72f))
                .clickable { viewModel.togglePreviewWatchRatio() }
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("restore_watch_ratio_btn"),
          ) {
            Text(
              text = "240×296",
              style = MaterialTheme.typography.labelSmall,
              color = WatchCyan,
            )
          }
        }
      }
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
            powerSaverMode = state.preferences.powerSaverEnabled,
            onTogglePowerSaver = viewModel::togglePowerSaver,
            onToggleFlashlight = viewModel::toggleFlashlight,
            onToggleDnd = viewModel::toggleDndIfPermitted,
            onBrightnessChange = viewModel::setBrightness,
            onLockWatch = viewModel::lockWatch,
            onNavigate = viewModel::navigateTo,
            onRefreshSystemState = viewModel::refreshSystemControlState,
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
            onSelectWatchFace = viewModel::selectWatchFace,
            onSelectDrawerStyle = viewModel::setAppDrawerStyle,
            onSetUseWatchStyleIcons = viewModel::setUseWatchStyleIcons,
            onOpenWallpaperCompanion = viewModel::openWallpaperCompanion,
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
        .togetherWith(scaleOut(targetScale = 0.72f, animationSpec = tween(170)) + fadeOut(tween(150)))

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
