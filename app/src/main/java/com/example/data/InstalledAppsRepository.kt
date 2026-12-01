package com.example.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.model.WatchAppItem
import com.example.model.WatchDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsRepository(private val context: Context) {

  private val builtInWatchApps: List<WatchAppItem> =
    listOf(
      WatchAppItem(
        id = "builtin_health",
        label = "Aktivitas",
        builtInDestination = WatchDestination.HEALTH,
        accentColorHex = 0xFFFA114F,
      ),
      WatchAppItem(
        id = "builtin_heart",
        label = "Detak Jantung",
        builtInDestination = WatchDestination.HEALTH,
        accentColorHex = 0xFFFF2D55,
      ),
      WatchAppItem(
        id = "builtin_notif",
        label = "Notifikasi",
        builtInDestination = WatchDestination.NOTIFICATIONS,
        accentColorHex = 0xFF0A84FF,
      ),
      WatchAppItem(
        id = "builtin_control",
        label = "Kontrol",
        builtInDestination = WatchDestination.CONTROL_CENTER,
        accentColorHex = 0xFF00D4FF,
      ),
      WatchAppItem(
        id = "builtin_timer",
        label = "Timer",
        builtInDestination = WatchDestination.TIMER,
        accentColorHex = 0xFFFF9F0A,
      ),
      WatchAppItem(
        id = "builtin_flashlight",
        label = "Senter",
        builtInDestination = WatchDestination.FLASHLIGHT,
        accentColorHex = 0xFFF5F7FA,
      ),
      WatchAppItem(
        id = "builtin_settings",
        label = "Pengaturan",
        builtInDestination = WatchDestination.SETTINGS,
        accentColorHex = 0xFF8E8E93,
      ),
    )

  suspend fun loadAllApps(): List<WatchAppItem> =
    withContext(Dispatchers.IO) {
      val pm = context.packageManager
      val mainIntent =
        Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
      val resolveInfos =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION")
          pm.queryIntentActivities(mainIntent, 0)
        }

      val selfPackage = context.packageName
      val externalApps =
        resolveInfos
          .asSequence()
          .filter { it.activityInfo.packageName != selfPackage }
          .mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            val cls = info.activityInfo.name
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
            if (label.isEmpty()) return@mapNotNull null
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
            WatchAppItem(
              id = "${pkg}_$cls",
              label = label,
              packageName = pkg,
              activityName = cls,
              iconDrawable = icon,
            )
          }
          .distinctBy { it.id }
          .sortedBy { it.label.lowercase() }
          .toList()

      builtInWatchApps + externalApps
    }

  fun launchExternalApp(app: WatchAppItem): Boolean {
    val pkg = app.packageName ?: return false
    val cls = app.activityName
    return runCatching {
        val intent =
          if (!cls.isNullOrBlank()) {
            Intent(Intent.ACTION_MAIN).apply {
              addCategory(Intent.CATEGORY_LAUNCHER)
              component = ComponentName(pkg, cls)
              flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
          } else {
            context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          }
        if (intent != null) {
          context.startActivity(intent)
          true
        } else {
          false
        }
      }
      .getOrDefault(false)
  }
}
