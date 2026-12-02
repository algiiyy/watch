package com.example

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w184dp-h227dp-209dpi")
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app name matches Kronos Watch`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Kronos Watch", appName)
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun `lock screen unlocks to home watch face and opens control center and qr companion`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lock_unlock_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_apps_pill").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("apps_honeycomb_grid").assertIsDisplayed()

    composeTestRule.onNodeWithTag("apps_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_control_bar").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("toggle_preview_ratio_btn").assertDoesNotExist()
    composeTestRule.onNodeWithTag("control_music_sync_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("music_play_pause_btn").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("music_next_btn").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("music_prev_btn").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("music_vol_up_btn").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("music_vol_down_btn").performScrollTo().performClick()

    composeTestRule.onNodeWithTag("control_open_settings").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_open_companion_qr_btn").performScrollTo().performClick()
    composeTestRule.waitUntilAtLeastOneExists(hasTestTag("companion_qr_code"), timeoutMillis = 3000L)
    composeTestRule.onNodeWithTag("companion_qr_code").assertIsDisplayed()
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun `charging connection triggers watchOS charging popup with percentage and tap to dismiss`() {
    composeTestRule.waitForIdle()
    val context = ApplicationProvider.getApplicationContext<Context>()

    val batteryIntent =
      android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).apply {
        putExtra(android.os.BatteryManager.EXTRA_LEVEL, 78)
        putExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        putExtra(
          android.os.BatteryManager.EXTRA_STATUS,
          android.os.BatteryManager.BATTERY_STATUS_CHARGING,
        )
        putExtra(
          android.os.BatteryManager.EXTRA_PLUGGED,
          android.os.BatteryManager.BATTERY_PLUGGED_WIRELESS,
        )
      }
    context.sendBroadcast(batteryIntent)
    context.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_POWER_CONNECTED))

    composeTestRule.waitUntilAtLeastOneExists(
      hasTestTag("charging_popup_overlay"),
      timeoutMillis = 3000L,
    )
    composeTestRule.onNodeWithTag("charging_popup_overlay").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("charging_popup_percent", useUnmergedTree = true)
      .assertIsDisplayed()
    composeTestRule.onNodeWithTag("charging_popup_pin_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("charging_popup_overlay").performClick()
    composeTestRule.waitUntilDoesNotExist(
      hasTestTag("charging_popup_overlay"),
      timeoutMillis = 3000L,
    )
  }
}
