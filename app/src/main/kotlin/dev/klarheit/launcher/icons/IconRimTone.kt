package dev.klarheit.launcher.icons

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlin.math.roundToInt

/**
 * Which rim an icon tile draws over its artwork (006 IC1/IC2): the classic white
 * glass highlight, or a dark edge for icons whose own edge is too light for white
 * to be visible.
 */
enum class IconRimTone { Light, Dark }

/**
 * Picks the [IconRimTone] from the icon's outer edge, the band the rim sits on.
 * A white rim disappears on a white plate, so icons whose edge band is brighter
 * than [LIGHT_EDGE_LUMINANCE] (perceived luminance, 0..1) get the dark rim instead.
 */
object IconRimToneDetector {
    /** Above this mean perceived luminance the white rim would lose contrast. */
    const val LIGHT_EDGE_LUMINANCE = 0.68f

    private const val SAMPLES_PER_EDGE = 5
    private const val EDGE_INSET_RATIO = 1f / 24f
    private const val SPAN_START = 0.25f
    private const val SPAN_END = 0.75f

    fun forBitmap(bitmap: ImageBitmap): IconRimTone {
        val source = bitmap.asAndroidBitmap()
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return IconRimTone.Light
        val edge = minOf(width, height)
        val inset = (edge * EDGE_INSET_RATIO).roundToInt().coerceIn(0, (edge - 1) / 2)
        val nearX = width - 1 - inset
        val nearY = height - 1 - inset
        var sum = 0f
        var count = 0

        fun sample(x: Int, y: Int) {
            val pixel = source.getPixel(x, y)
            if (android.graphics.Color.alpha(pixel) < 128) return
            val r = android.graphics.Color.red(pixel)
            val g = android.graphics.Color.green(pixel)
            val b = android.graphics.Color.blue(pixel)
            sum += (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            count++
        }

        // Sample the straight stretches of all four sides, staying away from the
        // squircle-curved corners where the bitmap is clipped away.
        for (i in 0 until SAMPLES_PER_EDGE) {
            val t = SPAN_START + (SPAN_END - SPAN_START) * i / (SAMPLES_PER_EDGE - 1)
            val x = (width * t).roundToInt().coerceIn(0, width - 1)
            val y = (height * t).roundToInt().coerceIn(0, height - 1)
            sample(x, inset)
            sample(x, nearY)
            sample(inset, y)
            sample(nearX, y)
        }
        if (count == 0) return IconRimTone.Light
        return if (sum / count > LIGHT_EDGE_LUMINANCE) IconRimTone.Dark else IconRimTone.Light
    }
}
