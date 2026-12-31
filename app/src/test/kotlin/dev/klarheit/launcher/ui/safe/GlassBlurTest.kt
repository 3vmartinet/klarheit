package dev.klarheit.launcher.ui.safe

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.HomeBackground
import org.junit.Test

/** 010 T012: crop, downscale and blur maths of the Safe's frosted backdrop (plain JVM). */
class GlassBlurTest {

    @Test
    fun `the panel maps through ContentScale Crop into the image and clamps at its edges`() {
        // A 1000 × 2000 image cropped into a 500 × 500 window: scale 0.5, the image is shown
        // 500 × 1000, centred, so 250 window px are cut off at the top.
        val rect = cropSourceRect(1000, 2000, 500, 500, IntRect(100, 100, 300, 200))
        assertThat(rect).isEqualTo(IntRect(200, 700, 600, 900))

        // A panel wider than the window clamps to the image.
        val clamped = cropSourceRect(1000, 2000, 500, 500, IntRect(-50, -50, 600, 600))
        assertThat(clamped.left).isEqualTo(0)
        assertThat(clamped.right).isEqualTo(1000)
        assertThat(clamped.top).isAtLeast(0)
        assertThat(clamped.bottom).isAtMost(2000)
    }

    @Test
    fun `the downscale keeps the aspect ratio with a long edge of at most 160 px`() {
        assertThat(downscaleTarget(1000, 500)).isEqualTo(IntSize(160, 80))
        assertThat(downscaleTarget(337, 400)).isEqualTo(IntSize(135, 160))
        assertThat(downscaleTarget(100, 50)).isEqualTo(IntSize(100, 50))
        assertThat(downscaleTarget(5000, 1)).isEqualTo(IntSize(160, 1))
    }

    @Test
    fun `the three-pass box blur keeps a uniform image uniform and preserves alpha`() {
        val uniform = IntArray(40 * 30) { 0xFF336699.toInt() }
        assertThat(boxBlur(uniform, 40, 30, radius = 8)).isEqualTo(uniform)

        val half = IntArray(20 * 20) { i -> (0x80 shl 24) or (if (i % 2 == 0) 0xFFFFFF else 0x000000) }
        val blurred = boxBlur(half, 20, 20, radius = 6)
        assertThat(blurred.map { it ushr 24 }.toSet()).containsExactly(0x80)
        // Blurring evens out the checkerboard.
        val blues = blurred.map { it and 0xFF }
        assertThat(blues.max() - blues.min()).isLessThan(128) // was 255
        val mid = blurred[10 * 20 + 10] and 0xFF
        assertThat(mid).isIn(100..155)
    }

    @Test
    fun `the blur handles tiny inputs and is deterministic`() {
        assertThat(boxBlur(intArrayOf(0xFF102030.toInt()), 1, 1, radius = 8)).isEqualTo(intArrayOf(0xFF102030.toInt()))
        val small = IntArray(3 * 2) { it * 0x00101010 or (0xFF shl 24) }
        assertThat(boxBlur(small, 3, 2, radius = 10)).isEqualTo(boxBlur(small, 3, 2, radius = 10))
        assertThat(boxBlur(IntArray(0), 0, 0, radius = 4)).isEmpty()
    }

    @Test
    fun `backdrop keys differ for any changed part and carry no theme`() {
        val base = GlassBackdropKey(HomeBackground.IOS6, 42, 1080, 2340, IntRect(77, 600, 1003, 1700))
        assertThat(base.copy()).isEqualTo(base)
        assertThat(base.copy(background = HomeBackground.IOS4)).isNotEqualTo(base)
        assertThat(base.copy(imageIdentity = 43)).isNotEqualTo(base)
        assertThat(base.copy(windowW = 2340, windowH = 1080)).isNotEqualTo(base)
        assertThat(base.copy(panel = IntRect(77, 610, 1003, 1710))).isNotEqualTo(base)
        val fields = GlassBackdropKey::class.java.declaredFields.map { it.name.lowercase() }
        assertThat(fields.none { "theme" in it || "dark" in it }).isTrue()
    }

    @Test
    fun `a wallpaper decoded for another background, or missing, is never blurred (V11)`() {
        assertThat(shouldBlur(HomeBackground.IOS6, HomeBackground.IOS6, hasImage = true)).isTrue()
        assertThat(shouldBlur(HomeBackground.IOS6, HomeBackground.IOS4, hasImage = true)).isFalse()
        assertThat(shouldBlur(HomeBackground.IOS6, HomeBackground.IOS6, hasImage = false)).isFalse()
        assertThat(shouldBlur(HomeBackground.IOS6, null, hasImage = true)).isFalse()
        assertThat(shouldBlur(HomeBackground.BLACK, HomeBackground.BLACK, hasImage = false)).isFalse()
    }
}
