package dev.klarheit.launcher.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.icons.WhiteBackgroundEditor.Mode
import dev.klarheit.launcher.model.IconBackground
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 011 T012/T018: white-background classification on a 20+ tile reference set (SC-001, research R2)
 * and replacement (FR-003, research R3) for Dark and Transparent.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WhiteBackgroundEditorTest {

    private val size = 96
    private val dark = 0xFF101418.toInt()
    private val white = Color.WHITE
    private val red = Color.rgb(255, 0, 0)
    private val pastel = Color.rgb(173, 216, 230)

    /** A synthetic tile: background, then a centered disc logo of [logo] with radius [radius]. */
    private fun tile(background: Int, logo: Int? = red, radius: Int = 24): IntArray {
        val pixels = IntArray(size * size) { background }
        if (logo != null) disc(pixels, logo, radius)
        return pixels
    }

    private fun disc(pixels: IntArray, color: Int, radius: Int, cx: Int = size / 2, cy: Int = size / 2) {
        for (y in 0 until size) for (x in 0 until size) {
            if (hypot((x - cx).toDouble(), (y - cy).toDouble()) <= radius) pixels[y * size + x] = color
        }
    }

    private fun ring(pixels: IntArray, color: Int, outer: Int, inner: Int) {
        for (y in 0 until size) for (x in 0 until size) {
            val d = hypot((x - size / 2).toDouble(), (y - size / 2).toDouble())
            if (d <= outer && d > inner) pixels[y * size + x] = color
        }
    }

    private fun band(pixels: IntArray, color: Int, from: Int, to: Int) {
        for (y in from until to) for (x in 0 until size) pixels[y * size + x] = color
    }

    private fun at(pixels: IntArray, x: Int, y: Int) = pixels[y * size + x]
    private val center get() = size / 2

    // ---------------------------------------------------------------- reference set (SC-001)

    private val whiteSet: Map<String, IntArray> by lazy {
        mapOf(
            "white with red logo" to tile(white),
            "black logo on white" to tile(white, Color.BLACK),
            "pastel-blue logo on white" to tile(white, pastel),
            "thin ring enclosing white" to IntArray(size * size) { white }.also { ring(it, Color.BLUE, 30, 27) },
            "white circle on white plate" to tile(white, white, radius = 40).also { disc(it, red, 16) },
            "blue square logo on white" to IntArray(size * size) { white }.also { p ->
                for (y in 30 until 66) for (x in 30 until 66) p[y * size + x] = Color.BLUE
            },
            "two-color logo on white" to tile(white, Color.GREEN, 28).also { disc(it, red, 12) },
            "white with a logo near one edge" to IntArray(size * size) { white }.also { disc(it, red, 10, 20, 48) },
        )
    }

    private val nearWhiteSet: Map<String, IntArray> by lazy {
        mapOf(
            "F5F5F5" to tile(0xFFF5F5F5.toInt()),
            "FAFAFA" to tile(0xFFFAFAFA.toInt()),
            "EEEEEE" to tile(0xFFEEEEEE.toInt()),
            "F8F8F4 warm" to tile(0xFFF8F8F4.toInt()),
        )
    }

    private val otherSet: Map<String, IntArray> by lazy {
        mapOf(
            "blue with white logo" to tile(Color.BLUE, white),
            "red" to tile(red, white),
            "black" to tile(Color.BLACK, white),
            "dark gray" to tile(0xFF333333.toInt(), white),
            "light yellow FFF9C4" to tile(0xFFFFF9C4.toInt()),
            "light gray D0D0D0" to tile(0xFFD0D0D0.toInt()),
            "white band on blue" to tile(Color.BLUE, null).also { band(it, white, 34, 62) },
            "white tile crossed by a red band" to tile(white, null).also { band(it, red, 36, 60) },
            "white to gray gradient" to IntArray(size * size) { i ->
                val v = 255 - (i / size) * 128 / size
                Color.rgb(v, v, v)
            },
        )
    }

    @Test
    fun `white and near-white backgrounds are classified white, others are not (SC-001)`() {
        assertThat(whiteSet.size + nearWhiteSet.size + otherSet.size).isAtLeast(20)
        (whiteSet + nearWhiteSet).forEach { (name, pixels) ->
            assertWithMessage(name).that(WhiteBackgroundEditor.hasWhiteBackground(pixels, size, size)).isTrue()
        }
        otherSet.forEach { (name, pixels) ->
            assertWithMessage(name).that(WhiteBackgroundEditor.hasWhiteBackground(pixels, size, size)).isFalse()
        }
    }

    @Test
    fun `non-white icons are never edited, in either mode (FR-006)`() {
        for (mode in Mode.entries) {
            otherSet.forEach { (name, original) ->
                val pixels = original.copyOf()
                assertWithMessage(name).that(WhiteBackgroundEditor.edit(pixels, size, size, mode, dark)).isFalse()
                assertWithMessage(name).that(pixels).isEqualTo(original)
            }
        }
    }

    // ---------------------------------------------------------------- Dark (US1)

    @Test
    fun `dark replaces every white and near-white background and keeps the logo`() {
        (whiteSet + nearWhiteSet).forEach { (name, original) ->
            val pixels = original.copyOf()
            assertWithMessage(name).that(WhiteBackgroundEditor.edit(pixels, size, size, Mode.DARK, dark)).isTrue()
            assertWithMessage("$name corner").that(at(pixels, 2, 2)).isEqualTo(dark)
            assertWithMessage("$name edge").that(at(pixels, center, 1)).isEqualTo(dark)
        }
        val logo = tile(white).also { WhiteBackgroundEditor.edit(it, size, size, Mode.DARK, dark) }
        assertThat(at(logo, center, center)).isEqualTo(red)
    }

    @Test
    fun `white built into the artwork and white enclosed by the logo are replaced, glints kept (FR-003)`() {
        val circle = whiteSet.getValue("white circle on white plate").copyOf()
        WhiteBackgroundEditor.edit(circle, size, size, Mode.DARK, dark)
        // The white circle touches the outer white plate, so it goes too; the red center stays.
        assertThat(at(circle, center + 30, center)).isEqualTo(dark)
        assertThat(at(circle, center, center)).isEqualTo(red)

        // 2026-12-20: a hole inside the logo (Maps' pin, a key ring, bicycle wheels) is background too.
        val ringed = whiteSet.getValue("thin ring enclosing white").copyOf()
        WhiteBackgroundEditor.edit(ringed, size, size, Mode.DARK, dark)
        assertThat(at(ringed, center, center)).isEqualTo(dark)
        assertThat(at(ringed, 2, 2)).isEqualTo(dark)
        assertThat(at(ringed, center + 29, center)).isEqualTo(Color.BLUE)

        // A large white shape inside a colored shield (Brave's lion face) is replaced too.
        val shield = tile(white, Color.rgb(255, 80, 0), radius = 40).also { disc(it, white, 20) }
        WhiteBackgroundEditor.edit(shield, size, size, Mode.DARK, dark)
        assertThat(at(shield, center, center)).isEqualTo(dark)
        assertThat(at(shield, center + 30, center)).isEqualTo(Color.rgb(255, 80, 0))

        // A 2-pixel glint inside a colored logo is smaller than MIN_ENCLOSED_SHARE and stays.
        val glinted = tile(white, red, radius = 30).also {
            it[center * size + center] = white
            it[center * size + center + 1] = white
        }
        WhiteBackgroundEditor.edit(glinted, size, size, Mode.DARK, dark)
        assertThat(at(glinted, center, center)).isEqualTo(white)
        assertThat(at(glinted, center + 1, center)).isEqualTo(white)
    }

    @Test
    fun `an anti-aliased red edge is un-blended, a solid pastel logo is untouched (research R3)`() {
        val edged = tile(white)
        // A one-pixel anti-aliased edge just outside the red disc: half white, half red.
        val halfRed = Color.rgb(255, 128, 128)
        ring(edged, halfRed, 25, 24)
        WhiteBackgroundEditor.edit(edged, size, size, Mode.DARK, dark)
        val edge = at(edged, center + 25, center)
        assertThat(Color.red(edge)).isWithin(8).of((Color.red(dark) + 255) / 2)
        assertThat(Color.green(edge)).isWithin(8).of(Color.green(dark) / 2)
        assertThat(Color.blue(edge)).isWithin(8).of(Color.blue(dark) / 2)

        val pastelLogo = tile(white, pastel)
        WhiteBackgroundEditor.edit(pastelLogo, size, size, Mode.DARK, dark)
        for (dx in 20..24) assertThat(at(pastelLogo, center + dx, center)).isEqualTo(pastel)
    }

    // ---------------------------------------------------------------- Transparent (US2, T018)

    @Test
    fun `transparent clears the white region and enclosed white, keeps solid pastel pixels`() {
        val ringed = whiteSet.getValue("thin ring enclosing white").copyOf()
        assertThat(WhiteBackgroundEditor.edit(ringed, size, size, Mode.TRANSPARENT, dark)).isTrue()
        assertThat(Color.alpha(at(ringed, 2, 2))).isEqualTo(0)
        assertThat(Color.alpha(at(ringed, center, center))).isEqualTo(0)

        val pastelLogo = tile(white, pastel)
        WhiteBackgroundEditor.edit(pastelLogo, size, size, Mode.TRANSPARENT, dark)
        for (dx in 0..24) assertThat(at(pastelLogo, center + dx, center)).isEqualTo(pastel)
    }

    @Test
    fun `transparent turns an anti-aliased red edge into red at its coverage`() {
        val edged = tile(white)
        ring(edged, Color.rgb(255, 128, 128), 25, 24)
        WhiteBackgroundEditor.edit(edged, size, size, Mode.TRANSPARENT, dark)
        val edge = at(edged, center + 25, center)
        assertThat(Color.red(edge)).isEqualTo(255)
        assertThat(Color.green(edge)).isAtMost(8)
        assertThat(Color.blue(edge)).isAtMost(8)
        assertThat(abs(Color.alpha(edge) - 128)).isAtMost(10)
    }

    // ---------------------------------------------------------------- through the real renderer

    private fun bitmapDrawable(draw: (Canvas, Paint) -> Unit): Drawable {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), Paint(Paint.ANTI_ALIAS_FLAG))
        return BitmapDrawable(ApplicationProvider.getApplicationContext<android.content.Context>().resources, bitmap)
    }

    private fun renderPixels(drawable: Drawable, background: IconBackground): Pair<IntArray, Boolean> {
        val rendered = FullBleedIconRenderer.render(drawable, size, IconStyle(background, dark))
        val pixels = IntArray(size * size)
        rendered.bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        return pixels to rendered.edited
    }

    @Test
    fun `a legacy white circle on transparent padding loses its white entirely`() {
        val legacy = bitmapDrawable { canvas, paint ->
            paint.color = white
            canvas.drawCircle(size / 2f, size / 2f, size * 0.45f, paint)
            paint.color = red
            canvas.drawCircle(size / 2f, size / 2f, size * 0.2f, paint)
        }
        val (pixels, edited) = renderPixels(legacy, IconBackground.DARK)
        assertThat(edited).isTrue()
        assertThat(at(pixels, 2, 2)).isEqualTo(dark)
        assertThat(at(pixels, center + (size * 0.35f).toInt(), center)).isEqualTo(dark)
        assertThat(at(pixels, center, center)).isEqualTo(red)
    }

    @Test
    fun `a dark-edited white icon gets the light rim, its original the dark rim (research R6)`() {
        val icon = AdaptiveIconDrawable(ColorDrawable(white), bitmapDrawable { canvas, paint ->
            paint.color = red
            canvas.drawCircle(size / 2f, size / 2f, size * 0.15f, paint)
        })
        fun rim(background: IconBackground) = IconRimToneDetector.forBitmap(
            FullBleedIconRenderer.render(icon, size, IconStyle(background, dark)).bitmap.asImageBitmap(),
        )
        assertThat(rim(IconBackground.ORIGINAL)).isEqualTo(IconRimTone.Dark)
        assertThat(rim(IconBackground.DARK)).isEqualTo(IconRimTone.Light)
    }

    @Test
    fun `a legacy white tile with a baked-in shadow keeps its shape (known limitation)`() {
        val shadowed = bitmapDrawable { canvas, paint ->
            paint.color = Color.rgb(150, 150, 150)
            canvas.drawCircle(size / 2f, size / 2f + 2, size * 0.47f, paint)
            paint.color = white
            canvas.drawCircle(size / 2f, size / 2f, size * 0.42f, paint)
            paint.color = red
            canvas.drawCircle(size / 2f, size / 2f, size * 0.15f, paint)
        }
        val (pixels, _) = renderPixels(shadowed, IconBackground.DARK)
        assertThat(at(pixels, center + (size * 0.3f).toInt(), center)).isEqualTo(white)
    }

    @Test
    fun `an adaptive icon with a white background layer is replaced, original is unchanged`() {
        val foreground = bitmapDrawable { canvas, paint ->
            paint.color = red
            canvas.drawCircle(size / 2f, size / 2f, size * 0.15f, paint)
        }
        val adaptive = AdaptiveIconDrawable(ColorDrawable(white), foreground)
        val (darkPixels, edited) = renderPixels(adaptive, IconBackground.DARK)
        assertThat(edited).isTrue()
        assertThat(at(darkPixels, 2, 2)).isEqualTo(dark)

        val (original, originalEdited) = renderPixels(adaptive, IconBackground.ORIGINAL)
        assertThat(originalEdited).isFalse()
        val reference = IntArray(size * size)
        FullBleedIconRenderer.render(adaptive, size).getPixels(reference, 0, size, 0, 0, size, size)
        assertThat(original).isEqualTo(reference)
    }
}
