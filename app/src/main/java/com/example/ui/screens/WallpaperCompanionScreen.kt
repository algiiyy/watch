package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.WatchHeaderBar
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.WatchBatteryGreen
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import com.example.util.QrCodeEncoder

@Composable
fun WallpaperCompanionScreen(
  nowMillis: Long,
  companionUrl: String,
  hasCustomWallpaper: Boolean,
  onPickLocalImage: (Uri) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  val scrollState = rememberScrollState()
  val qrMatrix =
    remember(companionUrl) {
      if (companionUrl.isNotBlank()) QrCodeEncoder.encode(companionUrl) else null
    }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        onPickLocalImage(uri)
      }
    }

  Column(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    WatchHeaderBar(
      title = "Hubung HP",
      nowMillis = nowMillis,
      onBack = onBack,
      backTestTag = "companion_back_button",
    )

    Column(
      modifier =
        Modifier
          .weight(1f)
          .verticalScroll(scrollState)
          .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
    ) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(WatchSurface)
            .padding(horizontal = m.dp(8f), vertical = m.dp(4f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Wifi,
          contentDescription = null,
          tint = WatchBatteryGreen,
          modifier = Modifier.size(m.dp(12f)),
        )
        Spacer(modifier = Modifier.width(m.dp(4f)))
        Text(
          text = "Scan QR dari HP (Wi-Fi sama)",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9.5f)),
          color = WatchTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Crisp white QR frame for instant camera scanning
      if (qrMatrix != null) {
        Box(
          modifier =
            Modifier
              .size(m.dp(116f))
              .clip(RoundedCornerShape(m.dp(12f)))
              .background(Color.White)
              .padding(m.dp(7f))
              .testTag("companion_qr_code"),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val moduleSize = size.minDimension / qrMatrix.size.toFloat()
            for (y in 0 until qrMatrix.size) {
              for (x in 0 until qrMatrix.size) {
                if (qrMatrix.get(x, y)) {
                  drawRect(
                    color = Color.Black,
                    topLeft = Offset(x * moduleSize, y * moduleSize),
                    size = Size(moduleSize + 0.4f, moduleSize + 0.4f),
                  )
                }
              }
            }
          }
        }
      } else {
        Box(
          modifier =
            Modifier
              .size(m.dp(100f))
              .clip(RoundedCornerShape(m.dp(12f)))
              .background(WatchSurface),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.QrCode2,
            contentDescription = "Memuat QR",
            tint = WatchCyan,
            modifier = Modifier.size(m.dp(40f)),
          )
        }
      }

      // Readable direct URL link
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(m.dp(10f)))
            .background(WatchSurface)
            .border(0.8.dp, WatchCyan.copy(alpha = 0.35f), RoundedCornerShape(m.dp(10f)))
            .padding(horizontal = m.dp(8f), vertical = m.dp(5f)),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = companionUrl.ifBlank { "Menghubungkan server lokal…" },
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(9f)),
          color = WatchCyan,
          textAlign = TextAlign.Center,
        )
        Text(
          text =
            if (hasCustomWallpaper) "Wallpaper siap • Ubah lewat link di HP"
            else "Buka link di browser HP untuk ganti wallpaper & setelan",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = m.sp(8.5f)),
          color = WatchTextSecondary,
          textAlign = TextAlign.Center,
        )
      }

      // Zero-permission local Photo Picker fallback / direct device option
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(WatchSurfaceElevated)
            .clickable {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            }
            .padding(horizontal = m.dp(10f), vertical = m.dp(7f))
            .testTag("pick_local_wallpaper_btn"),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.PhotoLibrary,
          contentDescription = null,
          tint = WatchCyan,
          modifier = Modifier.size(m.dp(14f)),
        )
        Spacer(modifier = Modifier.width(m.dp(5f)))
        Text(
          text = "Pilih Foto Perangkat",
          style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10.5f)),
          color = WatchTextPrimary,
        )
      }
      Spacer(modifier = Modifier.height(m.dp(2f)))
    }
  }
}
