package dev.klarheit.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.icons.IconRimTone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconChromeRimTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderWhiteTile(tone: IconRimTone): android.graphics.Bitmap {
        composeRule.setContent {
            Box(
                Modifier.size(120.dp).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(60.dp)
                        .iconChrome(120f, IconChromeState.Raised, tone)
                        .clip(IosSquircle)
                        .background(Color.White)
                        .testTag("tile"),
                )
            }
        }
        composeRule.waitForIdle()
        return composeRule.onNodeWithTag("tile").captureToImage().asAndroidBitmap()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
    fun darkRimIsVisibleOnWhiteTile() {
        val bitmap = renderWhiteTile(IconRimTone.Dark)
        val cx = bitmap.width / 2
        val edge = android.graphics.Color.red(bitmap.getPixel(cx, 1))
        assertThat(edge).isLessThan(235)
        // The rim is only an edge: the interior stays untouched.
        val center = android.graphics.Color.red(bitmap.getPixel(cx, bitmap.height / 2))
        assertThat(center).isEqualTo(255)
    }
}
