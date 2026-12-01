package com.example

import com.example.model.WatchAppItem
import com.example.ui.components.WatchIconCategory
import com.example.ui.components.resolveWatchIconCategory
import com.example.util.QrCodeEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun `music and play store map to watch style icons`() {
    val musicApp = WatchAppItem(id = "music", label = "Music", packageName = "com.android.music")
    val storeApp =
      WatchAppItem(id = "store", label = "Play Store", packageName = "com.android.vending")
    val settingsApp =
      WatchAppItem(id = "settings", label = "Settings", packageName = "com.android.settings")

    assertEquals(WatchIconCategory.MUSIC, resolveWatchIconCategory(musicApp))
    assertEquals(WatchIconCategory.STORE, resolveWatchIconCategory(storeApp))
    assertEquals(WatchIconCategory.SETTINGS, resolveWatchIconCategory(settingsApp))
  }

  @Test
  fun `qr encoder produces valid matrix with finder patterns`() {
    val qr = QrCodeEncoder.encode("http://192.168.1.42:8088/?t=ab12cd")
    assertEquals(29, qr.size)
    // Top-left finder corners are dark
    assertTrue(qr.get(0, 0))
    assertTrue(qr.get(6, 0))
    assertTrue(qr.get(0, 6))
    assertTrue(qr.get(3, 3))
    // Top-right finder corners are dark
    assertTrue(qr.get(qr.size - 1, 0))
    assertTrue(qr.get(qr.size - 7, 0))
    // Bottom-left finder corners are dark
    assertTrue(qr.get(0, qr.size - 1))
    assertTrue(qr.get(0, qr.size - 7))
  }
}
