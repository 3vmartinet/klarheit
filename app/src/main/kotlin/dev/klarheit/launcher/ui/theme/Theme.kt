package dev.klarheit.launcher.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private val DarkScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Paper,
    background = Ink,
    onBackground = LabelOnDark,
    surface = InkElevated,
    onSurface = LabelOnDark,
    surfaceVariant = Graphite,
    onSurfaceVariant = Lavender,
    error = androidx.compose.ui.graphics.Color(0xFFFF6B6B),
)

private val LightScheme = lightColorScheme(
    primary = Accent,
    onPrimary = Paper,
    background = Paper,
    onBackground = LabelOnLight,
    surface = Cloud,
    onSurface = LabelOnLight,
    surfaceVariant = Cloud,
    onSurfaceVariant = Lavender,
    error = androidx.compose.ui.graphics.Color(0xFFB3261E),
)

@Composable
fun KlarheitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = KlarheitTypography,
        content = content,
    )
}

/** True when the system animator scale is zero (reduce motion). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
