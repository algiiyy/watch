package com.example

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.BluetoothNotificationSyncManager
import com.example.viewmodel.WatchLauncherViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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

  @Test
  fun `bluetooth notification json parser handles whatsapp payload`() {
    val json =
      """{"id":"wa_1","pkg":"com.whatsapp","app":"WhatsApp","title":"Fransis","text":"WhatsApp audio masuk","ts":1733148000000}"""
    val parsed = BluetoothNotificationSyncManager.parseNotificationJson(json)
    assertNotNull(parsed)
    assertEquals("WhatsApp", parsed?.appName)
    assertEquals("Fransis", parsed?.title)
    assertEquals("WhatsApp audio masuk", parsed?.text)
    assertTrue(parsed?.isFromBluetooth == true)
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun `lock screen unlocks through permissions setup to home, control center, and qr companion`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lock_unlock_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // First-launch permission setup overlay appears on initial unlock
    composeTestRule.waitUntilAtLeastOneExists(
      hasTestTag("permissions_setup_overlay"),
      timeoutMillis = 3000L,
    )
    composeTestRule.onNodeWithTag("permissions_setup_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("permissions_request_all_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("permissions_skip_btn").performClick()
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

    composeTestRule.onNodeWithTag("settings_open_permissions_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_phone_bridge_switch").performScrollTo().performClick()
    composeTestRule.waitUntilAtLeastOneExists(
      hasTestTag("settings_bridge_test_btn"),
      timeoutMillis = 3000L,
    )
    composeTestRule.onNodeWithTag("settings_bridge_test_btn").performScrollTo().assertIsDisplayed()
    // Turn Phone Bridge back off so default watch receiver state remains clean
    composeTestRule.onNodeWithTag("settings_phone_bridge_switch").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_open_companion_qr_btn").performScrollTo().performClick()
    composeTestRule.waitUntilAtLeastOneExists(hasTestTag("companion_qr_code"), timeoutMillis = 3000L)
    composeTestRule.onNodeWithTag("companion_qr_code").assertIsDisplayed()
  }

  @Test
  fun `watch sync hub updates music state and handles bridge media commands`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val hub = com.example.data.WatchSyncHub.get(context)

    hub.bluetoothSyncManager.handleIncomingJsonPayload(
      """{"type":"media_state","title":"Midnight City","artist":"M83","app":"Apple Music","playing":true,"vol":82}"""
    )

    val musicState = hub.musicSyncManager.state.value
    assertEquals("Midnight City", musicState.trackTitle)
    assertEquals("M83", musicState.artistName)
    assertEquals("Apple Music", musicState.sourceAppName)
    assertEquals(true, musicState.isPlaying)
    assertEquals(82, musicState.volumePercent)
    assertEquals(true, musicState.isBridgeMusicConnected)

    // Verify incoming media command executes cleanly without exception
    hub.bluetoothSyncManager.handleIncomingJsonPayload("""{"type":"media_cmd","cmd":"VOL_UP"}""")
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun `incoming bluetooth whatsapp notification displays smooth slide-up watchOS popup`() {
    composeTestRule.waitForIdle()
    val vm = ViewModelProvider(composeTestRule.activity)[WatchLauncherViewModel::class.java]
    val notif =
      BluetoothNotificationSyncManager.parseNotificationJson(
        """{"id":"wa_42","pkg":"com.whatsapp","app":"WhatsApp","title":"Fransis","text":"Jangan lupa balas WA ya!","ts":1733148000000}"""
      )!!

    composeTestRule.runOnUiThread { vm.showNotificationPopup(notif) }
    composeTestRule.waitUntilAtLeastOneExists(hasTestTag("notif_popup_overlay"), timeoutMillis = 3000L)
    composeTestRule.onNodeWithTag("notif_popup_card", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("notif_popup_title", useUnmergedTree = true)
      .assertTextEquals("Fransis")
    composeTestRule
      .onNodeWithTag("notif_popup_text", useUnmergedTree = true)
      .assertTextEquals("Jangan lupa balas WA ya!")

    composeTestRule.onNodeWithTag("notif_popup_dismiss_btn", useUnmergedTree = true).performClick()
    composeTestRule.waitUntilDoesNotExist(hasTestTag("notif_popup_overlay"), timeoutMillis = 3000L)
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
