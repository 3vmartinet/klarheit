package dev.klarheit.launcher.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import dev.klarheit.launcher.icons.FullBleedIconRenderer
import dev.klarheit.launcher.icons.IconStyle
import dev.klarheit.launcher.model.IconBackground

/**
 * 011 research R5: the icon style every app icon renders with. Without a provider (tests that
 * compose surfaces directly) it is Original. `HomeScreen` provides `null` until the saved choice
 * is known, and icons load nothing meanwhile, so a saved look never flashes as Original.
 */
val LocalIconStyle = compositionLocalOf<IconStyle?> { IconStyle.ORIGINAL }

/** 011 research R4/R5: null while [background] is unknown; the dark color follows the system palette. */
@Composable
fun rememberIconStyle(background: IconBackground?): IconStyle? {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val darkArgb = remember(context, configuration) { systemDarkColor(context) }
    return remember(background, darkArgb) { background?.let { IconStyle(it, darkArgb) } }
}

/**
 * The system's dark-theme background color (research R4), used in light and dark mode alike:
 * Android 14+ `system_background_dark`, Android 12–13 `system_neutral1_900`, else the launcher's
 * neutral plate.
 */
fun systemDarkColor(context: Context): Int = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
        context.getColor(android.R.color.system_background_dark)
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        context.getColor(android.R.color.system_neutral1_900)
    else -> FullBleedIconRenderer.DARK_NEUTRAL_PLATE
} or 0xFF000000.toInt()
