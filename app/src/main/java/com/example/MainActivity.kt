package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.WatchLauncherRoot
import com.example.viewmodel.WatchLauncherViewModel

class MainActivity : ComponentActivity() {

  private val viewModel: WatchLauncherViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
    )

    setContent {
      val state by viewModel.uiState.collectAsStateWithLifecycle()

      LaunchedEffect(
        state.systemControl.screenBrightness,
        state.preferences.powerSaverEnabled,
        state.destination,
      ) {
        val attrs = window.attributes
        val targetBrightness =
          when {
            state.destination == com.example.model.WatchDestination.FLASHLIGHT -> 1.0f
            state.preferences.powerSaverEnabled ->
              state.systemControl.screenBrightness.coerceAtMost(0.45f)
            else -> state.systemControl.screenBrightness
          }
        attrs.screenBrightness = targetBrightness
        window.attributes = attrs
      }

      WatchLauncherRoot(state = state, viewModel = viewModel)
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshSystemControlState()
    viewModel.refreshPermissionsAndSensors()
    viewModel.refreshMusicSync()
    viewModel.loadInstalledApps()
  }
}
