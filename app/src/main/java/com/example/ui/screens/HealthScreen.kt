package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.HealthSnapshot
import com.example.ui.components.ActivityRingCanvas
import com.example.ui.components.WatchHeaderBar
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.WatchActivityExercise
import com.example.ui.theme.WatchActivityMove
import com.example.ui.theme.WatchActivityStand
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchHeartCrimson
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import java.util.Locale

@Composable
fun HealthScreen(
  nowMillis: Long,
  health: HealthSnapshot,
  powerSaverMode: Boolean,
  onPermissionsUpdated: () -> Unit,
  onStartHeartMeasure: () -> Unit,
  onStopHeartMeasure: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  val scrollState = rememberScrollState()

  val stepPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      onPermissionsUpdated()
    }
  val heartPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      onPermissionsUpdated()
      if (granted) {
        onStartHeartMeasure()
      }
    }

  val pulseScale =
    if (health.isMeasuringHeart && !powerSaverMode) {
      val transition = rememberInfiniteTransition(label = "heart_pulse")
      val anim by
        transition.animateFloat(
          initialValue = 0.92f,
          targetValue = 1.18f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(550),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "heart_scale",
        )
      anim
    } else {
      1f
    }

  Column(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    WatchHeaderBar(
      title = "Kesehatan",
      nowMillis = nowMillis,
      onBack = onBack,
      backTestTag = "health_back_button",
    )

    Column(
      modifier =
        Modifier
          .weight(1f)
          .verticalScroll(scrollState)
          .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
      verticalArrangement = Arrangement.spacedBy(m.dp(8f)),
    ) {
      // Activity & Steps Card
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(16f)))
            .background(WatchSurface)
            .padding(m.dp(9f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(modifier = Modifier.size(m.dp(48f)), contentAlignment = Alignment.Center) {
            ActivityRingCanvas(
              progress = health.stepProgress,
              ringColor = WatchActivityMove,
              strokeWidth = m.dp(5f),
              modifier = Modifier.fillMaxSize(),
            )
            ActivityRingCanvas(
              progress = (health.stepProgress * 0.85f).coerceIn(0f, 1f),
              ringColor = WatchActivityExercise,
              strokeWidth = m.dp(4f),
              modifier = Modifier.size(m.dp(34f)),
            )
            Icon(
              imageVector = Icons.Filled.DirectionsRun,
              contentDescription = "Langkah",
              tint = WatchActivityStand,
              modifier = Modifier.size(m.dp(14f)),
            )
          }

          Spacer(modifier = Modifier.width(m.dp(9f)))

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Langkah Hari Ini",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
              color = WatchTextSecondary,
            )
            Text(
              text = "${health.stepsToday}",
              style =
                MaterialTheme.typography.headlineSmall.copy(
                  fontFamily = WatchDisplayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = m.sp(21f),
                ),
              color = WatchTextPrimary,
            )
            Text(
              text = "Target ${health.stepGoal} • ${String.format(Locale.US, "%.2f", health.distanceKm)} km",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
              color = WatchActivityExercise,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.LocalFireDepartment,
              contentDescription = "Kalori",
              tint = WatchActivityMove,
              modifier = Modifier.size(m.dp(13f)),
            )
            Spacer(modifier = Modifier.width(m.dp(3f)))
            Text(
              text = "${health.caloriesKcal} kkal",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
              color = WatchTextPrimary,
            )
          }
          Text(
            text = "${(health.stepProgress * 100).toInt().coerceAtMost(999)}%",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
            color = WatchActivityMove,
          )
        }

        if (!health.stepPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .background(WatchActivityExercise.copy(alpha = 0.2f))
                .border(1.dp, WatchActivityExercise, RoundedCornerShape(50))
                .clickable { stepPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
                .padding(vertical = m.dp(6f))
                .testTag("grant_step_permission_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Izinkan Sensor Langkah",
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
              color = WatchActivityExercise,
            )
          }
        } else if (!health.stepSensorAvailable) {
          Text(
            text = "Sensor langkah hardware tidak tersedia di perangkat ini.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
            color = WatchTextSecondary,
          )
        }
      }

      // Heart Rate Card
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(16f)))
            .background(WatchSurface)
            .padding(m.dp(9f)),
        verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier
                  .size(m.dp(30f))
                  .clip(CircleShape)
                  .background(WatchHeartCrimson.copy(alpha = 0.2f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Detak Jantung",
                tint = WatchHeartCrimson,
                modifier =
                  Modifier
                    .size(m.dp(16f))
                    .graphicsLayer {
                      scaleX = pulseScale
                      scaleY = pulseScale
                    },
              )
            }
            Spacer(modifier = Modifier.width(m.dp(7f)))
            Column {
              Text(
                text = "Detak Jantung",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
                color = WatchTextSecondary,
              )
              Row(verticalAlignment = Alignment.Bottom) {
                Text(
                  text = if (health.heartRateBpm > 0) "${health.heartRateBpm}" else "--",
                  style =
                    MaterialTheme.typography.headlineSmall.copy(
                      fontFamily = WatchDisplayFont,
                      fontWeight = FontWeight.Bold,
                      fontSize = m.sp(22f),
                    ),
                  color = WatchTextPrimary,
                )
                Spacer(modifier = Modifier.width(m.dp(3f)))
                Text(
                  text = "BPM",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(10f)),
                  color = WatchHeartCrimson,
                  modifier = Modifier.padding(bottom = m.dp(3f)),
                )
              }
            }
          }

          if (health.heartRateBpm > 0) {
            val zone =
              when {
                health.heartRateBpm < 95 -> "Istirahat"
                health.heartRateBpm < 130 -> "Ringan"
                health.heartRateBpm < 160 -> "Kardio"
                else -> "Puncak"
              }
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(50))
                  .background(WatchHeartCrimson.copy(alpha = 0.18f))
                  .padding(horizontal = m.dp(7f), vertical = m.dp(3f)),
            ) {
              Text(
                text = zone,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
                color = WatchHeartCrimson,
              )
            }
          }
        }

        if (health.heartHistory.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().height(m.dp(24f)),
            horizontalArrangement = Arrangement.spacedBy(m.dp(4f)),
            verticalAlignment = Alignment.Bottom,
          ) {
            health.heartHistory.forEach { bpm ->
              val ratio = ((bpm - 40f) / 140f).coerceIn(0.18f, 1f)
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .height(m.dp(22f * ratio))
                    .clip(RoundedCornerShape(50))
                    .background(WatchHeartCrimson.copy(alpha = 0.78f))
              )
            }
          }
        }

        health.heartStatusMessage?.let { msg ->
          Text(
            text = msg,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
            color = WatchTextSecondary,
          )
        }

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(50))
              .background(
                if (health.isMeasuringHeart) WatchSurfaceElevated else WatchHeartCrimson
              )
              .clickable {
                if (!health.heartPermissionGranted) {
                  heartPermLauncher.launch(Manifest.permission.BODY_SENSORS)
                } else if (health.isMeasuringHeart) {
                  onStopHeartMeasure()
                } else {
                  onStartHeartMeasure()
                }
              }
              .padding(vertical = m.dp(7f))
              .testTag("measure_heart_rate_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text =
              when {
                !health.heartPermissionGranted -> "Izinkan Sensor Tubuh"
                health.isMeasuringHeart -> "Berhenti Mengukur"
                else -> "Ukur BPM Sekarang"
              },
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
            color = if (health.isMeasuringHeart) WatchTextPrimary else Color.White,
          )
        }
      }
    }
  }
}
