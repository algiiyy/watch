package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.AppDrawerStyle
import com.example.model.WatchAppItem
import com.example.ui.components.DrawableAppIcon
import com.example.ui.components.WatchAppBadgeIcon
import com.example.ui.components.WatchHeaderBar
import com.example.ui.components.WatchStyledCircleIcon
import com.example.ui.components.resolveWatchIconCategory
import com.example.ui.theme.LocalWatchMetrics
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceElevated
import com.example.ui.theme.WatchTextMuted
import com.example.ui.theme.WatchTextPrimary
import com.example.ui.theme.WatchTextSecondary
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class HexCoord(val q: Int, val r: Int, val ring: Int)

private fun generateHexSpiralCoords(count: Int): List<HexCoord> {
  if (count <= 0) return emptyList()
  val result = ArrayList<HexCoord>(count)
  result.add(HexCoord(0, 0, 0))
  if (result.size >= count) return result

  // 6 axial hex directions
  val dirs =
    arrayOf(
      1 to 0,
      0 to 1,
      -1 to 1,
      -1 to 0,
      0 to -1,
      1 to -1,
    )

  var ring = 1
  while (result.size < count) {
    var q = -ring
    var r = ring
    // Start at corner (dir 4 moved outward) -> standard hex ring walk
    q = 0
    r = -ring
    for (side in 0 until 6) {
      val (dq, dr) = dirs[side]
      for (step in 0 until ring) {
        if (result.size >= count) break
        result.add(HexCoord(q, r, ring))
        q += dq
        r += dr
      }
      if (result.size >= count) break
    }
    ring++
  }
  return result
}

@Composable
fun AppLauncherScreen(
  nowMillis: Long,
  apps: List<WatchAppItem>,
  drawerStyle: AppDrawerStyle,
  useWatchStyleIcons: Boolean,
  searchQuery: String,
  powerSaverMode: Boolean,
  onSearchQueryChange: (String) -> Unit,
  onToggleDrawerStyle: (AppDrawerStyle) -> Unit,
  onAppClick: (WatchAppItem) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val m = LocalWatchMetrics.current
  var showSearch by remember { mutableStateOf(false) }

  val filteredApps =
    remember(apps, searchQuery) {
      if (searchQuery.isBlank()) apps
      else apps.filter { it.label.contains(searchQuery.trim(), ignoreCase = true) }
    }

  Box(modifier = modifier.fillMaxSize().background(WatchBlack)) {
    AnimatedContent(
      targetState = drawerStyle,
      transitionSpec = {
        (fadeIn(tween(180)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.65f)))
          .togetherWith(fadeOut(tween(140)) + scaleOut(targetScale = 0.90f))
      },
      label = "drawer_style_transition",
      modifier = Modifier.fillMaxSize(),
    ) { mode ->
      if (mode == AppDrawerStyle.HONEYCOMB_GRID) {
        Box(modifier = Modifier.fillMaxSize()) {
          if (filteredApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Text(
                text = "Aplikasi tidak ditemukan",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = m.sp(11.5f)),
                color = WatchTextSecondary,
              )
            }
          } else {
            HoneycombBubbleCluster(
              apps = filteredApps,
              nowMillis = nowMillis,
              useWatchStyleIcons = useWatchStyleIcons,
              powerSaverMode = powerSaverMode,
              onAppClick = onAppClick,
            )
          }

          // Floating minimal watchOS corner controls over the honeycomb
          Row(
            modifier =
              Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = m.dp(6f), vertical = m.dp(4f)),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .size(m.dp(26f))
                  .clip(CircleShape)
                  .background(WatchSurfaceElevated.copy(alpha = 0.82f))
                  .border(0.6.dp, Color(0x28FFFFFF), CircleShape)
                  .clickable(onClick = onBack)
                  .testTag("apps_back_button"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Kembali",
                tint = WatchTextPrimary,
                modifier = Modifier.size(m.dp(17f)),
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(m.dp(4f))) {
              Box(
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .size(m.dp(26f))
                    .clip(CircleShape)
                    .background(WatchSurfaceElevated.copy(alpha = 0.82f))
                    .border(0.6.dp, Color(0x28FFFFFF), CircleShape)
                    .clickable { showSearch = !showSearch }
                    .testTag("apps_search_toggle"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                  contentDescription = "Cari aplikasi",
                  tint = WatchTextPrimary,
                  modifier = Modifier.size(m.dp(13f)),
                )
              }
              Box(
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .size(m.dp(26f))
                    .clip(CircleShape)
                    .background(WatchSurfaceElevated.copy(alpha = 0.82f))
                    .border(0.6.dp, Color(0x28FFFFFF), CircleShape)
                    .clickable { onToggleDrawerStyle(AppDrawerStyle.WATCH_LIST) }
                    .testTag("apps_layout_toggle"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ViewList,
                  contentDescription = "Ubah ke tampilan daftar",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(m.dp(13f)),
                )
              }
            }
          }

          if (showSearch) {
            SearchPillBar(
              searchQuery = searchQuery,
              onSearchQueryChange = onSearchQueryChange,
              modifier =
                Modifier
                  .align(Alignment.TopCenter)
                  .padding(top = m.dp(34f), start = m.dp(8f), end = m.dp(8f)),
            )
          }
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          WatchHeaderBar(
            title = "Aplikasi",
            nowMillis = nowMillis,
            onBack = onBack,
            backTestTag = "apps_back_button",
            trailingContent = {
              Box(
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .size(m.dp(26f))
                    .clip(CircleShape)
                    .background(WatchSurfaceElevated)
                    .clickable { showSearch = !showSearch }
                    .testTag("apps_search_toggle"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                  contentDescription = "Cari aplikasi",
                  tint = WatchTextPrimary,
                  modifier = Modifier.size(m.dp(14f)),
                )
              }
              Box(
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .size(m.dp(26f))
                    .clip(CircleShape)
                    .background(WatchSurfaceElevated)
                    .clickable { onToggleDrawerStyle(AppDrawerStyle.HONEYCOMB_GRID) }
                    .testTag("apps_layout_toggle"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Apps,
                  contentDescription = "Ubah ke Honeycomb",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(m.dp(14f)),
                )
              }
            },
          )

          if (showSearch) {
            SearchPillBar(
              searchQuery = searchQuery,
              onSearchQueryChange = onSearchQueryChange,
              modifier = Modifier.padding(horizontal = m.dp(8f), vertical = m.dp(3f)),
            )
          }

          if (filteredApps.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
              Text(
                text = "Aplikasi tidak ditemukan",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = m.sp(11.5f)),
                color = WatchTextSecondary,
              )
            }
          } else {
            WatchAppList(
              apps = filteredApps,
              nowMillis = nowMillis,
              useWatchStyleIcons = useWatchStyleIcons,
              powerSaverMode = powerSaverMode,
              onAppClick = onAppClick,
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SearchPillBar(
  searchQuery: String,
  onSearchQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(50))
        .background(WatchSurfaceElevated.copy(alpha = 0.94f))
        .border(0.8.dp, Color(0x33FFFFFF), RoundedCornerShape(50))
        .padding(horizontal = m.dp(10f), vertical = m.dp(6f)),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Filled.Search,
      contentDescription = null,
      tint = WatchTextMuted,
      modifier = Modifier.size(m.dp(13f)),
    )
    Spacer(modifier = Modifier.width(m.dp(6f)))
    Box(modifier = Modifier.weight(1f)) {
      if (searchQuery.isEmpty()) {
        Text(
          text = "Cari aplikasi…",
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = m.sp(11f)),
          color = WatchTextMuted,
        )
      }
      BasicTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        singleLine = true,
        textStyle =
          MaterialTheme.typography.bodyMedium.copy(
            fontSize = m.sp(11f),
            color = WatchTextPrimary,
          ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth().testTag("apps_search_input"),
      )
    }
  }
}

@Composable
private fun HoneycombBubbleCluster(
  apps: List<WatchAppItem>,
  nowMillis: Long,
  useWatchStyleIcons: Boolean,
  powerSaverMode: Boolean,
  onAppClick: (WatchAppItem) -> Unit,
) {
  val m = LocalWatchMetrics.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()

  val hexCoords = remember(apps.size) { generateHexSpiralCoords(apps.size) }
  val baseBubbleDp = m.dp(44f)
  val spacingPx = with(density) { m.dp(47f).toPx() }
  val baseBubblePx = with(density) { baseBubbleDp.toPx() }

  val panOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
  val jellySettle = remember { Animatable(1f) }

  // Compute bounding box of the hex cluster for smooth spring clamping
  val maxHexRadiusPx =
    remember(hexCoords, spacingPx) {
      var maxDist = 0f
      hexCoords.forEach { h ->
        val x = spacingPx * (h.q + h.r * 0.5f)
        val y = spacingPx * (sqrt(3f) / 2f * h.r)
        val d = hypot(x, y)
        if (d > maxDist) maxDist = d
      }
      maxDist
    }

  BoxWithConstraints(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("apps_honeycomb_grid")
        .pointerInput(apps.size, maxHexRadiusPx) {
          val velocityTracker = VelocityTracker()
          val panLimit = (maxHexRadiusPx * 0.85f).coerceAtLeast(spacingPx * 0.6f)
          detectDragGestures(
            onDragStart = {
              velocityTracker.resetTracking()
              scope.launch { panOffset.stop() }
            },
            onDrag = { change, dragAmount ->
              change.consume()
              velocityTracker.addPosition(change.uptimeMillis, change.position)
              val targetX = (panOffset.value.x + dragAmount.x).coerceIn(-panLimit * 1.25f, panLimit * 1.25f)
              val targetY = (panOffset.value.y + dragAmount.y).coerceIn(-panLimit * 1.25f, panLimit * 1.25f)
              scope.launch {
                panOffset.snapTo(Offset(targetX, targetY))
              }
            },
            onDragEnd = {
              val velocity = velocityTracker.calculateVelocity()
              val projectedX = (panOffset.value.x + velocity.x * 0.14f).coerceIn(-panLimit, panLimit)
              val projectedY = (panOffset.value.y + velocity.y * 0.14f).coerceIn(-panLimit, panLimit)
              scope.launch {
                panOffset.animateTo(
                  targetValue = Offset(projectedX, projectedY),
                  animationSpec =
                    spring(
                      dampingRatio = 0.68f,
                      stiffness = Spring.StiffnessMediumLow,
                    ),
                )
              }
              if (!powerSaverMode) {
                scope.launch {
                  jellySettle.snapTo(1.06f)
                  jellySettle.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.42f, stiffness = 360f),
                  )
                }
              }
            },
          )
        }
  ) {
    val widthPx = constraints.maxWidth.toFloat()
    val heightPx = constraints.maxHeight.toFloat()
    val centerX = widthPx / 2f
    val centerY = heightPx / 2f
    val edgeRadius = (minOf(widthPx, heightPx) * 0.56f).coerceAtLeast(1f)

    apps.forEachIndexed { index, app ->
      val coord = hexCoords[index]
      val rawX = spacingPx * (coord.q + coord.r * 0.5f)
      val rawY = spacingPx * (sqrt(3f) / 2f * coord.r)

      val posX = rawX + panOffset.value.x
      val posY = rawY + panOffset.value.y
      val distFromCenter = hypot(posX, posY)

      // Spherical watchOS fisheye scale + inward curve near watch edges
      val normalizedDist = (distFromCenter / edgeRadius).coerceIn(0f, 1.35f)
      val fisheyeScale =
        when {
          normalizedDist < 0.35f -> 1.08f - (normalizedDist * 0.14f)
          normalizedDist < 1.0f -> 1.03f - ((normalizedDist - 0.35f) * 0.52f)
          else -> (0.69f - ((normalizedDist - 1.0f) * 0.75f)).coerceAtLeast(0.26f)
        }
      val edgePull = 1f - (normalizedDist * normalizedDist * 0.09f).coerceAtMost(0.14f)

      // Staggered radial jelly pop-up entrance animation matching the video reference
      val popProgress = remember(app.id) { Animatable(if (powerSaverMode) 1f else 0f) }
      LaunchedEffect(app.id, powerSaverMode) {
        if (powerSaverMode) {
          popProgress.snapTo(1f)
        } else {
          popProgress.snapTo(0f)
          // Center bubble pops immediately, outer hex rings cascade smoothly
          val delayMs = (coord.ring * 52L) + ((index % 6) * 14L)
          delay(delayMs)
          popProgress.animateTo(
            targetValue = 1f,
            animationSpec =
              spring(
                dampingRatio = 0.44f,
                stiffness = 340f,
              ),
          )
        }
      }

      val interactionSource = remember { MutableInteractionSource() }
      val isPressed by interactionSource.collectIsPressedAsState()
      val pressScale = remember { Animatable(1f) }
      LaunchedEffect(isPressed) {
        if (!powerSaverMode) {
          pressScale.animateTo(
            targetValue = if (isPressed) 0.84f else 1f,
            animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
          )
        }
      }

      // Subtle organic jelly squash/stretch during pop-in overshoot
      val p = popProgress.value
      val jellySquashX =
        if (powerSaverMode || p >= 0.999f) 1f
        else 1f + ((p - 1f) * 0.25f)
      val jellySquashY =
        if (powerSaverMode || p >= 0.999f) 1f
        else 1f - ((p - 1f) * 0.18f)

      val finalScaleX = (p * fisheyeScale * pressScale.value * jellySettle.value * jellySquashX).coerceAtLeast(0f)
      val finalScaleY = (p * fisheyeScale * pressScale.value * jellySettle.value * jellySquashY).coerceAtLeast(0f)
      val bubbleAlpha = (p * 1.4f).coerceIn(0f, 1f) * if (normalizedDist > 1.15f) 0.45f else 1f

      val screenX = centerX + (posX * edgePull) - (baseBubblePx / 2f)
      val screenY = centerY + (posY * edgePull) - (baseBubblePx / 2f) + with(density) { m.dp(6f).toPx() }

      Box(
        modifier =
          Modifier
            .offset { IntOffset(screenX.roundToInt(), screenY.roundToInt()) }
            .size(baseBubbleDp)
            .graphicsLayer {
              scaleX = finalScaleX
              scaleY = finalScaleY
              alpha = bubbleAlpha
            }
            .clip(CircleShape)
            .clickable(
              interactionSource = interactionSource,
              indication = null,
              onClick = { onAppClick(app) },
            )
            .testTag("app_item_${app.id}"),
        contentAlignment = Alignment.Center,
      ) {
        val styledCategory = if (useWatchStyleIcons) resolveWatchIconCategory(app) else null
        if (styledCategory != null) {
          WatchStyledCircleIcon(
            category = styledCategory,
            label = app.label,
            nowMillis = nowMillis,
            powerSaverMode = powerSaverMode,
            modifier = Modifier.fillMaxSize(),
          )
        } else if (app.builtInDestination != null) {
          WatchAppBadgeIcon(
            destination = app.builtInDestination,
            label = app.label,
            accentColor = Color(app.accentColorHex),
            powerSaverMode = powerSaverMode,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          DrawableAppIcon(
            drawable = app.iconDrawable,
            contentDescription = app.label,
            fallbackLetter = app.label,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
          )
        }
      }
    }
  }
}

@Composable
private fun WatchAppList(
  apps: List<WatchAppItem>,
  nowMillis: Long,
  useWatchStyleIcons: Boolean,
  powerSaverMode: Boolean,
  onAppClick: (WatchAppItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  val m = LocalWatchMetrics.current
  LazyColumn(
    modifier = modifier.testTag("apps_list_view"),
    contentPadding = PaddingValues(horizontal = m.dp(8f), vertical = m.dp(6f)),
    verticalArrangement = Arrangement.spacedBy(m.dp(6f)),
  ) {
    items(apps, key = { it.id }) { app ->
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(m.dp(16f)))
            .background(WatchSurface)
            .clickable { onAppClick(app) }
            .padding(horizontal = m.dp(8f), vertical = m.dp(6f))
            .testTag("app_list_item_${app.id}"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val styledCategory = if (useWatchStyleIcons) resolveWatchIconCategory(app) else null
        if (styledCategory != null) {
          WatchStyledCircleIcon(
            category = styledCategory,
            label = app.label,
            nowMillis = nowMillis,
            powerSaverMode = powerSaverMode,
            modifier = Modifier.size(m.dp(32f)),
          )
        } else if (app.builtInDestination != null) {
          WatchAppBadgeIcon(
            destination = app.builtInDestination,
            label = app.label,
            accentColor = Color(app.accentColorHex),
            powerSaverMode = powerSaverMode,
            modifier = Modifier.size(m.dp(32f)),
          )
        } else {
          DrawableAppIcon(
            drawable = app.iconDrawable,
            contentDescription = app.label,
            fallbackLetter = app.label,
            modifier = Modifier.size(m.dp(32f)).clip(CircleShape),
          )
        }
        Spacer(modifier = Modifier.width(m.dp(8f)))
        Text(
          text = app.label,
          style = MaterialTheme.typography.titleMedium.copy(fontSize = m.sp(12f)),
          color = WatchTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
