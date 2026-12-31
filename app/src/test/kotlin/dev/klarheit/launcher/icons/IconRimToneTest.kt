package dev.klarheit.launcher.icons

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class IconRimToneTest {

    private fun solid(color: Int, size: Int = 120) =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.asImageBitmap()

    @Test
    fun whiteIconGetsDarkRim() {
        assertThat(IconRimToneDetector.forBitmap(solid(Color.WHITE))).isEqualTo(IconRimTone.Dark)
    }

    @Test
    fun nearWhiteIconGetsDarkRim() {
        assertThat(IconRimToneDetector.forBitmap(solid(0xFFF2F2F7.toInt()))).isEqualTo(IconRimTone.Dark)
    }

    @Test
    fun brightYellowIconGetsDarkRim() {
        assertThat(IconRimToneDetector.forBitmap(solid(0xFFFFD60A.toInt()))).isEqualTo(IconRimTone.Dark)
    }

    @Test
    fun darkIconKeepsWhiteRim() {
        assertThat(IconRimToneDetector.forBitmap(solid(0xFF1C1C1E.toInt()))).isEqualTo(IconRimTone.Light)
    }

    @Test
    fun saturatedIconKeepsWhiteRim() {
        assertThat(IconRimToneDetector.forBitmap(solid(0xFF34C759.toInt()))).isEqualTo(IconRimTone.Light)
    }

    @Test
    fun centerGlyphDoesNotMatterWhenTheEdgeIsWhite() {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        for (y in 25 until 95) {
            for (x in 25 until 95) bitmap.setPixel(x, y, Color.BLUE)
        }
        assertThat(IconRimToneDetector.forBitmap(bitmap.asImageBitmap())).isEqualTo(IconRimTone.Dark)
    }

    @Test
    fun darkBorderArtworkKeepsWhiteRim() {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLACK)
        for (y in 12 until 108) {
            for (x in 12 until 108) bitmap.setPixel(x, y, Color.WHITE)
        }
        assertThat(IconRimToneDetector.forBitmap(bitmap.asImageBitmap())).isEqualTo(IconRimTone.Light)
    }
}
