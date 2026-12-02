package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppDrawerStyle
import com.example.model.WatchFaceStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.watchDataStore: DataStore<Preferences> by preferencesDataStore(name = "kronos_watch_prefs")

data class WatchPreferences(
  val watchFaceStyle: WatchFaceStyle = WatchFaceStyle.MODULAR_ULTRA,
  val appDrawerStyle: AppDrawerStyle = AppDrawerStyle.HONEYCOMB_GRID,
  val powerSaverEnabled: Boolean = false,
  val pinLockEnabled: Boolean = false,
  val pinCode: String = "1234",
  val stepGoal: Int = 6000,
  val stepBaselineDate: String = "",
  val stepBaselineCounter: Float = -1f,
  val lastHeartRateBpm: Int = 0,
  val lastHeartRateTimestamp: Long = 0L,
  val previewWatchRatioOnLargeScreen: Boolean = true,
  val useWatchStyleIcons: Boolean = true,
  val customWallpaperPath: String = "",
  val wallpaperUpdatedAt: Long = 0L,
  val onboardingPermissionsDismissed: Boolean = false,
  val phoneBridgeModeEnabled: Boolean = false,
)

class WatchPreferencesRepository(private val context: Context) {

  private object Keys {
    val WATCH_FACE = stringPreferencesKey("watch_face")
    val DRAWER_STYLE = stringPreferencesKey("drawer_style")
    val POWER_SAVER = booleanPreferencesKey("power_saver")
    val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
    val PIN_CODE = stringPreferencesKey("pin_code")
    val STEP_GOAL = intPreferencesKey("step_goal")
    val STEP_BASELINE_DATE = stringPreferencesKey("step_baseline_date")
    val STEP_BASELINE_COUNTER = floatPreferencesKey("step_baseline_counter")
    val LAST_BPM = intPreferencesKey("last_bpm")
    val LAST_BPM_TIME = stringPreferencesKey("last_bpm_time")
    val PREVIEW_WATCH_RATIO = booleanPreferencesKey("preview_watch_ratio")
    val USE_WATCH_STYLE_ICONS = booleanPreferencesKey("use_watch_style_icons")
    val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
    val WALLPAPER_UPDATED_AT = stringPreferencesKey("wallpaper_updated_at")
    val ONBOARDING_PERMISSIONS_DISMISSED = booleanPreferencesKey("onboarding_permissions_dismissed")
    val PHONE_BRIDGE_MODE = booleanPreferencesKey("phone_bridge_mode")
  }

  val preferencesFlow: Flow<WatchPreferences> =
    context.watchDataStore.data.map { prefs ->
      val face =
        runCatching {
            WatchFaceStyle.valueOf(prefs[Keys.WATCH_FACE] ?: WatchFaceStyle.MODULAR_ULTRA.name)
          }
          .getOrDefault(WatchFaceStyle.MODULAR_ULTRA)
      val drawer =
        runCatching {
            AppDrawerStyle.valueOf(prefs[Keys.DRAWER_STYLE] ?: AppDrawerStyle.HONEYCOMB_GRID.name)
          }
          .getOrDefault(AppDrawerStyle.HONEYCOMB_GRID)
      WatchPreferences(
        watchFaceStyle = face,
        appDrawerStyle = drawer,
        powerSaverEnabled = prefs[Keys.POWER_SAVER] ?: false,
        pinLockEnabled = prefs[Keys.PIN_LOCK_ENABLED] ?: false,
        pinCode = prefs[Keys.PIN_CODE] ?: "1234",
        stepGoal = prefs[Keys.STEP_GOAL] ?: 6000,
        stepBaselineDate = prefs[Keys.STEP_BASELINE_DATE] ?: "",
        stepBaselineCounter = prefs[Keys.STEP_BASELINE_COUNTER] ?: -1f,
        lastHeartRateBpm = prefs[Keys.LAST_BPM] ?: 0,
        lastHeartRateTimestamp = prefs[Keys.LAST_BPM_TIME]?.toLongOrNull() ?: 0L,
        previewWatchRatioOnLargeScreen = prefs[Keys.PREVIEW_WATCH_RATIO] ?: true,
        useWatchStyleIcons = prefs[Keys.USE_WATCH_STYLE_ICONS] ?: true,
        customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
        wallpaperUpdatedAt = prefs[Keys.WALLPAPER_UPDATED_AT]?.toLongOrNull() ?: 0L,
        onboardingPermissionsDismissed = prefs[Keys.ONBOARDING_PERMISSIONS_DISMISSED] ?: false,
        phoneBridgeModeEnabled = prefs[Keys.PHONE_BRIDGE_MODE] ?: false,
      )
    }

  suspend fun setWatchFaceStyle(style: WatchFaceStyle) {
    context.watchDataStore.edit { it[Keys.WATCH_FACE] = style.name }
  }

  suspend fun setAppDrawerStyle(style: AppDrawerStyle) {
    context.watchDataStore.edit { it[Keys.DRAWER_STYLE] = style.name }
  }

  suspend fun setPowerSaverEnabled(enabled: Boolean) {
    context.watchDataStore.edit { it[Keys.POWER_SAVER] = enabled }
  }

  suspend fun setPinLockEnabled(enabled: Boolean) {
    context.watchDataStore.edit { it[Keys.PIN_LOCK_ENABLED] = enabled }
  }

  suspend fun setPinCode(pin: String) {
    if (pin.length == 4 && pin.all { it.isDigit() }) {
      context.watchDataStore.edit { it[Keys.PIN_CODE] = pin }
    }
  }

  suspend fun setStepGoal(goal: Int) {
    context.watchDataStore.edit { it[Keys.STEP_GOAL] = goal.coerceIn(1000, 30000) }
  }

  suspend fun setPreviewWatchRatio(enabled: Boolean) {
    context.watchDataStore.edit { it[Keys.PREVIEW_WATCH_RATIO] = enabled }
  }

  suspend fun setUseWatchStyleIcons(enabled: Boolean) {
    context.watchDataStore.edit { it[Keys.USE_WATCH_STYLE_ICONS] = enabled }
  }

  suspend fun setCustomWallpaper(path: String, timestamp: Long = System.currentTimeMillis()) {
    context.watchDataStore.edit {
      it[Keys.CUSTOM_WALLPAPER_PATH] = path
      it[Keys.WALLPAPER_UPDATED_AT] = timestamp.toString()
      it[Keys.WATCH_FACE] = WatchFaceStyle.CUSTOM_WALLPAPER.name
    }
  }

  suspend fun setOnboardingPermissionsDismissed(dismissed: Boolean) {
    context.watchDataStore.edit { it[Keys.ONBOARDING_PERMISSIONS_DISMISSED] = dismissed }
  }

  suspend fun setPhoneBridgeModeEnabled(enabled: Boolean) {
    context.watchDataStore.edit { it[Keys.PHONE_BRIDGE_MODE] = enabled }
  }

  suspend fun saveLastHeartRate(bpm: Int, timestamp: Long) {
    context.watchDataStore.edit {
      it[Keys.LAST_BPM] = bpm
      it[Keys.LAST_BPM_TIME] = timestamp.toString()
    }
  }

  suspend fun resolveTodaySteps(rawBootCounter: Float): Int {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val current = context.watchDataStore.data.first()
    val savedDate = current[Keys.STEP_BASELINE_DATE] ?: ""
    val savedBaseline = current[Keys.STEP_BASELINE_COUNTER] ?: -1f

    return if (savedDate != today || savedBaseline < 0f || rawBootCounter < savedBaseline) {
      context.watchDataStore.edit {
        it[Keys.STEP_BASELINE_DATE] = today
        it[Keys.STEP_BASELINE_COUNTER] = rawBootCounter
      }
      0
    } else {
      (rawBootCounter - savedBaseline).toInt().coerceAtLeast(0)
    }
  }
}
