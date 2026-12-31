package dev.klarheit.launcher

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.ui.theme.HomeBlack
import dev.klarheit.launcher.ui.theme.HomeLabel
import dev.klarheit.launcher.ui.theme.Ink
import dev.klarheit.launcher.ui.theme.LabelOnDark
import dev.klarheit.launcher.ui.theme.LabelOnLight
import dev.klarheit.launcher.ui.theme.Paper
import org.junit.Test

/** T086: icon labels meet WCAG AA on both grid surfaces before any scrim. */
class ContrastTest {

    @Test
    fun labelsMeetAaOnTheLightSurface() {
        assertThat(contrast(LabelOnLight, Paper)).isAtLeast(4.5f)
    }

    @Test
    fun labelsMeetAaOnTheDarkSurface() {
        assertThat(contrast(LabelOnDark, Ink)).isAtLeast(4.5f)
    }

    @Test
    fun homeLabelsMeetAaOnPureBlack() {
        val ratio = contrast(HomeLabel, HomeBlack)
        assertThat(ratio).isAtLeast(4.5f)
        assertThat(ratio).isWithin(0.01f).of(21f)
    }

    private fun contrast(foreground: Color, background: Color): Float {
        val lighter = maxOf(luminance(foreground), luminance(background))
        val darker = minOf(luminance(foreground), luminance(background))
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun luminance(color: Color): Float =
        0.2126f * channel(color.red) +
            0.7152f * channel(color.green) +
            0.0722f * channel(color.blue)

    private fun channel(value: Float): Float =
        if (value <= 0.03928f) {
            value / 12.92f
        } else {
            Math.pow(((value + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
}
