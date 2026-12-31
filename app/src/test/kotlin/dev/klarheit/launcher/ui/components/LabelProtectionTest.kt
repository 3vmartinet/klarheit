package dev.klarheit.launcher.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.ui.folder.FolderOverlay
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeBackgroundLayer
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.max

/**
 * 013 T044 (contract LP1–LP4, FR-014–FR-016, SC-007): the label halo on image backgrounds.
 * Progress: each harness case prints `LP2 gain=` lines (grep the test output).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class LabelProtectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ---- the pure API gate ----

    @Test
    fun `the halo is drawn only from API 31 with protection`() {
        assertThat(labelHaloEnabled(protection = true, sdkInt = 29)).isFalse()
        assertThat(labelHaloEnabled(protection = true, sdkInt = 30)).isFalse()
        assertThat(labelHaloEnabled(protection = false, sdkInt = 36)).isFalse()
        assertThat(labelHaloEnabled(protection = true, sdkInt = 31)).isTrue()
        assertThat(labelHaloEnabled(protection = true, sdkInt = 36)).isTrue()
    }

    // ---- the ring-gain harness ----

    private enum class Layer { Background, Unprotected, Protected, Mask, ProtectedNoAlpha }

    private var layer by mutableStateOf(Layer.Background)
    private var labelX by mutableFloatStateOf(0f)
    private var labelY by mutableFloatStateOf(0f)

    private val labelWidthDp = 80f

    private fun harness(background: HomeBackground, text: String, fontSizePx: Float) {
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    if (layer == Layer.Mask) {
                        Box(Modifier.fillMaxSize().background(Color.Black))
                    } else {
                        HomeBackgroundLayer(background)
                    }
                    if (layer != Layer.Background) {
                        CompositionLocalProvider(LocalLabelProtection provides (layer == Layer.Protected || layer == Layer.ProtectedNoAlpha)) {
                            IconLabel(
                                text = text,
                                fontSizePx = fontSizePx,
                                width = labelWidthDp.dp,
                                color = Color.White,
                                textAlpha = if (layer == Layer.ProtectedNoAlpha) 0f else 1f,
                                modifier = Modifier
                                    .offset { IntOffset(labelX.toInt(), labelY.toInt()) }
                                    .testTag("label"),
                            )
                        }
                    }
                }
            }
        }
        waitReady()
    }

    private fun waitReady() {
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home_background_ready").fetchSemanticsNodes().isNotEmpty() || layer == Layer.Mask }
        composeRule.waitForIdle()
    }

    private fun shot(l: Layer): Bitmap {
        layer = l
        composeRule.waitForIdle()
        if (l != Layer.Mask) waitReady()
        return composeRule.onRoot().captureToImage().asAndroidBitmap()
    }

    private fun luma(c: Int) = 0.299 * AColor.red(c) + 0.587 * AColor.green(c) + 0.114 * AColor.blue(c)

    /** The brightest label-sized window of the background, scanned on a coarse grid (label row band). */
    private fun brightest(bg: Bitmap, wPx: Int, hPx: Int): Pair<Int, Int> {
        var best = -1.0
        var at = 0 to 0
        val margin = 40
        for (y in margin until bg.height - hPx - margin step 16) {
            for (x in margin until bg.width - wPx - margin step 16) {
                var sum = 0.0
                for (yy in y until y + hPx step 4) for (xx in x until x + wPx step 4) sum += luma(bg.getPixel(xx, yy))
                if (sum > best) { best = sum; at = x to y }
            }
        }
        return at
    }

    private class Measure(val gain: Double, val outsideGain: Double?, val farMaxDelta: Int)

    private fun measure(background: HomeBackground, text: String, fontSizePx: Float): Measure {
        harness(background, text, fontSizePx)
        val d = composeRule.density.density
        val bg = shot(Layer.Background)
        val (x, y) = brightest(bg, (labelWidthDp * d).toInt(), (fontSizePx * 1.4f).toInt())
        labelX = x.toFloat()
        labelY = y.toFloat()
        val unprotected = shot(Layer.Unprotected)
        val protected = shot(Layer.Protected)
        val mask = shot(Layer.Mask)
        val textBox = composeRule.onNodeWithTag("label").fetchSemanticsNode().boundsInRoot
        val region = Rect(textBox.left - 12 * d, textBox.top - 12 * d, textBox.right + 12 * d, textBox.bottom + 12 * d)
        val l = region.left.toInt().coerceAtLeast(0)
        val t = region.top.toInt().coerceAtLeast(0)
        val r = region.right.toInt().coerceAtMost(bg.width - 1)
        val b = region.bottom.toInt().coerceAtMost(bg.height - 1)
        val w = r - l
        val h = b - t
        val stroke = BooleanArray(w * h) { i -> luma(mask.getPixel(l + i % w, t + i / w)) > 128 }
        // Distance (px) from the nearest stroke pixel, by brute force within 9 dp.
        val reach = (9 * d).toInt()
        val strokes = (0 until w * h).filter { stroke[it] }.map { (it % w) to (it / w) }
        val dist = DoubleArray(w * h) { Double.MAX_VALUE }
        for ((sx, sy) in strokes) {
            for (yy in max(0, sy - reach) until minOf(h, sy + reach + 1)) {
                for (xx in max(0, sx - reach) until minOf(w, sx + reach + 1)) {
                    val dd = kotlin.math.hypot((xx - sx).toDouble(), (yy - sy).toDouble())
                    val i = yy * w + xx
                    if (dd < dist[i]) dist[i] = dd
                }
            }
        }
        var uSum = 0.0; var pSum = 0.0; var n = 0
        var uOut = 0.0; var pOut = 0.0; var nOut = 0
        var farMax = 0
        for (i in 0 until w * h) {
            val px = l + i % w
            val py = t + i / w
            val u = unprotected.getPixel(px, py)
            val p = protected.getPixel(px, py)
            if (dist[i] >= 1 * d && dist[i] <= 2 * d) {
                uSum += luma(u); pSum += luma(p); n++
                if (px < textBox.left || px > textBox.right || py > textBox.bottom) {
                    uOut += luma(u); pOut += luma(p); nOut++
                }
            } else if (dist[i] > 4 * d) {
                val delta = maxOf(abs(AColor.red(u) - AColor.red(p)), abs(AColor.green(u) - AColor.green(p)), abs(AColor.blue(u) - AColor.blue(p)))
                farMax = max(farMax, delta)
            }
        }
        val gain = 1.0 - pSum / uSum
        val outside = if (nOut > 20) 1.0 - pOut / uOut else null
        // LP4: alpha 0 hides the halo too.
        val hidden = shot(Layer.ProtectedNoAlpha)
        for (yy in t until b step 2) for (xx in l until r step 2) {
            assertWithMessage("textAlpha 0 ($xx, $yy)").that(hidden.getPixel(xx, yy)).isEqualTo(bg.getPixel(xx, yy))
        }
        println("LP2 gain=%.3f outside=%s far=%d bg=%s text='%s' size=%.0f ring=%d".format(gain, outside?.let { "%.3f".format(it) }, farMax, background, text, fontSizePx, n))
        return Measure(gain, outside, farMax)
    }

    private fun assertProtected(m: Measure, label: String, ellipsised: Boolean) {
        assertWithMessage("$label ring gain (LP2)").that(m.gain).isAtLeast(0.20)
        assertWithMessage("$label beyond 4 dp (LP3)").that(m.farMaxDelta).isAtMost(2)
        if (ellipsised) {
            assertWithMessage("$label outside the text box (FR-015)").that(m.outsideGain).isNotNull()
            assertWithMessage("$label ring gain outside the text box").that(m.outsideGain!!).isAtLeast(0.20)
        }
    }

    /** 013 T051: the production label sizes at density 2, portrait 393 × 852 dp and landscape 852 × 393 dp. */
    private val portraitFont = IosGridMetrics(gridWidth = 786f, gridHeight = 1704f, density = 2f).labelFontSize
    private val landscapeFont = LandscapeGridMetrics(
        gridWidth = 1704f, gridHeight = 786f, windowShortSide = 786f, windowLongSide = 1704f, density = 2f,
    ).labelFontSize

    @Test fun `iOS 6 portrait short name`() = assertProtected(measure(HomeBackground.IOS6, "Mail", portraitFont), "ios6 p short", false)
    @Test fun `iOS 6 portrait ellipsised name`() = assertProtected(measure(HomeBackground.IOS6, "Application with a long name", portraitFont), "ios6 p long", true)
    @Test fun `iOS 4 portrait short name`() = assertProtected(measure(HomeBackground.IOS4, "Mail", portraitFont), "ios4 p short", false)
    @Test fun `iOS 4 portrait ellipsised name`() = assertProtected(measure(HomeBackground.IOS4, "Application with a long name", portraitFont), "ios4 p long", true)
    @Test fun `iOS 6 landscape short name`() = assertProtected(measure(HomeBackground.IOS6, "Mail", landscapeFont), "ios6 l short", false)
    @Test fun `iOS 6 landscape ellipsised name`() = assertProtected(measure(HomeBackground.IOS6, "Application with a long name", landscapeFont), "ios6 l long", true)
    @Test fun `iOS 4 landscape short name`() = assertProtected(measure(HomeBackground.IOS4, "Mail", landscapeFont), "ios4 l short", false)
    @Test fun `iOS 4 landscape ellipsised name`() = assertProtected(measure(HomeBackground.IOS4, "Application with a long name", landscapeFont), "ios4 l long", true)

    // ---- LP1 / LP4: off is the pre-013 label; toggling re-renders ----

    @Test
    fun `without protection the label renders exactly as without the local, and toggling re-renders`() {
        var mode by mutableStateOf(0) // 0: no provider, 1: false, 2: true
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    HomeBackgroundLayer(HomeBackground.IOS6)
                    val label = @androidx.compose.runtime.Composable {
                        IconLabel("Settings", 22f, 80.dp, Modifier.offset(100.dp, 300.dp), color = Color.White)
                    }
                    when (mode) {
                        0 -> label()
                        else -> CompositionLocalProvider(LocalLabelProtection provides (mode == 2)) { label() }
                    }
                }
            }
        }
        waitReady()
        val none = composeRule.onRoot().captureToImage().asAndroidBitmap()
        mode = 1; composeRule.waitForIdle()
        val off = composeRule.onRoot().captureToImage().asAndroidBitmap()
        assertThat(off.sameAs(none)).isTrue()
        mode = 2; composeRule.waitForIdle()
        val on = composeRule.onRoot().captureToImage().asAndroidBitmap()
        assertWithMessage("protection on changes the label").that(on.sameAs(none)).isFalse()
        mode = 1; composeRule.waitForIdle()
        assertThat(composeRule.onRoot().captureToImage().asAndroidBitmap().sameAs(none)).isTrue()
    }

    // ---- HomeSurface: page and dock names on IOS6, one text node each; background switch ----

    private fun homeState(background: HomeBackground): HomeUiState {
        val keys = LayoutFixtures.apps(20)
        val layout = LayoutEngine.initialise(keys)
        val apps = keys.mapIndexed { i, k -> InstalledApp(k, "App ${i + 1}") }.associateBy { it.key }
        return HomeUiState(layout = layout, apps = apps, pageCount = layout.pages.size, isDefaultLauncher = true, background = background)
    }

    private fun halos() = composeRule.onAllNodesWithTag("label_halo", useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun `HomeSurface halos page and dock names on an image and follows background changes`() {
        var state by mutableStateOf(homeState(HomeBackground.IOS6))
        var generation by mutableStateOf(0)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                androidx.compose.runtime.key(generation) {
                    HomeSurface(state = state, iconLoader = IconLoader(ApplicationProvider.getApplicationContext()), actions = HomeActions())
                }
            }
        }
        waitReady()
        assertWithMessage("halos on IOS6: 16 page + 4 dock names").that(halos()).isEqualTo(20)
        assertWithMessage("one text node per name").that(composeRule.onAllNodesWithText("App 1").fetchSemanticsNodes()).hasSize(1)
        val ios6 = composeRule.onRoot().captureToImage().asAndroidBitmap()
        state = state.copy(background = HomeBackground.BLACK)
        composeRule.waitForIdle()
        assertThat(halos()).isEqualTo(0)
        // FR-016: the Black step is pixel-identical to a surface that never had protection.
        val black = composeRule.onRoot().captureToImage().asAndroidBitmap()
        generation++
        composeRule.waitForIdle()
        assertWithMessage("Black after IOS6 equals a fresh Black render").that(composeRule.onRoot().captureToImage().asAndroidBitmap().sameAs(black)).isTrue()
        state = state.copy(background = HomeBackground.IOS6)
        waitReady()
        assertThat(halos()).isEqualTo(20)
        assertThat(composeRule.onRoot().captureToImage().asAndroidBitmap().sameAs(ios6)).isTrue()
    }

    /** 013 T051: the landscape (vertical pager) surface protects its page and dock names too. */
    @Test
    @Config(sdk = [36], qualifiers = "w852dp-h393dp-xhdpi")
    fun `landscape HomeSurface halos page and dock names on an image`() {
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(state = homeState(HomeBackground.IOS6), iconLoader = IconLoader(ApplicationProvider.getApplicationContext()), actions = HomeActions())
            }
        }
        waitReady()
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        assertWithMessage("landscape window").that(root.width).isGreaterThan(root.height)
        assertWithMessage("halos in landscape: 16 page + 4 dock names").that(halos()).isEqualTo(20)
        assertWithMessage("one text node per name").that(composeRule.onAllNodesWithText("App 1").fetchSemanticsNodes()).hasSize(1)
    }

    @Test
    fun `folder and Safe overlays draw no halo`() {
        val s = homeState(HomeBackground.IOS6)
        val keys = LayoutFixtures.apps(24).drop(20)
        val folderApps = keys.mapIndexed { i, k -> InstalledApp(k, "Folder App ${i + 1}") }
        val folder = LayoutFixtures.folder(id = "f", name = "Folder", apps = keys)
        val loader = IconLoader(ApplicationProvider.getApplicationContext())
        var overlay by mutableStateOf(0)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    HomeSurface(state = s, iconLoader = loader, actions = HomeActions())
                    when (overlay) {
                        1 -> FolderOverlay(
                            folder = folder, apps = s.apps + folderApps.associateBy { it.key }, iconLoader = loader,
                            reducedMotion = true, onTapApp = { _, _, _ -> }, onClose = {}, imageBackground = true,
                        )
                        2 -> dev.klarheit.launcher.ui.safe.SafeOverlay(
                            revealed = true, safeKeys = keys, apps = folderApps.associateBy { it.key }, iconLoader = loader,
                            reducedMotion = true, background = HomeBackground.IOS6, hoistedWallpaper = null,
                            onTapApp = { _, _, _ -> }, onTapAppFrom = { _, _, _, _, _ -> }, onLongPressApp = {}, onClose = {},
                        )
                        else -> Unit
                    }
                }
            }
        }
        waitReady()
        val home = halos()
        overlay = 1; composeRule.waitForIdle()
        assertWithMessage("folder names carry no halo").that(halos()).isEqualTo(home)
        overlay = 2; composeRule.waitForIdle()
        assertWithMessage("Safe names carry no halo").that(halos()).isEqualTo(home)
    }
}
