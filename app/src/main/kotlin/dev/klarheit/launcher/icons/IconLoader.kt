package dev.klarheit.launcher.icons

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.UserManager
import androidx.compose.ui.graphics.asImageBitmap
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 011 research R5 test seam: where an app's icon drawable comes from. Production reads
 * [LauncherApps]; JVM tests (where LauncherApps lists no activities) pass synthetic drawables.
 */
fun interface IconSource {
    fun drawable(app: InstalledApp): Drawable?
}

/** The production [IconSource]: the activity's unbadged icon from [LauncherApps]. */
class LauncherAppsIconSource(private val context: Context) : IconSource {
    private val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager: UserManager = context.getSystemService(UserManager::class.java)

    override fun drawable(app: InstalledApp): Drawable? {
        val user = userManager.getUserForSerialNumber(app.key.userSerial) ?: return null
        val info = launcherApps
            .getActivityList(app.key.packageName, user)
            .firstOrNull { it.componentName.className == app.key.className }
            ?: return null
        // Unbadged: the work-profile indicator is drawn by AppIcon, and the
        // system badge would wrap adaptive icons and force the OEM mask.
        return info.getIcon(context.resources.displayMetrics.densityDpi)
    }
}

/**
 * Loads app icons off the main thread and caches them by key + update + size (+ the 011 icon
 * style's effective key part, empty for Original so Original keys are unchanged).
 */
class IconLoader(
    context: Context,
    private val cache: IconCache = IconCache(IconCache.defaultMaxBytes()),
    private val source: IconSource = LauncherAppsIconSource(context),
) {
    fun cached(app: InstalledApp, sizePx: Int, style: IconStyle = IconStyle.ORIGINAL): LoadedIcon? =
        cache.get(cacheKey(app, sizePx, style.effectiveFor(app)))

    suspend fun load(app: InstalledApp, sizePx: Int, style: IconStyle = IconStyle.ORIGINAL): LoadedIcon? {
        if (sizePx <= 0) return null
        val size = sizePx.coerceAtLeast(1)
        val effective = style.effectiveFor(app)
        val key = cacheKey(app, size, effective)
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val drawable = source.drawable(app) ?: return@runCatching null
                AppDiagnostics.log(
                    "ICONBG011 load style=${effective.background} suspended=${app.isSuspended} app=${app.key.stableId}",
                )
                val rendered = FullBleedIconRenderer.render(drawable, size, effective)
                LoadedIcon(rendered.bitmap.asImageBitmap(), rendered.edited).also { icon ->
                    cache.put(key, icon, rendered.bitmap.allocationByteCount)
                }
            }.onFailure { error ->
                AppDiagnostics.log("Icon load failed for ${app.key.stableId}: ${error.message}")
            }.getOrNull()
        }
    }

    private fun cacheKey(app: InstalledApp, sizePx: Int, effective: IconStyle): String {
        val base = "${app.key.stableId}:${app.lastUpdateTime}:$sizePx"
        val part = effective.cacheKeyPart
        return if (part.isEmpty()) base else "$base:$part"
    }
}
