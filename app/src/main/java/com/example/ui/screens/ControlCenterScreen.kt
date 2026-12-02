package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.MusicSyncState
import com.example.model.SystemControlState
import com.example.model.WatchDestination
import com.example.ui.components.formatTimeHHMM
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchBatteryAmber
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBatteryRed
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchBlue
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchPurple
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import kotlin.math.cos
import kotlin.math.sin

private val AppleMusicRose = Color(0xFFFA2D48)
private val AppleMusicPink = Color(0xFFFC5C7D)

@Composable
fun ControlCenterScreen(
  nowMillis: Long,
  systemControl: SystemControlState,
  musicSync: MusicSyncState,
  powerSaverMode: Boolean,
  onTogglePowerSaver: () -> Unit,
  onToggleFlashlight: () -> Unit,
  onToggleDnd: () -> Boolean,
  onBrightnessChange: (Float) -> Unit,
  onLockWatch: () -> Unit,
  onNavigate: (WatchDestination) -> Unit,
  onRefreshSystemState: () -> Unit,
  onRefreshMusicSync: () -> Unit = {},
  onConnectBluetoothRemote: () -> Unit = {},
  onMusicPlayPause: () -> Unit = {},
  onMusicNext: () -> Unit = {},
  onMusicPrevious: () -> Unit = {},
  onMusicVolumeUp: () -> Unit = {},
  onMusicVolumeDown: () -> Unit = {},
  onOpenChargingPopup: () -> Unit = {},
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  val context = LocalContext.current
  val scrollState = rememberScrollState()

  val btPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      onRefreshMusicSync()
      onRefreshSystemState()
    }

  val batteryColor =
    when {
      powerSaverMode -> PowerSaverGreen
      systemControl.batteryPercent <= 20 -> WatchBatteryRed
      systemControl.batteryPercent <= 45 -> WatchBatteryAmber
      else -> WatchBatteryGreen
    }

  Box(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    // Luminous refracted ambient depth backdrop for Liquid Glass translucency
    if (!powerSaverMode) {
      LiquidGlassBackdrop(
        musicActive = musicSync.isPlaying || musicSync.connectedDeviceName.isNotBlank(),
        modifier = Modifier.fillMaxSize(),
      )
    }

    Column(modifier = Modifier.fillMaxSize()) {
      LiquidGlassHeaderBar(
        title = "Kontrol",
        nowMillis = nowMillis,
        powerSaverMode = powerSaverMode,
        onBack = onBack,
      )

      Column(
        modifier =
          Modifier
            .weight(1f)
            .verticalScroll(scrollState)
            .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(6.5f)),
      ) {
        // Battery & Power Saver Liquid Glass Capsule
        val batteryInteraction = remember { MutableInteractionSource() }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .liquidGlassPressScale(batteryInteraction, powerSaverMode)
              .liquidGlassSurface(
                shape = RoundedCornerShape(m.dp(18f)),
                tint = batteryColor,
                isActive = powerSaverMode || systemControl.isCharging,
                powerSaverMode = powerSaverMode,
              )
              .clickable(
                interactionSource = batteryInteraction,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                onClick = onTogglePowerSaver,
              )
              .padding(horizontal = m.dp(10f), vertical = m.dp(7.5f))
              .testTag("control_battery_pill"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier
                  .size(m.dp(26f))
                  .clip(CircleShape)
                  .background(batteryColor.copy(alpha = 0.22f))
                  .border(0.8.dp, batteryColor.copy(alpha = 0.55f), CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector =
                  if (systemControl.isCharging) Icons.Filled.BatteryChargingFull
                  else Icons.Filled.BatterySaver,
                contentDescription = "Status Baterai",
                tint = batteryColor,
                modifier = Modifier.size(m.dp(15f)),
              )
            }
            Spacer(modifier = Modifier.width(m.dp(7f)))
            Column {
              Text(
                text = "${systemControl.batteryPercent}%",
                style =
                  MaterialTheme.typography.titleMedium.copy(
                    fontFamily = WatchDisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = m.sp(15f),
                  ),
                color = Color.White,
              )
              Text(
                text =
                  if (powerSaverMode) "Hemat Baterai Aktif"
                  else if (systemControl.isCharging) "Sedang Mengisi"
                  else "Ketuk untuk Hemat",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.8f)),
                color = WatchTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Box(
            modifier =
              Modifier
                .liquidGlassSurface(
                  shape = RoundedCornerShape(50),
                  tint = if (powerSaverMode) PowerSaverGreen else Color.White,
                  isActive = powerSaverMode,
                  powerSaverMode = powerSaverMode,
                  borderWidth = 0.8.dp,
                )
                .padding(horizontal = m.dp(8f), vertical = m.dp(3.5f)),
          ) {
            Text(
              text = if (powerSaverMode) "ON" else "OFF",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontSize = m.sp(9.5f),
                ),
              color = if (powerSaverMode) Color.White else WatchTextSecondary,
            )
          }
        }

        if (systemControl.isCharging) {
          val chargingInteraction = remember { MutableInteractionSource() }
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .liquidGlassPressScale(chargingInteraction, powerSaverMode)
                .liquidGlassSurface(
                  shape = RoundedCornerShape(50),
                  tint = WatchBatteryGreen,
                  isActive = true,
                  powerSaverMode = powerSaverMode,
                )
                .clickable(
                  interactionSource = chargingInteraction,
                  indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                  onClick = onOpenChargingPopup,
                )
                .padding(horizontal = m.dp(10f), vertical = m.dp(5.5f))
                .testTag("control_charging_popup_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.BatteryChargingFull,
              contentDescription = "Tampilkan Pop-up Charging",
              tint = Color(0xFF9BFFB4),
              modifier = Modifier.size(m.dp(13f)),
            )
            Spacer(modifier = Modifier.width(m.dp(5f)))
            Text(
              text = "Tampilkan Layar Charging",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
              color = Color.White,
            )
          }
        }

        // Apple Music Sync Liquid Glass Card (Control Center only)
        ControlCenterMusicSyncCard(
          musicSync = musicSync,
          powerSaverMode = powerSaverMode,
          onRequestBtPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
              onRefreshMusicSync()
            }
          },
          onConnectBluetoothRemote = onConnectBluetoothRemote,
          onOpenBluetoothSettings = {
            runCatching {
              context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              )
            }
            onRefreshMusicSync()
          },
          onOpenNotifAccess = {
            runCatching {
              context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              )
            }
          },
          onPlayPause = onMusicPlayPause,
          onNext = onMusicNext,
          onPrevious = onMusicPrevious,
          onVolumeUp = onMusicVolumeUp,
          onVolumeDown = onMusicVolumeDown,
        )

        // 2-column Liquid Glass Control Center Tiles
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(m.dp(6.5f)),
        ) {
          LiquidGlassControlTile(
            icon = Icons.Filled.Wifi,
            label = "Wi-Fi",
            isActive = systemControl.isWifiConnected,
            activeColor = WatchBlue,
            powerSaverMode = powerSaverMode,
            onClick = {
              val intent =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                  Intent(Settings.Panel.ACTION_WIFI)
                } else {
                  Intent(Settings.ACTION_WIFI_SETTINGS)
                }
              runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
              onRefreshSystemState()
            },
            testTag = "control_wifi",
            modifier = Modifier.weight(1f),
          )
          LiquidGlassControlTile(
            icon = Icons.Filled.Bluetooth,
            label = "Bluetooth",
            isActive = systemControl.isBluetoothEnabled,
            activeColor = WatchCyan,
            powerSaverMode = powerSaverMode,
            onClick = {
              runCatching {
                context.startActivity(
                  Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
              }
              onRefreshSystemState()
              onRefreshMusicSync()
            },
            testTag = "control_bluetooth",
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(m.dp(6.5f)),
        ) {
          LiquidGlassControlTile(
            icon = Icons.Filled.BatterySaver,
            label = "Hemat Daya",
            isActive = powerSaverMode,
            activeColor = PowerSaverGreen,
            powerSaverMode = powerSaverMode,
            onClick = onTogglePowerSaver,
            testTag = "control_power_saver",
            modifier = Modifier.weight(1f),
          )
          LiquidGlassControlTile(
            icon = Icons.Filled.DoNotDisturbOn,
            label = "Senyap",
            isActive = systemControl.isDndEnabled,
            activeColor = WatchPurple,
            powerSaverMode = powerSaverMode,
            onClick = {
              if (!onToggleDnd()) {
                runCatching {
                  context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  )
                }
              }
            },
            testTag = "control_dnd",
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(m.dp(6.5f)),
        ) {
          LiquidGlassControlTile(
            icon = Icons.Filled.FlashlightOn,
            label = "Senter",
            isActive = systemControl.isFlashlightOn,
            activeColor = Color(0xFFEAF6FF),
            powerSaverMode = powerSaverMode,
            onClick = onToggleFlashlight,
            testTag = "control_flashlight",
            modifier = Modifier.weight(1f),
          )
          LiquidGlassControlTile(
            icon = Icons.Filled.Lock,
            label = "Kunci",
            isActive = false,
            activeColor = WatchBatteryAmber,
            powerSaverMode = powerSaverMode,
            onClick = onLockWatch,
            testTag = "control_lock",
            modifier = Modifier.weight(1f),
          )
        }

        // Brightness Liquid Glass Capsule
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .liquidGlassSurface(
                shape = RoundedCornerShape(m.dp(18f)),
                tint = WatchBatteryAmber,
                isActive = false,
                powerSaverMode = powerSaverMode,
              )
              .padding(horizontal = m.dp(10f), vertical = m.dp(6f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.BrightnessHigh,
                contentDescription = "Kecerahan",
                tint = WatchBatteryAmber,
                modifier = Modifier.size(m.dp(13f)),
              )
              Spacer(modifier = Modifier.width(m.dp(4f)))
              Text(
                text = "Kecerahan",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
                color = WatchTextPrimary,
              )
            }
            Text(
              text = "${(systemControl.screenBrightness * 100).toInt()}%",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontSize = m.sp(10f),
                ),
              color = Color.White,
            )
          }
          Slider(
            value = systemControl.screenBrightness,
            onValueChange = onBrightnessChange,
            valueRange = 0.1f..1f,
            colors =
              SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = if (powerSaverMode) PowerSaverGreen else WatchCyan,
                inactiveTrackColor = Color(0x38FFFFFF),
              ),
            modifier = Modifier.height(m.dp(24f)).testTag("control_brightness_slider"),
          )
        }

        // Quick Settings Liquid Glass Pill
        val settingsInteraction = remember { MutableInteractionSource() }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .liquidGlassPressScale(settingsInteraction, powerSaverMode)
              .liquidGlassSurface(
                shape = RoundedCornerShape(50),
                tint = WatchCyan,
                isActive = false,
                powerSaverMode = powerSaverMode,
              )
              .clickable(
                interactionSource = settingsInteraction,
                indication = ripple(color = Color.White.copy(alpha = 0.22f)),
                onClick = { onNavigate(WatchDestination.SETTINGS) },
              )
              .padding(horizontal = m.dp(10f), vertical = m.dp(8f))
              .testTag("control_open_settings"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = "Pengaturan Jam",
            tint = WatchTextPrimary,
            modifier = Modifier.size(m.dp(14f)),
          )
          Spacer(modifier = Modifier.width(m.dp(6f)))
          Text(
            text = "Pengaturan Jam",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
            color = WatchTextPrimary,
          )
        }
        Spacer(modifier = Modifier.height(m.dp(2f)))
      }
    }
  }
}

@Composable
private fun LiquidGlassBackdrop(
  musicActive: Boolean,
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "liquid_glass_mesh")
  val drift by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 6.28318f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "orb_drift",
    )

  val orbBlurModifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      modifier.blur(26.dp)
    } else {
      modifier
    }

  Canvas(modifier = orbBlurModifier) {
    val w = size.width
    val h = size.height
    val dx = cos(drift) * w * 0.08f
    val dy = sin(drift) * h * 0.05f

    // Deep obsidian base
    drawRect(color = Color(0xFF03050B))

    // Top-left luminous cyan/sapphire liquid orb
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(Color(0x5500D4FF), Color(0x240A84FF), Color.Transparent),
          center = Offset(w * 0.22f + dx, h * 0.16f + dy),
          radius = w * 0.62f,
        ),
      center = Offset(w * 0.22f + dx, h * 0.16f + dy),
      radius = w * 0.62f,
    )

    // Mid-right emerald/rose refraction orb
    val midColor = if (musicActive) Color(0x58FA2D48) else Color(0x4630D158)
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(midColor, Color(0x1EBF5AF2), Color.Transparent),
          center = Offset(w * 0.82f - dx, h * 0.44f - dy),
          radius = w * 0.58f,
        ),
      center = Offset(w * 0.82f - dx, h * 0.44f - dy),
      radius = w * 0.58f,
    )

    // Lower violet/blue liquid caustics
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(Color(0x480A84FF), Color(0x22BF5AF2), Color.Transparent),
          center = Offset(w * 0.35f + dy, h * 0.82f + dx * 0.5f),
          radius = w * 0.56f,
        ),
      center = Offset(w * 0.35f + dy, h * 0.82f + dx * 0.5f),
      radius = w * 0.56f,
    )
  }
}

@Composable
private fun LiquidGlassHeaderBar(
  title: String,
  nowMillis: Long,
  powerSaverMode: Boolean,
  onBack: () -> Unit,
) {
  val m = LocalWatchMetrics.current
  val backInteraction = remember { MutableInteractionSource() }

  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = m.dp(6f), vertical = m.dp(4f)),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Box(
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .size(m.dp(28f))
            .liquidGlassPressScale(backInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = CircleShape,
              tint = WatchCyan,
              isActive = false,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.9.dp,
            )
            .clickable(
              interactionSource = backInteraction,
              indication = ripple(bounded = false, color = Color.White.copy(alpha = 0.3f)),
              onClick = onBack,
            )
            .testTag("control_back_button"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
          contentDescription = "Kembali",
          tint = Color.White,
          modifier = Modifier.size(m.dp(17f)),
        )
      }
      Spacer(modifier = Modifier.width(m.dp(5f)))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = m.sp(12.5f)),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Box(
      modifier =
        Modifier
          .liquidGlassSurface(
            shape = RoundedCornerShape(50),
            tint = Color.White,
            isActive = false,
            powerSaverMode = powerSaverMode,
            borderWidth = 0.7.dp,
          )
          .padding(horizontal = m.dp(7f), vertical = m.dp(2.5f)),
    ) {
      Text(
        text = formatTimeHHMM(nowMillis),
        style =
          MaterialTheme.typography.labelMedium.copy(
            fontFamily = WatchDisplayFont,
            fontSize = m.sp(10.5f),
          ),
        color = Color.White.copy(alpha = 0.92f),
      )
    }
  }
}

@Composable
private fun ControlCenterMusicSyncCard(
  musicSync: MusicSyncState,
  powerSaverMode: Boolean,
  onRequestBtPermission: () -> Unit,
  onConnectBluetoothRemote: () -> Unit,
  onOpenBluetoothSettings: () -> Unit,
  onOpenNotifAccess: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onPrevious: () -> Unit,
  onVolumeUp: () -> Unit,
  onVolumeDown: () -> Unit,
) {
  val m = LocalWatchMetrics.current
  val accent = if (powerSaverMode) PowerSaverGreen else AppleMusicRose
  val albumBitmap = remember(musicSync.albumArt) { musicSync.albumArt?.asImageBitmap() }

  val isRemoteReady =
    musicSync.isHidConnected ||
      musicSync.isAmsConnected ||
      musicSync.hasActiveSession ||
      musicSync.isBridgeMusicConnected

  val btStatusLabel =
    when {
      !musicSync.hasBluetoothPermission -> "Izinkan BT"
      musicSync.isBridgeMusicConnected ->
        "Bridge • ${musicSync.connectedDeviceName.ifBlank { "HP" }}"
      musicSync.isHidConnected ->
        musicSync.connectedDeviceName.ifBlank { "Remote Aktif" }
      musicSync.isAmsConnected -> "Apple AMS"
      musicSync.connectedDeviceName.isNotBlank() -> "Belum Remote"
      musicSync.isBluetoothEnabled -> "BT Siap"
      else -> "BT Mati"
    }
  val btStatusColor =
    when {
      !musicSync.hasBluetoothPermission -> WatchBatteryAmber
      isRemoteReady -> WatchBatteryGreen
      musicSync.connectedDeviceName.isNotBlank() -> WatchBatteryAmber
      musicSync.isBluetoothEnabled -> WatchCyan
      else -> WatchTextSecondary
    }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .liquidGlassSurface(
          shape = RoundedCornerShape(m.dp(18f)),
          tint = accent,
          isActive = musicSync.isPlaying || isRemoteReady,
          powerSaverMode = powerSaverMode,
        )
        .padding(horizontal = m.dp(9f), vertical = m.dp(8f))
        .testTag("control_music_sync_card"),
    verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
  ) {
    // Header: Album Art / Apple Music Jewel + Track Info + BT Status Pill
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (albumBitmap != null) {
          Image(
            bitmap = albumBitmap,
            contentDescription = "Sampul lagu",
            contentScale = ContentScale.Crop,
            modifier =
              Modifier
                .size(m.dp(30f))
                .clip(RoundedCornerShape(m.dp(8f)))
                .border(0.8.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(m.dp(8f))),
          )
        } else {
          Box(
            modifier =
              Modifier
                .size(m.dp(30f))
                .liquidGlassSurface(
                  shape = RoundedCornerShape(m.dp(9f)),
                  tint = accent,
                  isActive = true,
                  powerSaverMode = powerSaverMode,
                  borderWidth = 0.9.dp,
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.MusicNote,
              contentDescription = "Apple Music Sync",
              tint = Color.White,
              modifier = Modifier.size(m.dp(16f)),
            )
          }
        }

        Spacer(modifier = Modifier.width(m.dp(7f)))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text =
              musicSync.trackTitle.ifBlank {
                if (isRemoteReady) "Musik Siap Dikontrol"
                else "Apple Music Sync"
              },
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = m.sp(11f),
              ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val subText =
            when {
              musicSync.artistName.isNotBlank() && musicSync.sourceAppName.isNotBlank() ->
                "${musicSync.artistName} • ${musicSync.sourceAppName}"
              musicSync.artistName.isNotBlank() -> musicSync.artistName
              musicSync.sourceAppName.isNotBlank() -> musicSync.sourceAppName
              musicSync.syncModeLabel.isNotBlank() -> musicSync.syncModeLabel
              musicSync.connectedDeviceName.isNotBlank() -> "Pasangkan HID atau Bridge HP"
              else -> "Hubungkan HP via Bluetooth"
            }
          Text(
            text = subText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.8f)),
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(modifier = Modifier.width(m.dp(4f)))

      val btPillInteraction = remember { MutableInteractionSource() }
      Row(
        modifier =
          Modifier
            .liquidGlassPressScale(btPillInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = RoundedCornerShape(50),
              tint = btStatusColor,
              isActive = isRemoteReady,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.8.dp,
            )
            .clickable(
              interactionSource = btPillInteraction,
              indication = ripple(color = Color.White.copy(alpha = 0.25f)),
            ) {
              if (!musicSync.hasBluetoothPermission) {
                onRequestBtPermission()
              } else {
                onOpenBluetoothSettings()
              }
            }
            .padding(horizontal = m.dp(6.5f), vertical = m.dp(3f))
            .testTag("music_bt_status_pill"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Bluetooth,
          contentDescription = "Status Bluetooth Musik",
          tint = btStatusColor,
          modifier = Modifier.size(m.dp(10f)),
        )
        Spacer(modifier = Modifier.width(m.dp(2f)))
        Text(
          text = btStatusLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (!musicSync.hasBluetoothPermission) {
      val permInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .liquidGlassPressScale(permInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = RoundedCornerShape(50),
              tint = WatchBatteryAmber,
              isActive = true,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.8.dp,
            )
            .clickable(
              interactionSource = permInteraction,
              indication = ripple(color = Color.White.copy(alpha = 0.25f)),
              onClick = onRequestBtPermission,
            )
            .padding(horizontal = m.dp(8f), vertical = m.dp(4f))
            .testTag("music_request_bt_perm_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "Izinkan Akses Bluetooth untuk Kontrol HP",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.6f)),
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    } else if (musicSync.isBluetoothEnabled && !isRemoteReady) {
      val connectInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .liquidGlassPressScale(connectInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = RoundedCornerShape(50),
              tint = if (musicSync.connectedDeviceName.isNotBlank()) WatchBatteryAmber else WatchCyan,
              isActive = musicSync.connectedDeviceName.isNotBlank(),
              powerSaverMode = powerSaverMode,
              borderWidth = 0.8.dp,
            )
            .clickable(
              interactionSource = connectInteraction,
              indication = ripple(color = Color.White.copy(alpha = 0.25f)),
              onClick = onConnectBluetoothRemote,
            )
            .padding(horizontal = m.dp(8f), vertical = m.dp(4f))
            .testTag("music_connect_remote_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text =
            if (musicSync.hasPairedDevices) "Hubung Remote BT / Aktifkan Bridge HP"
            else "Hubungkan HP via Bluetooth",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.6f)),
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (!musicSync.hasNotificationAccess && !musicSync.isAmsConnected && musicSync.trackTitle.isBlank()) {
      val metaInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .liquidGlassPressScale(metaInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = RoundedCornerShape(50),
              tint = WatchCyan,
              isActive = false,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.7.dp,
            )
            .clickable(
              interactionSource = metaInteraction,
              indication = ripple(color = Color.White.copy(alpha = 0.22f)),
              onClick = onOpenNotifAccess,
            )
            .padding(horizontal = m.dp(8f), vertical = m.dp(3.5f))
            .testTag("music_enable_metadata_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "Aktifkan Akses Notifikasi untuk Judul Lagu",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
          color = Color(0xFF9DF0FF),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Liquid Glass Transport Row: Prev • Play/Pause • Next
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val prevInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .size(m.dp(36f))
            .liquidGlassPressScale(prevInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = CircleShape,
              tint = Color.White,
              isActive = false,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.9.dp,
            )
            .clickable(
              interactionSource = prevInteraction,
              indication = ripple(bounded = false, color = Color.White.copy(alpha = 0.3f)),
              onClick = onPrevious,
            )
            .testTag("music_prev_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.SkipPrevious,
          contentDescription = "Lagu Sebelumnya",
          tint = Color.White,
          modifier = Modifier.size(m.dp(19f)),
        )
      }

      val playInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .size(m.dp(42f))
            .liquidGlassPressScale(playInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = CircleShape,
              tint = if (powerSaverMode) PowerSaverGreen else AppleMusicPink,
              isActive = true,
              powerSaverMode = powerSaverMode,
              borderWidth = 1.1.dp,
            )
            .clickable(
              interactionSource = playInteraction,
              indication = ripple(bounded = false, color = Color.White.copy(alpha = 0.35f)),
              onClick = onPlayPause,
            )
            .testTag("music_play_pause_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (musicSync.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
          contentDescription = if (musicSync.isPlaying) "Jeda Musik" else "Putar Musik",
          tint = Color.White,
          modifier = Modifier.size(m.dp(22f)),
        )
      }

      val nextInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .size(m.dp(36f))
            .liquidGlassPressScale(nextInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = CircleShape,
              tint = Color.White,
              isActive = false,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.9.dp,
            )
            .clickable(
              interactionSource = nextInteraction,
              indication = ripple(bounded = false, color = Color.White.copy(alpha = 0.3f)),
              onClick = onNext,
            )
            .testTag("music_next_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.SkipNext,
          contentDescription = "Lagu Berikutnya",
          tint = Color.White,
          modifier = Modifier.size(m.dp(19f)),
        )
      }
    }

    // Liquid Glass Volume Sync Strip
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(m.dp(6f)),
    ) {
      val volDownInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .size(m.dp(26f))
            .liquidGlassPressScale(volDownInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = CircleShape,
              tint = Color.White,
              isActive = false,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.8.dp,
            )
            .clickable(
              interactionSource = volDownInteraction,
              indication = ripple(bounded = false, color = Color.White.copy(alpha = 0.25f)),
              onClick = onVolumeDown,
            )
            .testTag("music_vol_down_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.VolumeDown,
          contentDescription = "Kurangi Volume",
          tint = Color.White.copy(alpha = 0.85f),
          modifier = Modifier.size(m.dp(14f)),
        )
      }

      Box(
        modifier =
          Modifier
            .weight(1f)
            .height(m.dp(8f))
            .liquidGlassSurface(
              shape = RoundedCornerShape(50),
              tint = Color.White,
              isActive = false,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.7.dp,
            ),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth((musicSync.volumePercent / 100f).coerceIn(0.08f, 1f))
              .height(m.dp(8f))
              .clip(RoundedCornerShape(50))
              .background(
                Brush.horizontalGradient(
                  if (powerSaverMode) listOf(PowerSaverGreen.copy(alpha = 0.8f), PowerSaverGreen)
                  else listOf(AppleMusicRose, AppleMusicPink, Color(0xFFFF8FA3))
                )
              ),
        )
      }

      val volUpInteraction = remember { MutableInteractionSource() }
      Box(
        modifier =
          Modifier
            .size(m.dp(26f))
            .liquidGlassPressScale(volUpInteraction, powerSaverMode)
            .liquidGlassSurface(
              shape = CircleShape,
              tint = Color.White,
              isActive = false,
              powerSaverMode = powerSaverMode,
              borderWidth = 0.8.dp,
            )
            .clickable(
              interactionSource = volUpInteraction,
              indication = ripple(bounded = false, color = Color.White.copy(alpha = 0.25f)),
              onClick = onVolumeUp,
            )
            .testTag("music_vol_up_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.VolumeUp,
          contentDescription = "Tambah Volume",
          tint = Color.White,
          modifier = Modifier.size(m.dp(14f)),
        )
      }
    }
  }
}

@Composable
private fun LiquidGlassControlTile(
  icon: ImageVector,
  label: String,
  isActive: Boolean,
  activeColor: Color,
  powerSaverMode: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current
  val resolvedAccent = if (powerSaverMode) PowerSaverGreen else activeColor
  val interactionSource = remember { MutableInteractionSource() }

  Column(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .liquidGlassPressScale(interactionSource, powerSaverMode)
        .liquidGlassSurface(
          shape = RoundedCornerShape(m.dp(18f)),
          tint = resolvedAccent,
          isActive = isActive,
          powerSaverMode = powerSaverMode,
        )
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(color = Color.White.copy(alpha = 0.28f)),
          onClick = onClick,
        )
        .padding(vertical = m.dp(8.5f), horizontal = m.dp(6f))
        .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier =
        Modifier
          .size(m.dp(26f))
          .clip(CircleShape)
          .background(
            if (isActive) resolvedAccent.copy(alpha = 0.34f)
            else Color.White.copy(alpha = 0.08f)
          ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (isActive) Color.White else WatchTextPrimary,
        modifier = Modifier.size(m.dp(16f)),
      )
    }
    Spacer(modifier = Modifier.height(m.dp(3.5f)))
    Text(
      text = label,
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
          fontSize = m.sp(9.5f),
        ),
      color = if (isActive) Color.White else WatchTextPrimary.copy(alpha = 0.88f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun Modifier.liquidGlassPressScale(
  interactionSource: MutableInteractionSource,
  reducedMotion: Boolean,
): Modifier = composed {
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (isPressed && !reducedMotion) 0.94f else 1f,
      animationSpec =
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
      label = "liquid_press_scale",
    )
  graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}

private fun Modifier.liquidGlassSurface(
  shape: Shape,
  tint: Color,
  isActive: Boolean,
  powerSaverMode: Boolean,
  borderWidth: Dp = 1.dp,
): Modifier {
  val bodyBrush =
    if (powerSaverMode) {
      Brush.linearGradient(
        colors =
          if (isActive) listOf(PowerSaverGreen.copy(alpha = 0.24f), PowerSaverGreen.copy(alpha = 0.12f))
          else listOf(Color(0xFF0A110B), Color(0xFF060A07))
      )
    } else if (isActive) {
      Brush.linearGradient(
        colors =
          listOf(
            tint.copy(alpha = 0.44f),
            tint.copy(alpha = 0.24f),
            Color(0x18FFFFFF),
          )
      )
    } else {
      Brush.linearGradient(
        colors =
          listOf(
            Color(0x36FFFFFF),
            tint.copy(alpha = 0.12f),
            Color(0x12FFFFFF),
          )
      )
    }

  val rimBrush =
    if (powerSaverMode) {
      Brush.linearGradient(
        colors =
          listOf(
            PowerSaverGreen.copy(alpha = if (isActive) 0.78f else 0.35f),
            PowerSaverGreen.copy(alpha = 0.14f),
            PowerSaverGreen.copy(alpha = 0.42f),
          )
      )
    } else if (isActive) {
      Brush.linearGradient(
        colors =
          listOf(
            Color.White.copy(alpha = 0.72f),
            tint.copy(alpha = 0.75f),
            Color.White.copy(alpha = 0.24f),
            tint.copy(alpha = 0.62f),
          )
      )
    } else {
      Brush.linearGradient(
        colors =
          listOf(
            Color.White.copy(alpha = 0.52f),
            Color.White.copy(alpha = 0.12f),
            tint.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.30f),
          )
      )
    }

  return this
    .clip(shape)
    .background(bodyBrush)
    .drawWithContent {
      if (!powerSaverMode) {
        // Convex liquid top specular highlight
        drawRect(
          brush =
            Brush.verticalGradient(
              colors =
                listOf(
                  Color.White.copy(alpha = if (isActive) 0.26f else 0.17f),
                  Color.White.copy(alpha = 0.04f),
                  Color.Transparent,
                ),
              startY = 0f,
              endY = size.height * 0.50f,
            )
        )
      }
      drawContent()
    }
    .border(width = borderWidth, brush = rimBrush, shape = shape)
}
