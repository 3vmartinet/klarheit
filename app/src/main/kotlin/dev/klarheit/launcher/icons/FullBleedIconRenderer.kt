package dev.klarheit.launcher.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import dev.klarheit.launcher.model.IconBackground

/**
 * Renders an app icon so its background fills the whole square tile edge to edge
 * (003 FR-004..FR-006). The squircle clip is applied later by the composable, so
 * no OEM mask (usually a circle) is ever baked into the bitmap.
 */
object FullBleedIconRenderer {

    /** Neutral plate for icons without a determinable background colour (FR-006). */
    const val DARK_NEUTRAL_PLATE: Int = 0xFF1C1C1E.toInt()

    /** A rendered tile and whether the 011 white-background editor changed it. */
    class Rendered(val bitmap: Bitmap, val edited: Boolean)

    fun render(drawable: Drawable, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (drawable is AdaptiveIconDrawable && (drawable.background != null || drawable.foreground != null)) {
            drawAdaptiveLayers(drawable, canvas, size)
        } else {
            drawLegacy(drawable, canvas, size)
        }
        return bitmap
    }

    /**
     * 011: renders as [render] does, then, for Dark or Transparent, replaces an edge-connected
     * white background (research R2/R3). Original output is exactly [render]'s (contract IR1).
     */
    fun render(drawable: Drawable, size: Int, style: IconStyle): Rendered {
        val bitmap = render(drawable, size)
        val mode = when (style.background) {
            IconBackground.ORIGINAL -> return Rendered(bitmap, edited = false)
            IconBackground.DARK -> WhiteBackgroundEditor.Mode.DARK
            IconBackground.TRANSPARENT -> WhiteBackgroundEditor.Mode.TRANSPARENT
        }
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        val edited = WhiteBackgroundEditor.edit(pixels, size, size, mode, style.darkArgb)
        if (edited) bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
        return Rendered(bitmap, edited)
    }

    /**
     * Adaptive layers are 108 × 108 with the 72 × 72 centre visible; draw them
     * un-masked so the centre maps onto the full tile.
     */
    private fun drawAdaptiveLayers(drawable: AdaptiveIconDrawable, canvas: Canvas, size: Int) {
        val inset = size / 4
        val left = -inset
        val right = size + inset
        val background = drawable.background
        if (background != null) {
            background.setBounds(left, left, right, right)
            background.draw(canvas)
        } else {
            canvas.drawColor(DARK_NEUTRAL_PLATE)
        }
        drawable.foreground?.let { foreground ->
            foreground.setBounds(left, left, right, right)
            foreground.draw(canvas)
        }
    }

    /**
     * Legacy / pre-masked circular icons: paint a plate from the icon's own outer
     * colour, then draw the artwork uncropped on top.
     */
    private fun drawLegacy(drawable: Drawable, canvas: Canvas, size: Int) {
        val artwork = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(artwork))
        val pixels = IntArray(size * size)
        artwork.getPixels(pixels, 0, size, 0, 0, size, size)
        canvas.drawColor(samplePlateColor(pixels, size))
        canvas.drawBitmap(artwork, 0f, 0f, null)
        artwork.recycle()
    }

    /**
     * Picks the dominant opaque colour on the icon's outer silhouette: for every
     * scan line and column, the first opaque pixel met from each edge. Colours are
     * bucketed (4 bits per channel) and the winning bucket's average is returned.
     * Returns [DARK_NEUTRAL_PLATE] if no colour reaches [MIN_SHARE] of samples.
     */
    fun samplePlateColor(pixels: IntArray, size: Int): Int {
        if (size <= 0 || pixels.size < size * size) return DARK_NEUTRAL_PLATE
        val counts = HashMap<Int, IntArray>() // bucket -> [count, rSum, gSum, bSum]
        var samples = 0
        fun add(pixel: Int) {
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            val bucket = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
            val acc = counts.getOrPut(bucket) { IntArray(4) }
            acc[0]++
            acc[1] += r
            acc[2] += g
            acc[3] += b
            samples++
        }
        // Step inward a few pixels past the anti-aliased rim before sampling.
        val rim = (size / 48).coerceAtLeast(1)
        fun scan(range: IntProgression, pixelAt: (Int) -> Int) {
            var seen = 0
            for (i in range) {
                val pixel = pixelAt(i)
                if (Color.alpha(pixel) >= OPAQUE_ALPHA) {
                    if (seen++ == rim) {
                        add(pixel)
                        return
                    }
                }
            }
        }
        for (line in 0 until size) {
            val row = line * size
            scan(0 until size) { pixels[row + it] }
            scan(size - 1 downTo 0) { pixels[row + it] }
            scan(0 until size) { pixels[it * size + line] }
            scan(size - 1 downTo 0) { pixels[it * size + line] }
        }
        if (samples == 0) return DARK_NEUTRAL_PLATE
        val best = counts.values.maxBy { it[0] }
        if (best[0] < samples * MIN_SHARE) return DARK_NEUTRAL_PLATE
        return Color.rgb(best[1] / best[0], best[2] / best[0], best[3] / best[0])
    }

    private const val OPAQUE_ALPHA = 230
    private const val MIN_SHARE = 0.35f
}
