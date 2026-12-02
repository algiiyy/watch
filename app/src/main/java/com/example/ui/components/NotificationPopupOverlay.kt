package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.WatchNotification
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.PowerSaverGreen
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchCyan
import com.example.ui.theme.WatchDisplayFont
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val WatchOsSlideEase = CubicBezierEasing(0.18f, 1.0f, 0.32f, 1.0f)

@Composable
fun NotificationPopupOverlay(
  notification: WatchNotification?,
  powerSaverMode: Boolean,
  onOpenNotification: (WatchNotification) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val visible = notification != null
  BackHandler(enabled = visible, onBack = onDismiss)

  val enterTransition =
    if (powerSaverMode) {
      fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 2 }
    } else {
      slideInVertically(
        animationSpec = tween(durationMillis = 390, easing = WatchOsSlideEase),
        initialOffsetY = { it },
      ) +
        fadeIn(animationSpec = tween(durationMillis = 250)) +
        scaleIn(
          initialScale = 0.92f,
          animationSpec = tween(durationMillis = 360, easing = WatchOsSlideEase),
        )
    }

  val exitTransition =
    if (powerSaverMode) {
      fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 }
    } else {
      slideOutVertically(
        animationSpec = tween(durationMillis = 260, easing = FastOutLinearInEasing),
        targetOffsetY = { it },
      ) + fadeOut(animationSpec = tween(durationMillis = 190))
    }

  AnimatedVisibility(
    visible = visible,
    enter = enterTransition,
    exit = exitTransition,
    modifier = modifier.fillMaxSize(),
  ) {
    notification?.let { notif ->
      NotificationPopupContent(
        notification = notif,
        powerSaverMode = powerSaverMode,
        onOpenNotification = { onOpenNotification(notif) },
        onDismiss = onDismiss,
      )
    }
  }
}

@Composable
private fun NotificationPopupContent(
  notification: WatchNotification,
  powerSaverMode: Boolean,
  onOpenNotification: () -> Unit,
  onDismiss: () -> Unit,
) {
  val m = LocalWatchMetrics.current
  val scope = rememberCoroutineScope()
  val dragOffsetY = remember(notification.key) { Animatable(0f) }

  LaunchedEffect(notification.key) { dragOffsetY.snapTo(0f) }

  val brandSpec = remember(notification.packageName, notification.appName) {
    resolveNotificationBrand(notification.packageName, notification.appName)
  }
  val avatarImage = remember(notification.avatarBitmap) { notification.avatarBitmap?.asImageBitmap() }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors =
              if (powerSaverMode) {
                listOf(WatchBlack.copy(alpha = 0.94f), WatchBlack.copy(alpha = 0.98f))
              } else {
                listOf(
                  Color(0xCC020408),
                  Color(0xEB070A12),
                  Color(0xF5030509),
                )
              }
          )
        )
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss,
        )
        .padding(horizontal = m.dp(10f), vertical = m.dp(10f))
        .testTag("notif_popup_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
          .graphicsLayer {
            val fadeFactor = (1f - (dragOffsetY.value / 260f)).coerceIn(0.35f, 1f)
            alpha = fadeFactor
          }
          .pointerInput(notification.key) {
            detectVerticalDragGestures(
              onDragEnd = {
                if (dragOffsetY.value > 72f) {
                  onDismiss()
                } else {
                  scope.launch {
                    dragOffsetY.animateTo(
                      0f,
                      spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                    )
                  }
                }
              },
              onDragCancel = {
                scope.launch { dragOffsetY.animateTo(0f, tween(180)) }
              },
              onVerticalDrag = { _, dragAmount ->
                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                scope.launch { dragOffsetY.snapTo(next) }
              },
            )
          }
          .clip(RoundedCornerShape(m.dp(26f)))
          .background(
            Brush.verticalGradient(
              colors =
                if (powerSaverMode) {
                  listOf(Color(0xFF0E1410), Color(0xFF090D0A))
                } else {
                  listOf(
                    Color(0xE6222633),
                    Color(0xEE141720),
                    Color(0xF50D1017),
                  )
                }
            )
          )
          .border(
            width = 1.dp,
            brush =
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color.White.copy(alpha = 0.34f),
                    brandSpec.accent.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.10f),
                  )
              ),
            shape = RoundedCornerShape(m.dp(26f)),
          )
          .clickable(onClick = onOpenNotification)
          .padding(horizontal = m.dp(12f), vertical = m.dp(11f))
          .testTag("notif_popup_card"),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
    ) {
      // Subtle top watchOS drag handle
      Box(
        modifier =
          Modifier
            .width(m.dp(28f))
            .height(m.dp(3.5f))
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.28f))
      )

      // Top-center circular Avatar / App Icon + bottom-right overlapping mini badge (watchOS style)
      Box(
        modifier = Modifier.size(m.dp(60f)),
        contentAlignment = Alignment.Center,
      ) {
        if (avatarImage != null) {
          Image(
            bitmap = avatarImage,
            contentDescription = notification.title,
            contentScale = ContentScale.Crop,
            modifier =
              Modifier
                .size(m.dp(54f))
                .clip(CircleShape)
                .border(1.2.dp, Color.White.copy(alpha = 0.32f), CircleShape),
          )
        } else if (notification.appIcon != null) {
          DrawableAppIcon(
            drawable = notification.appIcon,
            contentDescription = notification.appName,
            fallbackLetter = notification.appName,
            modifier =
              Modifier
                .size(m.dp(54f))
                .clip(CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
          )
        } else {
          BrandCircleEmblem(
            brand = brandSpec,
            powerSaverMode = powerSaverMode,
            modifier = Modifier.size(m.dp(54f)),
          )
        }

        // Overlapping bottom-right app badge (just like watchOS WhatsApp popup in reference video)
        Box(
          modifier =
            Modifier
              .align(Alignment.BottomEnd)
              .size(m.dp(23f))
              .clip(CircleShape)
              .background(Color(0xFF141720))
              .padding(m.dp(2f)),
          contentAlignment = Alignment.Center,
        ) {
          BrandCircleEmblem(
            brand = brandSpec,
            powerSaverMode = powerSaverMode,
            modifier = Modifier.fillMaxSize(),
            mini = true,
          )
        }
      }

      // App source badge (shows "via Bluetooth" when received from paired phone)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier =
          Modifier
            .clip(RoundedCornerShape(50))
            .background(brandSpec.accent.copy(alpha = 0.18f))
            .padding(horizontal = m.dp(7f), vertical = m.dp(2f)),
      ) {
        if (notification.isFromBluetooth) {
          Icon(
            imageVector = Icons.Filled.Bluetooth,
            contentDescription = null,
            tint = WatchCyan,
            modifier = Modifier.size(m.dp(9.5f)),
          )
          Spacer(modifier = Modifier.width(m.dp(2.5f)))
        }
        Text(
          text =
            if (notification.isFromBluetooth) "${notification.appName} • BT"
            else notification.appName,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.SemiBold,
              fontSize = m.sp(8.8f),
            ),
          color = if (powerSaverMode) PowerSaverGreen else brandSpec.accent,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Centered Sender / Title
      Text(
        text = notification.title,
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontFamily = WatchDisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = m.sp(14.5f),
          ),
        color = WatchTextPrimary,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("notif_popup_title"),
      )

      // Centered Message Preview
      Text(
        text = notification.text,
        style =
          MaterialTheme.typography.bodyMedium.copy(
            fontSize = m.sp(11.5f),
            lineHeight = m.sp(14.5f),
          ),
        color = WatchTextPrimary.copy(alpha = 0.86f),
        textAlign = TextAlign.Center,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("notif_popup_text"),
      )

      Spacer(modifier = Modifier.height(m.dp(2f)))

      // Quick actions row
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
              .background(Color.White.copy(alpha = 0.14f))
              .clickable(onClick = onDismiss)
              .padding(vertical = m.dp(6f))
              .testTag("notif_popup_dismiss_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Tutup",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = m.sp(10f)),
            color = WatchTextSecondary,
          )
        }

        Box(
          modifier =
            Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(50))
              .background(
                if (powerSaverMode) PowerSaverGreen.copy(alpha = 0.28f)
                else brandSpec.accent.copy(alpha = 0.88f)
              )
              .clickable(onClick = onOpenNotification)
              .padding(vertical = m.dp(6f))
              .testTag("notif_popup_open_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Lihat",
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = m.sp(10f),
              ),
            color = Color.White,
          )
        }
      }
    }
  }
}

private data class NotifBrandSpec(
  val accent: Color,
  val gradient: List<Color>,
  val iconType: BrandIconType,
)

private enum class BrandIconType {
  CHAT_PHONE, // WhatsApp
  CHAT, // Messages / Messenger / Telegram
  CAMERA_RING, // Instagram
  MUSIC, // Apple Music / Spotify
  PLAY, // YouTube / TikTok
  MAIL, // Gmail
  CALL, // Phone
  GENERIC,
}

private fun resolveNotificationBrand(pkg: String, appName: String): NotifBrandSpec {
  val key = "$pkg $appName".lowercase()
  return when {
    key.contains("whatsapp") ->
      NotifBrandSpec(
        accent = Color(0xFF25D366),
        gradient = listOf(Color(0xFF47EB7E), Color(0xFF1EBE57)),
        iconType = BrandIconType.CHAT_PHONE,
      )
    key.contains("instagram") || key.contains("burbn") ->
      NotifBrandSpec(
        accent = Color(0xFFE1306C),
        gradient = listOf(Color(0xFFF77737), Color(0xFFE1306C), Color(0xFF833AB4)),
        iconType = BrandIconType.CAMERA_RING,
      )
    key.contains("telegram") || key.contains("telegra") ->
      NotifBrandSpec(
        accent = Color(0xFF2AABEE),
        gradient = listOf(Color(0xFF37B9F7), Color(0xFF1C8CD4)),
        iconType = BrandIconType.CHAT,
      )
    key.contains("messenger") || key.contains("orca") ->
      NotifBrandSpec(
        accent = Color(0xFF0099FF),
        gradient = listOf(Color(0xFF00B2FF), Color(0xFF006AFF)),
        iconType = BrandIconType.CHAT,
      )
    key.contains("tiktok") || key.contains("musically") ->
      NotifBrandSpec(
        accent = Color(0xFFFF0050),
        gradient = listOf(Color(0xFF25F4EE), Color(0xFF141418), Color(0xFFFE2C55)),
        iconType = BrandIconType.PLAY,
      )
    key.contains("apple.music") || key.contains("music") ->
      NotifBrandSpec(
        accent = Color(0xFFFA2D48),
        gradient = listOf(Color(0xFFFF5E78), Color(0xFFFA2D48)),
        iconType = BrandIconType.MUSIC,
      )
    key.contains("spotify") ->
      NotifBrandSpec(
        accent = Color(0xFF1DB954),
        gradient = listOf(Color(0xFF2CE06B), Color(0xFF159B43)),
        iconType = BrandIconType.MUSIC,
      )
    key.contains("gmail") || key.contains("mail") ->
      NotifBrandSpec(
        accent = Color(0xFFEA4335),
        gradient = listOf(Color(0xFFFF5C4D), Color(0xFFD93025)),
        iconType = BrandIconType.MAIL,
      )
    key.contains("dialer") || key.contains("phone") || key.contains("telepon") ->
      NotifBrandSpec(
        accent = Color(0xFF30D158),
        gradient = listOf(Color(0xFF5CE66D), Color(0xFF28CD41)),
        iconType = BrandIconType.CALL,
      )
    key.contains("sms") || key.contains("pesan") || key.contains("messaging") ->
      NotifBrandSpec(
        accent = Color(0xFF30D158),
        gradient = listOf(Color(0xFF64E878), Color(0xFF24B33D)),
        iconType = BrandIconType.CHAT,
      )
    else ->
      NotifBrandSpec(
        accent = WatchCyan,
        gradient = listOf(Color(0xFF32ADE6), Color(0xFF0A84FF)),
        iconType = BrandIconType.GENERIC,
      )
  }
}

@Composable
private fun BrandCircleEmblem(
  brand: NotifBrandSpec,
  powerSaverMode: Boolean,
  modifier: Modifier = Modifier,
  mini: Boolean = false,
) {
  val bgBrush =
    if (powerSaverMode) {
      Brush.verticalGradient(listOf(Color(0xFF142A18), Color(0xFF0B170D)))
    } else {
      Brush.linearGradient(brand.gradient)
    }

  Box(
    modifier = modifier.clip(CircleShape).background(bgBrush),
    contentAlignment = Alignment.Center,
  ) {
    val iconRatio = if (mini) 0.58f else 0.54f
    val tint = if (powerSaverMode) PowerSaverGreen else Color.White
    when (brand.iconType) {
      BrandIconType.CHAT_PHONE -> {
        Icon(
          imageVector = Icons.Filled.Call,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.fillMaxSize(iconRatio),
        )
      }
      BrandIconType.CAMERA_RING -> {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
          drawRoundRect(
            color = tint,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.13f),
            cornerRadius =
              androidx.compose.ui.geometry.CornerRadius(
                size.minDimension * 0.28f,
                size.minDimension * 0.28f,
              ),
          )
          drawCircle(
            color = tint,
            radius = size.minDimension * 0.22f,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.11f),
          )
          drawCircle(
            color = tint,
            radius = size.minDimension * 0.065f,
            center = Offset(size.width * 0.74f, size.height * 0.26f),
          )
        }
      }
      BrandIconType.CHAT ->
        Icon(
          imageVector = Icons.Filled.ChatBubble,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.fillMaxSize(iconRatio),
        )
      BrandIconType.MUSIC ->
        Icon(
          imageVector = Icons.Filled.MusicNote,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.fillMaxSize(iconRatio),
        )
      BrandIconType.PLAY ->
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.fillMaxSize(iconRatio + 0.08f),
        )
      BrandIconType.MAIL ->
        Icon(
          imageVector = Icons.Filled.Email,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.fillMaxSize(iconRatio),
        )
      BrandIconType.CALL ->
        Icon(
          imageVector = Icons.Filled.Call,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.fillMaxSize(iconRatio),
        )
      BrandIconType.GENERIC ->
        Icon(
          imageVector = Icons.Filled.Notifications,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.fillMaxSize(iconRatio),
        )
    }
  }
}
