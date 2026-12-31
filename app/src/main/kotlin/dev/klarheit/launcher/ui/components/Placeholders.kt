package dev.klarheit.launcher.ui.components

import kotlin.math.absoluteValue
import androidx.compose.ui.graphics.Color

internal fun placeholderColor(seed: String): Color {
    val hue = (seed.hashCode().absoluteValue % 360).toFloat()
    return Color.hsv(hue, 0.28f, 0.38f)
}
