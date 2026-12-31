package dev.klarheit.launcher.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.model.InstalledApp
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 011 T033: SC-003 / FR-009 / contract IR1, IR2 — switching back to Original restores the exact icon. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class IconLoaderStyleTest {

    private val size = 96
    private val dark = 0xFF101418.toInt()
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun whiteIcon() = AdaptiveIconDrawable(
        ColorDrawable(Color.WHITE),
        BitmapDrawable(
            context.resources,
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
                Canvas(it).drawCircle(size / 2f, size / 2f, size * 0.15f, Paint().apply { color = Color.RED })
            },
        ),
    )

    private fun pixels(icon: LoadedIcon): IntArray {
        val bitmap = icon.bitmap.asAndroidBitmap()
        return IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
    }

    private val app = InstalledApp(AppKey("test.white", "test.white.Main", 0), "White", lastUpdateTime = 7L)

    @Test
    fun `original, dark, original again gives the identical original icon under the same key`() = runBlocking {
        val cache = IconCache(16 * 1024 * 1024)
        val loader = IconLoader(context, cache, IconSource { whiteIcon() })
        val original = IconStyle.ORIGINAL
        val darkStyle = IconStyle(IconBackground.DARK, dark)

        val first = loader.load(app, size, original)!!
        assertThat(first.edited).isFalse()
        val darkIcon = loader.load(app, size, darkStyle)!!
        assertThat(darkIcon.edited).isTrue()
        assertThat(pixels(darkIcon)).isNotEqualTo(pixels(first))

        // Back to Original: served from the cache under the unchanged key, and identical to a fresh render.
        assertThat(loader.cached(app, size, original)).isSameInstanceAs(first)
        val fresh = IconLoader(context, IconCache(16 * 1024 * 1024), IconSource { whiteIcon() }).load(app, size, original)!!
        assertThat(pixels(fresh)).isEqualTo(pixels(first))
        assertThat(cache.get("${app.key.stableId}:7:$size")).isSameInstanceAs(first)
        assertThat(cache.get("${app.key.stableId}:7:$size:${darkStyle.cacheKeyPart}")).isSameInstanceAs(darkIcon)
    }

    @Test
    fun `a suspended app always loads as original`() = runBlocking {
        val cache = IconCache(16 * 1024 * 1024)
        val loader = IconLoader(context, cache, IconSource { whiteIcon() })
        val suspended = app.copy(isSuspended = true)
        val icon = loader.load(suspended, size, IconStyle(IconBackground.TRANSPARENT, dark))!!
        assertThat(icon.edited).isFalse()
        assertThat(cache.get("${app.key.stableId}:7:$size")).isSameInstanceAs(icon)
    }
}
