package dev.klarheit.launcher.ui.safe

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.ui.home.HoistedWallpaper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** 010 R4: the frosted crop's long edge. */
const val BACKDROP_MAX_EDGE = 160

/** 010 R4: box-blur radius on the small crop (6–10 px). */
const val BACKDROP_BLUR_RADIUS = 8

/**
 * 010 data-model §3: the only key of the cached backdrop. [background] is the selected
 * background (not the one the image was decoded for); [imageIdentity] is
 * `System.identityHashCode` of the `ImageBitmap` in [HoistedWallpaper], 0 when none.
 * There is no theme field: the blurred crop is the same in light and dark mode.
 */
@Immutable
data class GlassBackdropKey(
    val background: HomeBackground,
    val imageIdentity: Int,
    val windowW: Int,
    val windowH: Int,
    val panel: IntRect,
)

/** 010 T014: a blurred crop and the key it was built from. */
@Immutable
data class GlassBackdrop(val key: GlassBackdropKey, val image: ImageBitmap)

/** 010 P1: the thread the last blur ran on, for tests. */
internal object GlassBlurProbe {
    @Volatile
    var lastThread: Thread? = null
}

/** 010 V11: only an image decoded for the selected background is ever blurred. */
fun shouldBlur(requested: HomeBackground, decodedFor: HomeBackground?, hasImage: Boolean): Boolean =
    requested.isImage && hasImage && decodedFor == requested

/**
 * 010 R4: the image rectangle behind [panel] (window px) when an [imageW] × [imageH] image is
 * drawn with `ContentScale.Crop`, centred, into a [windowW] × [windowH] window. Clamped to
 * the image.
 */
fun cropSourceRect(imageW: Int, imageH: Int, windowW: Int, windowH: Int, panel: IntRect): IntRect {
    val scale = max(windowW.toFloat() / imageW, windowH.toFloat() / imageH)
    val offsetX = (windowW - imageW * scale) / 2f
    val offsetY = (windowH - imageH * scale) / 2f
    fun x(v: Int) = ((v - offsetX) / scale).roundToInt().coerceIn(0, imageW)
    fun y(v: Int) = ((v - offsetY) / scale).roundToInt().coerceIn(0, imageH)
    return IntRect(x(panel.left), y(panel.top), x(panel.right), y(panel.bottom))
}

/** 010 R4: the downscaled size, long edge ≤ [maxEdge], aspect ratio kept, never below 1 px. */
fun downscaleTarget(width: Int, height: Int, maxEdge: Int = BACKDROP_MAX_EDGE): IntSize {
    val longEdge = max(width, height)
    if (longEdge <= maxEdge) return IntSize(width, height)
    val scale = maxEdge.toFloat() / longEdge
    return IntSize(
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1),
    )
}

/**
 * 010 R4: a three-pass separable box blur over ARGB [pixels] ([width] × [height]), edges
 * clamped, every channel (alpha included). Deterministic; a uniform image stays exactly uniform.
 */
fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int, passes: Int = 3): IntArray {
    if (width <= 0 || height <= 0) return IntArray(0)
    var source = pixels.copyOf()
    var target = IntArray(pixels.size)
    repeat(passes) {
        blurLine(source, target, width, height, radius, horizontal = true)
        blurLine(target, source, width, height, radius, horizontal = false)
    }
    return source
}

private fun blurLine(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int, horizontal: Boolean) {
    val lines = if (horizontal) height else width
    val length = if (horizontal) width else height
    val window = radius * 2 + 1
    for (line in 0 until lines) {
        fun at(i: Int): Int {
            val c = i.coerceIn(0, length - 1)
            return src[if (horizontal) line * width + c else c * width + line]
        }
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (i in -radius..radius) {
            val p = at(i)
            a += p ushr 24; r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
        }
        for (i in 0 until length) {
            val half = window / 2
            dst[if (horizontal) line * width + i else i * width + line] =
                (((a + half) / window) shl 24) or (((r + half) / window) shl 16) or
                    (((g + half) / window) shl 8) or ((b + half) / window)
            val out = at(i - radius)
            val inn = at(i + radius + 1)
            a += (inn ushr 24) - (out ushr 24)
            r += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            b += (inn and 0xFF) - (out and 0xFF)
        }
    }
}

/** 010 R4: crop the wallpaper behind the panel, downscale and blur it (call off the main thread). */
internal fun blurCrop(image: ImageBitmap, windowW: Int, windowH: Int, panel: IntRect): ImageBitmap? {
    val source = image.asAndroidBitmap()
    val rect = cropSourceRect(source.width, source.height, windowW, windowH, panel)
    if (rect.width <= 0 || rect.height <= 0) return null
    val crop = Bitmap.createBitmap(source, rect.left, rect.top, rect.width, rect.height)
    val size = downscaleTarget(crop.width, crop.height)
    val small = Bitmap.createScaledBitmap(crop, size.width, size.height, true)
        .copy(Bitmap.Config.ARGB_8888, true)
    val pixels = IntArray(size.width * size.height)
    small.getPixels(pixels, 0, size.width, 0, 0, size.width, size.height)
    val blurred = boxBlur(pixels, size.width, size.height, BACKDROP_BLUR_RADIUS)
    small.setPixels(blurred, 0, size.width, 0, 0, size.width, size.height)
    return small.asImageBitmap()
}

/**
 * 010 T014: the cached frosted crop behind [panelBounds] (window px), or null for `BLACK`
 * and until the first crop is ready. The previous backdrop stays while a new one is computed;
 * the blur runs on [blurDispatcher] and only for an image decoded for [background].
 */
@Composable
fun rememberGlassBackdrop(
    background: HomeBackground,
    hoistedWallpaper: HoistedWallpaper?,
    windowSizePx: IntSize,
    panelBounds: IntRect,
    blurDispatcher: CoroutineDispatcher = Dispatchers.IO,
): GlassBackdrop? {
    val image = hoistedWallpaper?.image
    val key = GlassBackdropKey(
        background = background,
        imageIdentity = image?.let(System::identityHashCode) ?: 0,
        windowW = windowSizePx.width,
        windowH = windowSizePx.height,
        panel = panelBounds,
    )
    var current by remember { mutableStateOf<GlassBackdrop?>(null) }
    LaunchedEffect(key) {
        if (!background.isImage) {
            current = null
            return@LaunchedEffect
        }
        if (image == null || panelBounds.width <= 0 || panelBounds.height <= 0) return@LaunchedEffect
        if (!shouldBlur(background, hoistedWallpaper.background, hasImage = true)) return@LaunchedEffect
        val blurred = withContext(blurDispatcher) {
            GlassBlurProbe.lastThread = Thread.currentThread()
            runCatching { blurCrop(image, key.windowW, key.windowH, panelBounds) }
                .onFailure { AppDiagnostics.log("Safe backdrop blur failed: ${it.message}") }
                .getOrNull()
        }
        if (blurred != null) current = GlassBackdrop(key, blurred)
    }
    return if (background.isImage) current else null
}
