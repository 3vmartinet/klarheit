package dev.klarheit.launcher.icons

import android.graphics.Color
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 011 research R2/R3: finds an icon tile's white background and replaces it.
 *
 * - A pixel is *near-white* when opaque, light (perceived luminance ≥ [MIN_LUMINANCE]) and without a
 *   visible hue (chroma ≤ [MAX_CHROMA]).
 * - A tile has a *white background* when, on each of its four sides, at least [MIN_SIDE_SHARE] of the
 *   outer-silhouette samples are near-white (so a band across the middle, a gradient or a band along
 *   one edge leaves the icon unchanged).
 * - The *white region* is the near-white area connected to the tile border (4-connected flood fill)
 *   plus every near-white area enclosed by the logo of at least [MIN_ENCLOSED_SHARE] of the tile
 *   (holes such as Maps' pin, Brave's lion face, bicycle wheels). Smaller specks are glints inside
 *   a colored logo and are kept. *(Changed 2026-12-20 at the owner's request: enclosed white was kept.)*
 * - Anti-aliased logo pixels next to the region are un-blended from white against the local logo
 *   color, so neither a pale fringe nor a faded solid logo remains.
 *
 * Works on ARGB pixel arrays so it is unit-tested without a device.
 */
object WhiteBackgroundEditor {
    enum class Mode { DARK, TRANSPARENT }

    const val MIN_LUMINANCE = 0.90f
    const val MAX_CHROMA = 24
    const val MIN_SIDE_SHARE = 0.90f
    /** Enclosed near-white areas smaller than this share of the tile are kept (glints, not holes). */
    const val MIN_ENCLOSED_SHARE = 0.0005f
    private const val OPAQUE_ALPHA = 230
    private const val CLEAR_ALPHA = 16
    private const val EDGE_BAND = 2
    private const val LOGO_PROBE = 3
    private const val SOLID_COVERAGE = 0.98f

    fun isNearWhite(pixel: Int): Boolean {
        if (Color.alpha(pixel) < OPAQUE_ALPHA) return false
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        val chroma = maxOf(r, g, b) - minOf(r, g, b)
        return chroma <= MAX_CHROMA && luminance(r, g, b) >= MIN_LUMINANCE
    }

    /** Research R2: each side of the outline must be at least [MIN_SIDE_SHARE] near-white. */
    fun hasWhiteBackground(pixels: IntArray, width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return false
        val rim = (minOf(width, height) / 48).coerceAtLeast(1)
        val white = IntArray(4)
        val total = IntArray(4)
        fun scan(side: Int, range: IntProgression, pixelAt: (Int) -> Int) {
            var seen = 0
            for (i in range) {
                val pixel = pixelAt(i)
                if (Color.alpha(pixel) >= OPAQUE_ALPHA) {
                    if (seen++ == rim) {
                        total[side]++
                        if (isNearWhite(pixel)) white[side]++
                        return
                    }
                }
            }
        }
        for (y in 0 until height) {
            val row = y * width
            scan(0, 0 until width) { pixels[row + it] }
            scan(1, width - 1 downTo 0) { pixels[row + it] }
        }
        for (x in 0 until width) {
            scan(2, 0 until height) { pixels[it * width + x] }
            scan(3, height - 1 downTo 0) { pixels[it * width + x] }
        }
        return (0 until 4).all { side -> total[side] > 0 && white[side] >= total[side] * MIN_SIDE_SHARE }
    }

    /**
     * Replaces the white region in place. Returns true when the tile was changed; a tile without a
     * white background is left untouched and returns false.
     */
    fun edit(pixels: IntArray, width: Int, height: Int, mode: Mode, darkArgb: Int): Boolean {
        if (!hasWhiteBackground(pixels, width, height)) return false
        val filled = floodFromBorder(pixels, width, height)
        fillEnclosed(pixels, filled, width, height)
        val source = pixels.copyOf()
        val dark = darkArgb or OPAQUE_BLACK
        var changed = false
        for (i in pixels.indices) {
            if (filled[i]) {
                pixels[i] = if (mode == Mode.DARK) dark else Color.TRANSPARENT
                changed = true
            }
        }
        if (!changed) return false
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                if (filled[i]) continue
                val pixel = source[i]
                if (Color.alpha(pixel) < CLEAR_ALPHA || isNearWhite(pixel)) continue
                unblend(source, filled, width, height, x, y, mode, dark)?.let { pixels[i] = it }
            }
        }
        return true
    }

    private fun floodFromBorder(pixels: IntArray, width: Int, height: Int): BooleanArray {
        val filled = BooleanArray(width * height)
        val queue = IntArray(width * height)
        var head = 0
        var tail = 0
        fun passable(i: Int) = isNearWhite(pixels[i]) || Color.alpha(pixels[i]) < CLEAR_ALPHA
        fun seed(i: Int) {
            if (!filled[i] && passable(i)) {
                filled[i] = true
                queue[tail++] = i
            }
        }
        for (x in 0 until width) {
            seed(x)
            seed((height - 1) * width + x)
        }
        for (y in 0 until height) {
            seed(y * width)
            seed(y * width + width - 1)
        }
        while (head < tail) {
            val i = queue[head++]
            val x = i % width
            val y = i / width
            if (x > 0) seed(i - 1)
            if (x < width - 1) seed(i + 1)
            if (y > 0) seed(i - width)
            if (y < height - 1) seed(i + width)
        }
        return filled
    }

    /** Adds each enclosed near-white area (4-connected) of at least [MIN_ENCLOSED_SHARE] of the tile. */
    private fun fillEnclosed(pixels: IntArray, filled: BooleanArray, width: Int, height: Int) {
        val minArea = (width * height * MIN_ENCLOSED_SHARE).toInt().coerceAtLeast(4)
        val seen = BooleanArray(width * height)
        val queue = IntArray(width * height)
        for (start in pixels.indices) {
            if (filled[start] || seen[start] || !isNearWhite(pixels[start])) continue
            var head = 0
            var tail = 0
            seen[start] = true
            queue[tail++] = start
            while (head < tail) {
                val i = queue[head++]
                val x = i % width
                fun visit(n: Int) {
                    if (!seen[n] && !filled[n] && isNearWhite(pixels[n])) {
                        seen[n] = true
                        queue[tail++] = n
                    }
                }
                if (x > 0) visit(i - 1)
                if (x < width - 1) visit(i + 1)
                if (i >= width) visit(i - width)
                if (i < width * (height - 1)) visit(i + width)
            }
            if (tail >= minArea) for (k in 0 until tail) filled[queue[k]] = true
        }
    }

    /**
     * Research R3: a logo pixel within [EDGE_BAND] px of the region is un-blended against the logo
     * color `L` found [LOGO_PROBE] px further from the region: coverage `a = |c − W| / |L − W|`.
     * Solid pixels (a ≥ [SOLID_COVERAGE]) are left as they are (returns null).
     */
    private fun unblend(
        source: IntArray,
        filled: BooleanArray,
        width: Int,
        height: Int,
        x: Int,
        y: Int,
        mode: Mode,
        dark: Int,
    ): Int? {
        var dx = 0
        var dy = 0
        var near = false
        for (oy in -EDGE_BAND..EDGE_BAND) {
            for (ox in -EDGE_BAND..EDGE_BAND) {
                val nx = x + ox
                val ny = y + oy
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
                if (filled[ny * width + nx]) {
                    near = true
                    dx -= ox
                    dy -= oy
                }
            }
        }
        if (!near) return null
        val pixel = source[y * width + x]
        val length = sqrt((dx * dx + dy * dy).toFloat())
        var logo = pixel
        if (length > 0f) {
            val lx = (x + dx / length * LOGO_PROBE).roundToInt()
            val ly = (y + dy / length * LOGO_PROBE).roundToInt()
            if (lx in 0 until width && ly in 0 until height) {
                val li = ly * width + lx
                val candidate = source[li]
                if (!filled[li] && !isNearWhite(candidate) && Color.alpha(candidate) >= OPAQUE_ALPHA) {
                    logo = candidate
                }
            }
        }
        if (distanceFromWhite(logo) <= distanceFromWhite(pixel)) {
            logo = strongestNeighbor(source, filled, width, height, x, y) ?: pixel
        }
        val logoDistance = distanceFromWhite(logo)
        if (logoDistance <= 0f) return null
        val coverage = (distanceFromWhite(pixel) / logoDistance).coerceIn(0f, 1f)
        if (coverage >= SOLID_COVERAGE) return null
        val r = Color.red(logo)
        val g = Color.green(logo)
        val b = Color.blue(logo)
        return when (mode) {
            Mode.TRANSPARENT -> {
                val alpha = (coverage * Color.alpha(pixel)).roundToInt().coerceIn(0, 255)
                Color.argb(alpha, r, g, b)
            }
            Mode.DARK -> Color.rgb(
                mix(Color.red(dark), r, coverage),
                mix(Color.green(dark), g, coverage),
                mix(Color.blue(dark), b, coverage),
            )
        }
    }

    /**
     * Fallback when the probe away from the white fails (a thin tip of the logo, where 3 px further
     * is white again): the most saturated logo pixel within [LOGO_PROBE] px.
     */
    private fun strongestNeighbor(source: IntArray, filled: BooleanArray, width: Int, height: Int, x: Int, y: Int): Int? {
        var best: Int? = null
        var bestDistance = distanceFromWhite(source[y * width + x])
        for (oy in -LOGO_PROBE..LOGO_PROBE) {
            for (ox in -LOGO_PROBE..LOGO_PROBE) {
                val nx = x + ox
                val ny = y + oy
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue
                val i = ny * width + nx
                val candidate = source[i]
                if (filled[i] || Color.alpha(candidate) < OPAQUE_ALPHA || isNearWhite(candidate)) continue
                val distance = distanceFromWhite(candidate)
                if (distance > bestDistance) {
                    bestDistance = distance
                    best = candidate
                }
            }
        }
        return best
    }

    private fun mix(from: Int, to: Int, t: Float): Int = (from + (to - from) * t).roundToInt().coerceIn(0, 255)

    private fun distanceFromWhite(pixel: Int): Float {
        val r = 255 - Color.red(pixel)
        val g = 255 - Color.green(pixel)
        val b = 255 - Color.blue(pixel)
        return sqrt((r * r + g * g + b * b).toFloat())
    }

    private fun luminance(r: Int, g: Int, b: Int): Float = (0.299f * r + 0.587f * g + 0.114f * b) / 255f

    private const val OPAQUE_BLACK = 0xFF000000.toInt()
}
