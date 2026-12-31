package dev.klarheit.launcher.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.icons.IconCache
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.icons.IconSource
import dev.klarheit.launcher.icons.IconStyle
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.components.LocalIconStyle
import dev.klarheit.launcher.ui.folder.FolderOverlay
import dev.klarheit.launcher.ui.safe.SafeOverlay
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 011 T013/T016/T019: icons fed through the [IconSource] seam, rendered with an explicit
 * [LocalIconStyle] on every surface (FR-007; contract IR3–IR6). Each scene is a golden and also
 * samples the tile inside the squircle clip, so the checks do not depend on the golden alone.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class IconBackgroundScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val dark = 0xFF101418.toInt()
    private val red = AColor.rgb(230, 30, 40)
    private val pastel = AColor.rgb(173, 216, 230)
    private val px = 108

    private fun key(name: String) = AppKey("test.$name", "test.$name.Main", 0)

    private fun bitmap(draw: (Canvas, Paint) -> Unit): Drawable {
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), Paint(Paint.ANTI_ALIAS_FLAG))
        return BitmapDrawable(context.resources, bitmap)
    }

    private fun disc(color: Int, radius: Float = 0.16f) = bitmap { canvas, paint ->
        paint.color = color
        canvas.drawCircle(px / 2f, px / 2f, px * radius, paint)
    }

    private fun adaptive(background: Int, foreground: Drawable): Drawable =
        AdaptiveIconDrawable(ColorDrawable(background), foreground)

    private val white = key("white")
    private val blue = key("blue")
    private val legacy = key("legacy")
    private val clear = key("clear")
    private val pastelKey = key("pastel")
    private val ring = key("ring")
    private val paused = key("paused")
    private val black = key("black")

    private val drawables: Map<AppKey, () -> Drawable> = mapOf(
        white to { adaptive(AColor.WHITE, disc(red)) },
        blue to { adaptive(AColor.rgb(20, 90, 220), disc(AColor.WHITE)) },
        legacy to {
            bitmap { canvas, paint ->
                paint.color = AColor.WHITE
                canvas.drawCircle(px / 2f, px / 2f, px * 0.45f, paint)
                paint.color = red
                canvas.drawCircle(px / 2f, px / 2f, px * 0.2f, paint)
            }
        },
        // Non-white: half of the background layer is transparent, so today the placeholder shows there.
        clear to {
            adaptive(AColor.TRANSPARENT, disc(red)).let { d ->
                AdaptiveIconDrawable(
                    bitmap { canvas, paint ->
                        paint.color = AColor.rgb(40, 160, 90)
                        canvas.drawRect(0f, 0f, px.toFloat(), px / 2f, paint)
                    },
                    disc(red),
                )
            }
        },
        pastelKey to { adaptive(AColor.WHITE, disc(pastel, 0.25f)) },
        ring to {
            adaptive(
                AColor.WHITE,
                bitmap { canvas, paint ->
                    paint.color = AColor.rgb(20, 90, 220)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = px * 0.04f
                    canvas.drawCircle(px / 2f, px / 2f, px * 0.22f, paint)
                },
            )
        },
        paused to { adaptive(AColor.WHITE, disc(red)) },
        black to { adaptive(AColor.BLACK, disc(AColor.WHITE)) },
    )

    private val keys = listOf(white, blue, legacy, clear, pastelKey, ring, paused, black)

    private fun apps(pausedSuspended: Boolean = true) = keys.associateWith { k ->
        InstalledApp(k, k.packageName.removePrefix("test.").replaceFirstChar { it.uppercase() },
            isSuspended = k == paused && pausedSuspended)
    }

    private val cache = IconCache(32 * 1024 * 1024)
    private val loader by lazy {
        IconLoader(context, cache, IconSource { app -> drawables[app.key]?.invoke() })
    }

    private fun state(background: HomeBackground, apps: Map<AppKey, InstalledApp> = apps()): HomeUiState {
        val layout = LayoutEngine.initialise(keys, preferredDock = listOf(white, blue, null, null))
        return HomeUiState(
            layout = layout,
            apps = apps,
            pageCount = layout.pages.size,
            isDefaultLauncher = true,
            background = background,
        )
    }

    /**
     * Icons load on Dispatchers.IO, which `waitUntil` does not give time to under Robolectric, so
     * this polls with real sleeps; it fails after 20 s instead of hanging.
     */
    private fun poll(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 20_000
        while (true) {
            composeRule.waitForIdle()
            if (condition()) return
            check(System.currentTimeMillis() < deadline) { "ICONBG011 test: condition not met within 20 s" }
            Thread.sleep(50)
        }
    }

    private fun awaitIcons(atLeast: Int) {
        poll { cache.count >= atLeast }
        Thread.sleep(100)
        composeRule.waitForIdle()
    }

    /** A pixel inside the squircle clip, away from the gloss dome: 8% in from the left, 62% down. */
    private fun tilePixel(key: AppKey): Int {
        val image = composeRule.onNodeWithTag("icon_${key.stableId}", useUnmergedTree = true)
            .captureToImage().asAndroidBitmap()
        return image.getPixel((image.width * 0.08f).toInt(), (image.height * 0.62f).toInt())
    }

    private fun luminance(pixel: Int) =
        (0.299f * AColor.red(pixel) + 0.587f * AColor.green(pixel) + 0.114f * AColor.blue(pixel)) / 255f

    private fun close(a: Int, b: Int, tolerance: Int = 12) =
        listOf(AColor.red(a) - AColor.red(b), AColor.green(a) - AColor.green(b), AColor.blue(a) - AColor.blue(b))
            .all { kotlin.math.abs(it) <= tolerance }

    private fun home(style: IconStyle, background: HomeBackground, darkTheme: Boolean, s: HomeUiState = state(background)) {
        composeRule.setContent {
            KlarheitTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalIconStyle provides style) {
                    HomeSurface(state = s, iconLoader = loader, actions = HomeActions(), reducedMotion = true)
                }
            }
        }
        awaitIcons(keys.size)
    }

    private fun golden(name: String) =
        composeRule.onRoot().captureRoboImage("src/test/screenshots/iconbg_$name.png")

    private fun dark() = IconStyle(IconBackground.DARK, dark)
    private fun transparent() = IconStyle(IconBackground.TRANSPARENT, dark)

    // ------------------------------------------------------------------ Dark (US1)

    /** A suspended app is drawn grayed (FR-010): its plate stays a light gray, never the dark color. */
    private fun assertSuspendedUnedited() {
        val pixel = tilePixel(paused)
        assertWithMessage("suspended not dark: ${Integer.toHexString(pixel)}").that(close(pixel, dark, 40)).isFalse()
        assertWithMessage("suspended stays light: ${Integer.toHexString(pixel)}").that(luminance(pixel)).isGreaterThan(0.4f)
    }

    private fun assertDarkHome() {
        for (k in listOf(white, legacy, pastelKey, ring)) {
            assertWithMessage(k.packageName).that(close(tilePixel(k), dark)).isTrue()
        }
        assertSuspendedUnedited()
        assertWithMessage("blue unchanged").that(close(tilePixel(blue), AColor.rgb(20, 90, 220), 30)).isTrue()
    }

    @Test
    fun darkHomeLightMode() {
        home(dark(), HomeBackground.BLACK, darkTheme = false)
        assertDarkHome()
        golden("dark_home_light")
    }

    @Test
    fun darkHomeDarkMode() {
        home(dark(), HomeBackground.BLACK, darkTheme = true)
        assertDarkHome()
        golden("dark_home_dark")
    }

    @Test
    fun originalHomeIsUnchanged() {
        home(IconStyle.ORIGINAL, HomeBackground.BLACK, darkTheme = true)
        assertThat(luminance(tilePixel(white))).isGreaterThan(0.85f)
        assertThat(luminance(tilePixel(legacy))).isGreaterThan(0.85f)
        golden("original_home_dark")
    }

    @Test
    fun nonWhiteIconWithClearBackgroundKeepsItsPlaceholder() {
        // FR-006 / IR6: "clear" is not white, so it looks the same under Original and Dark.
        val holder = mutableStateOf(IconStyle.ORIGINAL)
        val s = state(HomeBackground.BLACK)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalIconStyle provides holder.value) {
                    HomeSurface(state = s, iconLoader = loader, actions = HomeActions(), reducedMotion = true)
                }
            }
        }
        awaitIcons(keys.size)
        val original = tilePixel(clear)
        holder.value = dark()
        poll { close(tilePixel(white), dark) }
        assertThat(tilePixel(clear)).isEqualTo(original)
    }

    @Test
    fun suspendedWhiteAppSwitchesWhenUnsuspended() {
        val holder = mutableStateOf(state(HomeBackground.BLACK))
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalIconStyle provides dark()) {
                    HomeSurface(state = holder.value, iconLoader = loader, actions = HomeActions(), reducedMotion = true)
                }
            }
        }
        awaitIcons(keys.size)
        assertSuspendedUnedited()
        holder.value = state(HomeBackground.BLACK, apps(pausedSuspended = false))
        awaitIcons(keys.size + 1)
        poll { close(tilePixel(paused), dark) }
    }

    @Test
    fun darkFolder() {
        val folder = Folder("f1", "Tools", pages = listOf(keys.withIndex().associate { (i, k) -> i to k }))
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalIconStyle provides dark()) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        FolderOverlay(
                            folder = folder,
                            apps = apps(),
                            iconLoader = loader,
                            reducedMotion = true,
                            onTapApp = { _, _, _ -> },
                            onClose = {},
                        )
                    }
                }
            }
        }
        awaitIcons(keys.size)
        assertThat(close(tilePixel(white), dark)).isTrue()
        golden("dark_folder")
    }

    @Test
    fun darkSafe() = safe(dark(), "dark_safe") {
        val pixel = tilePixel(white)
        assertWithMessage(Integer.toHexString(pixel)).that(close(pixel, dark, 20)).isTrue()
    }

    @Test
    fun darkDragGhost() {
        val s = state(HomeBackground.BLACK).copy(
            drag = DragState(item = ItemRef.App(white), source = SlotLocation.DockSlot(0), pointer = Offset(300f, 600f)),
        )
        home(dark(), HomeBackground.BLACK, darkTheme = true, s = s)
        golden("dark_drag_ghost")
        val ghost = composeRule.onNodeWithTag("drag_ghost", useUnmergedTree = true).captureToImage().asAndroidBitmap()
        // The ghost's tile shows the dark plate somewhere left of center, where white would be.
        val samples = (0 until ghost.width / 3).map { x -> ghost.getPixel(x, ghost.height / 2) }
        assertThat(samples.any { close(it, dark, 20) }).isTrue()
    }

    // ------------------------------------------------------------------ Transparent (US2)

    private fun assertTransparentHome(background: HomeBackground) {
        // Over black the tile shows black under the gloss; over a wallpaper, the wallpaper, not white.
        val limit = if (background == HomeBackground.BLACK) 0.4f else 0.8f
        for (k in listOf(white, legacy, pastelKey)) {
            assertWithMessage(k.packageName).that(luminance(tilePixel(k))).isLessThan(limit)
        }
        assertSuspendedUnedited()
        assertThat(close(tilePixel(blue), AColor.rgb(20, 90, 220), 30)).isTrue()
    }

    @Test
    fun transparentHomeBlackDark() {
        home(transparent(), HomeBackground.BLACK, darkTheme = true)
        assertTransparentHome(HomeBackground.BLACK)
        golden("transparent_home_black_dark")
    }

    @Test
    fun transparentHomeIos4Light() {
        home(transparent(), HomeBackground.IOS4, darkTheme = false)
        assertTransparentHome(HomeBackground.IOS4)
        golden("transparent_home_ios4_light")
    }

    @Test
    fun transparentHomeIos6Dark() {
        home(transparent(), HomeBackground.IOS6, darkTheme = true)
        assertTransparentHome(HomeBackground.IOS6)
        golden("transparent_home_ios6_dark")
    }

    @Test
    fun transparentHomeBlackLight() {
        home(transparent(), HomeBackground.BLACK, darkTheme = false)
        assertTransparentHome(HomeBackground.BLACK)
        golden("transparent_home_black_light")
    }

    @Test
    fun transparentFolder() {
        val folder = Folder("f1", "Tools", pages = listOf(keys.withIndex().associate { (i, k) -> i to k }))
        composeRule.setContent {
            KlarheitTheme(darkTheme = false) {
                CompositionLocalProvider(LocalIconStyle provides transparent()) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        FolderOverlay(
                            folder = folder,
                            apps = apps(),
                            iconLoader = loader,
                            reducedMotion = true,
                            onTapApp = { _, _, _ -> },
                            onClose = {},
                        )
                    }
                }
            }
        }
        awaitIcons(keys.size)
        // The light folder panel is pale itself, so only pure white is ruled out; the golden shows the rest.
        assertThat(luminance(tilePixel(white))).isLessThan(0.93f)
        golden("transparent_folder")
    }

    @Test
    fun transparentSafe() = safe(transparent(), "transparent_safe") {
        assertThat(luminance(tilePixel(white))).isLessThan(0.85f)
    }

    private fun safe(style: IconStyle, name: String, check: () -> Unit) {
        val s = state(HomeBackground.IOS6)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalIconStyle provides style) {
                    Box(Modifier.fillMaxSize()) {
                        HomeSurface(state = s, iconLoader = loader, actions = HomeActions(), reducedMotion = true)
                        SafeOverlay(
                            revealed = true,
                            safeKeys = keys,
                            apps = apps(),
                            iconLoader = loader,
                            reducedMotion = true,
                            background = HomeBackground.IOS6,
                            hoistedWallpaper = null,
                            onTapApp = { _, _, _ -> },
                            onTapAppFrom = { _, _, _, _, _ -> },
                            onLongPressApp = {},
                            onClose = {},
                        )
                    }
                }
            }
        }
        awaitIcons(keys.size)
        check()
        golden(name)
    }
}
