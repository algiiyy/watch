package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.ActivityRingCanvas
import com.example.ui.components.WatchHeaderBar
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchOrange
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import com.example.viewmodel.TimerUiState
import java.util.Locale

@Composable
fun TimerStopwatchScreen(
  nowMillis: Long,
  timerState: TimerUiState,
  onSelectPreset: (Int) -> Unit,
  onToggleTimer: () -> Unit,
  onToggleStopwatch: () -> Unit,
  onLapOrResetStopwatch: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Timer, 1 = Stopwatch

  Column(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    WatchHeaderBar(
      title = if (selectedTab == 0) "Timer" else "Stopwatch",
      nowMillis = nowMillis,
      onBack = onBack,
      backTestTag = "timer_back_button",
    )

    // Compact segmented tab pill
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = m.dp(8f))
          .clip(RoundedCornerShape(50))
          .background(WatchSurface)
          .padding(m.dp(2f)),
      horizontalArrangement = Arrangement.spacedBy(m.dp(2f)),
    ) {
      listOf("Timer", "Stopwatch").forEachIndexed { idx, label ->
        val active = selectedTab == idx
        Box(
          modifier =
            Modifier
              .weight(1f)
              .clip(RoundedCornerShape(50))
              .background(if (active) WatchOrange else Color.Transparent)
              .clickable { selectedTab = idx }
              .padding(vertical = m.dp(5f))
              .testTag("timer_tab_$idx"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
            color = if (active) WatchBlack else WatchTextSecondary,
          )
        }
      }
    }

    if (selectedTab == 0) {
      Column(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(m.dp(8f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        val progress =
          if (timerState.timerPresetSeconds <= 0) 0f
          else timerState.timerRemainingSeconds.toFloat() / timerState.timerPresetSeconds.toFloat()
        val mins = timerState.timerRemainingSeconds / 60
        val secs = timerState.timerRemainingSeconds % 60

        Box(modifier = Modifier.size(m.dp(86f)), contentAlignment = Alignment.Center) {
          ActivityRingCanvas(
            progress = progress,
            ringColor = WatchOrange,
            strokeWidth = m.dp(6f),
            modifier = Modifier.fillMaxSize(),
          )
          Text(
            text = String.format(Locale.US, "%02d:%02d", mins, secs),
            style =
              MaterialTheme.typography.headlineSmall.copy(
                fontFamily = WatchDisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = m.sp(21f),
              ),
            color = WatchTextPrimary,
          )
        }

        // Preset chips
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(m.dp(4f)),
        ) {
          listOf(60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m").forEach { (sec, label) ->
            val selected = timerState.timerPresetSeconds == sec
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(50))
                  .background(if (selected) WatchOrange.copy(alpha = 0.25f) else WatchSurface)
                  .clickable { onSelectPreset(sec) }
                  .padding(vertical = m.dp(5f))
                  .testTag("timer_preset_$label"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
                color = if (selected) WatchOrange else WatchTextSecondary,
              )
            }
          }
        }

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(50))
              .background(if (timerState.isTimerRunning) WatchSurfaceElevated else WatchOrange)
              .clickable(onClick = onToggleTimer)
              .padding(vertical = m.dp(7f))
              .testTag("timer_start_pause_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (timerState.isTimerRunning) "Jeda" else "Mulai",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11.5f)),
            color = if (timerState.isTimerRunning) WatchTextPrimary else WatchBlack,
          )
        }
      }
    } else {
      Column(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(m.dp(8f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        val totalTenths = timerState.stopwatchMillis / 100L
        val swMins = (totalTenths / 600L)
        val swSecs = ((totalTenths / 10L) % 60L)
        val swTenth = (totalTenths % 10L)

        Text(
          text = String.format(Locale.US, "%02d:%02d.%d", swMins, swSecs, swTenth),
          style =
            MaterialTheme.typography.displayMedium.copy(
              fontFamily = WatchDisplayFont,
              fontWeight = FontWeight.Bold,
              fontSize = m.sp(28f),
            ),
          color = WatchCyan,
          modifier = Modifier.padding(top = m.dp(6f)),
        )

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(vertical = m.dp(4f)),
          verticalArrangement = Arrangement.spacedBy(m.dp(3f)),
        ) {
          itemsIndexed(timerState.laps) { idx, lapMillis ->
            val lTenths = lapMillis / 100L
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(m.dp(8f)))
                  .background(WatchSurface)
                  .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Putaran ${timerState.laps.size - idx}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
                color = WatchTextSecondary,
              )
              Text(
                text =
                  String.format(
                    Locale.US,
                    "%02d:%02d.%d",
                    lTenths / 600L,
                    (lTenths / 10L) % 60L,
                    lTenths % 10L,
                  ),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
                color = WatchTextPrimary,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(m.dp(6f)),
        ) {
          Box(
            modifier =
              Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .background(WatchSurfaceElevated)
                .clickable(onClick = onLapOrResetStopwatch)
                .padding(vertical = m.dp(7f))
                .testTag("stopwatch_lap_reset_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (timerState.isStopwatchRunning) "Putaran" else "Reset",
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
              color = WatchTextPrimary,
            )
          }
          Box(
            modifier =
              Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .background(if (timerState.isStopwatchRunning) Color(0xFFFF453A) else WatchCyan)
                .clickable(onClick = onToggleStopwatch)
                .padding(vertical = m.dp(7f))
                .testTag("stopwatch_start_stop_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (timerState.isStopwatchRunning) "Berhenti" else "Mulai",
              style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
              color = if (timerState.isStopwatchRunning) Color.White else WatchBlack,
            )
          }
        }
      }
    }
  }
}

@Composable
fun FlashlightScreen(
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  var isWarmMode by remember { mutableStateOf(false) }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(if (isWarmMode) Color(0xFFFFE4B5) else Color.White)
        .clickable { isWarmMode = !isWarmMode }
        .padding(m.dp(12f))
        .testTag("flashlight_surface"),
  ) {
    Column(
      modifier = Modifier.align(Alignment.Center),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
    ) {
      Icon(
        imageVector = Icons.Filled.FlashlightOn,
        contentDescription = "Senter Layar",
        tint = Color(0xFF1F222A),
        modifier = Modifier.size(m.dp(32f)),
      )
      Text(
        text = if (isWarmMode) "Cahaya Hangat" else "Senter Penuh",
        style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11.5f)),
        color = Color(0xFF1F222A),
      )
      Text(
        text = "Ketuk layar untuk ganti warna",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
        color = Color(0xFF4B5563),
      )
    }

    Box(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(50))
          .background(Color(0xFF14161B))
          .clickable(onClick = onBack)
          .padding(horizontal = m.dp(16f), vertical = m.dp(7f))
          .testTag("flashlight_close_btn"),
    ) {
      Text(
        text = "Tutup Senter",
        style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(11f)),
        color = Color.White,
      )
    }
  }
}
