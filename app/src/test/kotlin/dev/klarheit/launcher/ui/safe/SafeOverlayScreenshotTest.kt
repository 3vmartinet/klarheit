package dev.klarheit.launcher.ui.safe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.home.safeOverlayKeys
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 010 T005: behaviour of the pre-opened Safe surface (contract S1, S3, S4, S5, S13, S14, T1, T2,
 * T5, A1, A3, A4 and data-model §4 tags). The Safe opens after the first frame, as in
 * production, so its Back handler registers after HomeSurface's.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-xhdpi")
class SafeOverlayScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val homeKeys = LayoutFixtures.apps(40)

    /** Safe keys never appear on the home pages (they left the grid on Put to Safe). */
    private fun safeKeys(count: Int): List<AppKey> = (100 until 100 + count).map(LayoutFixtures::app)

    private fun label(key: AppKey) = "Secret ${key.packageName.removePrefix("com.example.app")}"

    private fun state(safe: List<AppKey>): HomeUiState {
        val pages = homeKeys.chunked(20).mapIndexed { index, chunk ->
            HomePage(index, chunk.mapIndexed { cell, key -> cell to ItemRef.App(key) }.toMap())
        }
        val apps = homeKeys.mapIndexed { i, k -> InstalledApp(k, "App $i") } +
            safe.map { InstalledApp(it, label(it)) }
        return HomeUiState(
            layout = HomeLayout(pages = pages, dock = Dock(), safe = safe).validate(),
            apps = apps.associateBy { it.key },
            pageCount = pages.size,
            currentPage = 1,
            isDefaultLauncher = true,
        )
    }

    private val holder = mutableStateOf(HomeUiState())
    private val windowSize = mutableStateOf(DpSize(393.dp, 852.dp))
    private var closes = 0
    private val pageRequests = mutableListOf<Int>()
    private val homeTaps = mutableListOf<String>()
    private var safeRequests = 0

    private fun HomeUiState.locked() = copy(safeOpen = true, safeRevealed = false, safeUnlocking = true)
    private fun HomeUiState.revealed() = copy(safeOpen = true, safeRevealed = true, safeUnlocking = false)
    private fun HomeUiState.closed() = copy(safeOpen = false, safeRevealed = false, safeUnlocking = false)

    /**
     * Shows home Closed, then switches to [open] after the first frame. With [forceKeys], the
     * overlay gets the Safe keys even while locked, so the test fails if the locked branch
     * reads them (S14; the HomeScreen wiring is `safeOverlayKeys()`, tested in T004).
     */
    private fun show(open: HomeUiState, forceKeys: Boolean = false) {
        holder.value = open.closed()
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                Box(Modifier.requiredSize(windowSize.value)) {
                    val s = holder.value
                    HomeSurface(
                        state = s,
                        iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                        actions = HomeActions(
                            onTapApp = { app, _, _ -> homeTaps += app.label },
                            onPageChanged = { pageRequests += it },
                            onSafeRequested = { safeRequests++ },
                        ),
                        reducedMotion = true,
                    )
                    if (s.safeOpen) {
                        SafeOverlay(
                            revealed = s.safeRevealed,
                            safeKeys = if (forceKeys) s.layout.safe else s.safeOverlayKeys(),
                            apps = s.apps,
                            iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                            reducedMotion = true,
                            background = HomeBackground.BLACK,
                            hoistedWallpaper = null,
                            onTapApp = { app, _, _ -> homeTaps += "safe:" + app.label },
                            onTapAppFrom = { app, _, _, _, _ -> homeTaps += "safe:" + app.label },
                            onLongPressApp = {},
                            onClose = { closes++ },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        holder.value = open
        composeRule.waitForIdle()
    }

    private val iconUnderSafe = SemanticsMatcher("an icon_* tag") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("icon_") == true
    } and hasAnyAncestor(hasTestTag("safe_panel"))

    private fun bounds(tag: String) = composeRule.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()

    @Test
    fun `locked shows panel, title, glass and lock, and nothing from the Safe (S1 S3 S14 A1)`() {
        val safe = safeKeys(5)
        show(state(safe).locked(), forceKeys = true)

        for (tag in listOf("safe_panel", "safe_title", "safe_glass", "safe_locked")) {
            composeRule.onNodeWithTag(tag, useUnmergedTree = true).assertExists()
        }
        for (tag in listOf("safe_content", "safe_empty", "safe_dots", "icon_menu")) {
            composeRule.onNodeWithTag(tag, useUnmergedTree = true).assertDoesNotExist()
        }
        for (key in safe) {
            composeRule.onNodeWithTag("icon_${key.stableId}", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onAllNodesWithText(label(key), useUnmergedTree = true).assertCountEquals(0)
        }
        composeRule.onAllNodes(iconUnderSafe, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("safe_locked", useUnmergedTree = true)
            .assert(hasContentDescription("Safe, locked"))
        composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and
                (hasTestTag("safe_locked") or hasAnyAncestor(hasTestTag("safe_locked"))),
            useUnmergedTree = true,
        ).assertCountEquals(0)
        // Only the placeholder carries the description; the overlay does not repeat it.
        composeRule.onAllNodes(hasContentDescription("Safe, locked"), useUnmergedTree = true)
            .assertCountEquals(1)
    }

    @Test
    fun `the title sits above the glass and bounds stay the same locked vs revealed, two pages too (T1 T2)`() {
        val safe = safeKeys(12)
        show(state(safe).locked())
        composeRule.onNodeWithTag("safe_title", useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(androidx.compose.ui.text.AnnotatedString("Safe"))))
        val title = bounds("safe_title")
        val glass = bounds("safe_glass")
        assertThat((glass.top - title.bottom).value).isAtLeast(8f)

        holder.value = holder.value.revealed()
        composeRule.waitForIdle()
        assertThat(bounds("safe_title")).isEqualTo(title)
        assertThat(bounds("safe_glass")).isEqualTo(glass)
        composeRule.onNodeWithTag("safe_dots", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `landscape keeps title and glass inside the window (T5)`() {
        windowSize.value = DpSize(852.dp, 393.dp)
        show(state(safeKeys(3)).revealed())
        val title = bounds("safe_title")
        val glass = bounds("safe_glass")
        assertThat(title.top.value).isAtLeast(0f)
        assertThat(glass.bottom.value).isAtMost(393f)
        assertThat(glass.left.value).isAtLeast(0f)
        assertThat(glass.right.value).isAtMost(852f)
    }

    @Test
    fun `a resize while locked keeps the lock and a later reveal still works (edge case)`() {
        show(state(safeKeys(4)).locked())
        val before = bounds("safe_glass")
        windowSize.value = DpSize(852.dp, 393.dp)
        composeRule.waitForIdle()
        val after = bounds("safe_glass")
        // Positive control: the resize really reached the composition.
        assertThat(after).isNotEqualTo(before)
        composeRule.onNodeWithTag("safe_locked", useUnmergedTree = true).assertExists()
        assertThat(after.bottom.value).isAtMost(393f)
        assertThat(after.right.value).isAtMost(852f)

        holder.value = holder.value.revealed()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("safe_content", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `locked taps and Back do nothing and never reach home, revealed scrim and Back close (A3 A4 FR-009)`() {
        show(state(safeKeys(3)).locked())
        pageRequests.clear()
        val glass = bounds("safe_glass")
        // Scrim corner, then the glass centre, then a triple tap on the scrim.
        composeRule.onRoot().performTouchInput { click(Offset(20f, 20f)) }
        composeRule.onRoot().performTouchInput {
            click(Offset(((glass.left + glass.right) / 2).toPx(), ((glass.top + glass.bottom) / 2).toPx()))
        }
        composeRule.onRoot().performTouchInput {
            val p = Offset(20f, height - 20f)
            click(p); advanceEventTime(80); click(p); advanceEventTime(80); click(p)
        }
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertThat(closes).isEqualTo(0)
        assertThat(pageRequests).doesNotContain(0)
        assertThat(homeTaps).isEmpty()
        assertThat(safeRequests).isEqualTo(0)
        composeRule.onNodeWithTag("safe_locked", useUnmergedTree = true).assertExists()

        holder.value = holder.value.revealed()
        composeRule.waitForIdle()
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertThat(closes).isEqualTo(1)
        assertThat(pageRequests).doesNotContain(0)
        composeRule.onRoot().performTouchInput { click(Offset(20f, 20f)) }
        composeRule.waitForIdle()
        assertThat(closes).isEqualTo(2)
    }

    @Test
    fun `Denied removes the locked panel and leaves home as it was (S5)`() {
        show(state(safeKeys(2)).locked())
        holder.value = holder.value.closed()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("safe_panel", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("icon_${homeKeys[24].stableId}", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the reveal swaps content into the same panel, and an empty Safe says so (S4 S13)`() {
        val safe = safeKeys(4)
        show(state(safe).locked())
        val panelId = composeRule.onNodeWithTag("safe_panel", useUnmergedTree = true).fetchSemanticsNode().id

        holder.value = holder.value.revealed()
        composeRule.waitForIdle()
        assertThat(composeRule.onNodeWithTag("safe_panel", useUnmergedTree = true).fetchSemanticsNode().id)
            .isEqualTo(panelId)
        composeRule.onNodeWithTag("safe_locked", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNode(hasTestTag("safe_content") and hasAnyAncestor(hasTestTag("safe_panel")), useUnmergedTree = true)
            .assertExists()
        for (key in safe) {
            composeRule.onNode(hasTestTag("icon_${key.stableId}") and hasAnyAncestor(hasTestTag("safe_panel")), useUnmergedTree = true)
                .assertExists()
        }

        holder.value = state(emptyList()).revealed()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("safe_empty", useUnmergedTree = true).assertExists()
        composeRule.onAllNodesWithText("No apps in Safe", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithTag("safe_panel", useUnmergedTree = true).assertCountEquals(1)
    }

    // ------------------------------------------------------------------------------------
    // 010 T013: Liquid Glass goldens, pixels, contrast, theme, reveal timing and backdrop.
    // ------------------------------------------------------------------------------------

    private val dark = mutableStateOf(true)
    private val direction = mutableStateOf(androidx.compose.ui.unit.LayoutDirection.Ltr)
    private val textAlpha = mutableStateOf(1f)
    private val glyphAlpha = mutableStateOf(1f)
    private val reduced = mutableStateOf(true)
    private val selected = mutableStateOf(HomeBackground.BLACK)
    /** When set, the overlay gets this pair instead of the one decoded for [selected]. */
    private val forcedWallpaper = mutableStateOf<dev.klarheit.launcher.ui.home.HoistedWallpaper?>(null)

    /** Home with full pages behind the overlay, the selected background, theme and direction. */
    private var sceneSet = false

    /** Sets the content once; later calls close the Safe, then open it with [open]. */
    private fun scene(open: HomeUiState) {
        holder.value = open.closed()
        if (sceneSet) {
            composeRule.waitForIdle()
            holder.value = open
            composeRule.waitForIdle()
            awaitBackdrop()
            return
        }
        sceneSet = true
        composeRule.setContent {
            KlarheitTheme(darkTheme = dark.value) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides direction.value,
                ) {
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.requiredSize(windowSize.value)) {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val w = with(density) { maxWidth.roundToPx() }
                        val h = with(density) { maxHeight.roundToPx() }
                        val decoded = dev.klarheit.launcher.ui.home.rememberWallpaper(selected.value, w, h)
                        val s = holder.value.copy(background = selected.value)
                        HomeSurface(
                            state = s,
                            iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                            actions = HomeActions(),
                            reducedMotion = true,
                            hoistedWallpaper = decoded,
                        )
                        if (s.safeOpen) {
                            SafeOverlay(
                                revealed = s.safeRevealed,
                                safeKeys = s.safeOverlayKeys(),
                                apps = s.apps,
                                iconLoader = IconLoader(ApplicationProvider.getApplicationContext()),
                                reducedMotion = reduced.value,
                                background = selected.value,
                                hoistedWallpaper = forcedWallpaper.value ?: decoded,
                                onTapApp = { _, _, _ -> },
                                onTapAppFrom = { _, _, _, _, _ -> },
                                onLongPressApp = {},
                                onClose = {},
                                textAlpha = textAlpha.value,
                                glyphAlpha = glyphAlpha.value,
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        holder.value = open
        composeRule.waitForIdle()
        awaitBackdrop()
    }

    private fun awaitBackdrop() {
        if (selected.value.isImage) {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("safe_backdrop_ready", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        composeRule.waitForIdle()
    }

    /** 393×852 at xhdpi: 2 px per dp. */
    private val pxPerDp = 2f

    private fun capture(): android.graphics.Bitmap =
        composeRule.onRoot().captureToImage().asAndroidBitmap()

    private fun pxRect(tag: String): android.graphics.Rect {
        val b = bounds(tag)
        return android.graphics.Rect(
            (b.left.value * pxPerDp).toInt(), (b.top.value * pxPerDp).toInt(),
            (b.right.value * pxPerDp).toInt(), (b.bottom.value * pxPerDp).toInt(),
        )
    }

    private fun lum(argb: Int): Double {
        fun ch(v: Int): Double { val c = v / 255.0; return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch((argb shr 16) and 0xFF) + 0.7152 * ch((argb shr 8) and 0xFF) + 0.0722 * ch(argb and 0xFF)
    }

    private fun contrast(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)

    /** The brightest (dark mode) or darkest (light mode) backdrop luminance inside [r]. */
    private fun worst(bitmap: android.graphics.Bitmap, r: android.graphics.Rect, darkMode: Boolean): Double {
        var best = if (darkMode) -1.0 else 2.0
        for (y in r.top.coerceAtLeast(0) until r.bottom.coerceAtMost(bitmap.height)) {
            for (x in r.left.coerceAtLeast(0) until r.right.coerceAtMost(bitmap.width)) {
                val l = lum(bitmap.getPixel(x, y))
                best = if (darkMode) maxOf(best, l) else minOf(best, l)
            }
        }
        return best
    }

    private val backgrounds = listOf(HomeBackground.BLACK, HomeBackground.IOS4, HomeBackground.IOS6)

    @Test
    fun `goldens for locked and revealed on every background in both themes (V1 SC-005)`() {
        for (bg in backgrounds) for (isDark in listOf(true, false)) for (open in listOf("locked", "revealed")) {
            selected.value = bg
            dark.value = isDark
            val base = state(safeKeys(7))
            scene(if (open == "locked") base.locked() else base.revealed())
            val theme = if (isDark) "dark" else "light"
            composeRule.onRoot().captureRoboImage("src/test/screenshots/safe_${open}_${bg.name.lowercase()}_$theme.png")
        }
    }

    @Test
    fun `image backgrounds show a blurred backdrop and BLACK a theme gradient, never an opaque card (V1 V2)`() {
        for (bg in listOf(HomeBackground.IOS4, HomeBackground.IOS6)) {
            selected.value = bg
            scene(state(safeKeys(1)).locked())
            val glass = pxRect("safe_glass")
            val withPanel = capture()
            holder.value = holder.value.closed()
            composeRule.waitForIdle()
            val wallpaper = capture()
            // Mean horizontal gradient in a strip inside the glass, away from rim and glyph.
            fun roughness(b: android.graphics.Bitmap): Double {
                var sum = 0.0; var n = 0
                val y0 = glass.top + glass.height() / 6
                for (y in y0 until y0 + 20) for (x in glass.left + 24 until glass.right - 25) {
                    sum += Math.abs(lum(b.getPixel(x + 1, y)) - lum(b.getPixel(x, y))); n++
                }
                return sum / n
            }
            assertThat(roughness(withPanel)).isLessThan(roughness(wallpaper))
            val strip = (glass.left + 24 until glass.right - 24).map { lum(withPanel.getPixel(it, glass.top + glass.height() / 6)) }
            assertThat(strip.max() - strip.min()).isGreaterThan(0.0005)
        }
        selected.value = HomeBackground.BLACK
        scene(state(safeKeys(1)).locked())
        val glass = pxRect("safe_glass")
        val b = capture()
        val top = lum(b.getPixel(glass.centerX() + 60, glass.top + 30))
        val bottom = lum(b.getPixel(glass.centerX() + 60, glass.bottom - 30))
        assertThat(top).isNotEqualTo(bottom)
        val surfaceVariant = dev.klarheit.launcher.ui.theme.Graphite.copy(alpha = 0.97f)
        assertThat(b.getPixel(glass.centerX() + 60, glass.top + 30))
            .isNotEqualTo((surfaceVariant).toArgb())
    }

    @Test
    fun `the rim is brighter top-left and bottom-right, also in RTL, and the grain is deterministic (V3 V4 T4)`() {
        for (dir in listOf(androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.unit.LayoutDirection.Rtl)) {
            direction.value = dir
            scene(state(safeKeys(1)).locked())
            val g = pxRect("safe_glass")
            val b = capture()
            val dx = g.width() / 5
            val inset = 1
            val topLeft = lum(b.getPixel(g.left + dx, g.top + inset))
            val topRight = lum(b.getPixel(g.right - dx, g.top + inset))
            val bottomRight = lum(b.getPixel(g.right - dx, g.bottom - 1 - inset))
            val bottomLeft = lum(b.getPixel(g.left + dx, g.bottom - 1 - inset))
            assertThat(topLeft).isGreaterThan(topRight)
            assertThat(bottomRight).isGreaterThan(bottomLeft)
            // T3/T4: 28 dp margins and a centred title in both directions.
            assertThat(bounds("safe_glass").left.value).isWithin(0.5f).of(28f)
            assertThat(bounds("safe_glass").right.value).isWithin(0.5f).of(393f - 28f)
            val title = bounds("safe_title")
            assertThat(((title.left + title.right) / 2).value).isWithin(1f).of(393f / 2)
            val again = capture()
            assertThat(again.sameAs(b)).isTrue()
        }
    }

    @Test
    fun `the shadow darkens just outside the card (V5)`() {
        dark.value = false
        scene(state(safeKeys(1)).locked())
        val g = pxRect("safe_glass")
        val b = capture()
        val near = lum(b.getPixel(g.centerX(), g.bottom + (8 * pxPerDp).toInt()))
        val far = lum(b.getPixel(g.centerX(), g.bottom + (80 * pxPerDp).toInt()))
        assertThat(near).isLessThan(far)
    }

    @Test
    fun `the locked glass shows one centred glyph and nothing else (S3 FR-002)`() {
        for (isDark in listOf(true, false)) {
            dark.value = isDark
            glyphAlpha.value = 1f
            scene(state(safeKeys(3)).locked())
            val g = pxRect("safe_glass")
            val with = capture()
            glyphAlpha.value = 0f
            composeRule.waitForIdle()
            val without = capture()
            val diff = HashSet<Long>()
            for (y in g.top until g.bottom) for (x in g.left until g.right) {
                if (with.getPixel(x, y) != without.getPixel(x, y)) diff += (y.toLong() shl 32) or x.toLong()
            }
            assertThat(diff).isNotEmpty()
            // One 8-connected region.
            val start = diff.first()
            val seen = HashSet<Long>(); val queue = ArrayDeque(listOf(start)); seen += start
            while (queue.isNotEmpty()) {
                val p = queue.removeFirst(); val py = (p shr 32).toInt(); val px = (p and 0xFFFFFFFF).toInt()
                for (oy in -1..1) for (ox in -1..1) {
                    val q = ((py + oy).toLong() shl 32) or (px + ox).toLong()
                    if (q in diff && seen.add(q)) queue += q
                }
            }
            assertThat(seen.size).isEqualTo(diff.size)
            val cx = diff.map { (it and 0xFFFFFFFF).toDouble() }.average()
            val cy = diff.map { (it shr 32).toDouble() }.average()
            assertThat(cx).isWithin(2.0 * pxPerDp).of(g.exactCenterX().toDouble())
            assertThat(cy).isWithin(2.0 * pxPerDp).of(g.exactCenterY().toDouble())
        }
    }

    @Test
    fun `title, labels and the empty message keep 4_5 to 1 in both themes on every background (V7 V10 SC-008)`() {
        for (bg in backgrounds) for (isDark in listOf(true, false)) for (empty in listOf(false, true)) {
            selected.value = bg
            dark.value = isDark
            textAlpha.value = 1f
            scene(state(if (empty) emptyList() else safeKeys(7)).revealed())
            val text = if (isDark) dev.klarheit.launcher.ui.theme.LabelOnDark else dev.klarheit.launcher.ui.theme.LabelOnLight
            val textLum = lum((text).toArgb())
            val title = pxRect("safe_title")
            val labelBands = if (empty) listOf(pxRect("safe_empty")) else safeKeys(7).map { key ->
                // The tag is on the tile; the label sits in the 22 dp below it, cell-wide.
                val r = pxRect("icon_${key.stableId}")
                val half = (44 * pxPerDp).toInt()
                android.graphics.Rect(r.centerX() - half, r.bottom + (3 * pxPerDp).toInt(), r.centerX() + half, r.bottom + (20 * pxPerDp).toInt())
            }
            textAlpha.value = 0f
            composeRule.waitForIdle()
            val hidden = capture()
            val where = "${bg.name} ${if (isDark) "dark" else "light"} empty=$empty"
            assertWithMessage("title $where").that(contrast(textLum, worst(hidden, title, isDark))).isAtLeast(4.5)
            for (band in labelBands) {
                assertWithMessage("label/empty $where").that(contrast(textLum, worst(hidden, band, isDark))).isAtLeast(4.5)
            }
        }
    }

    @Test
    fun `a theme switch while open recolours the glass without closing or locking again (V9 SC-007)`() {
        dark.value = true
        scene(state(safeKeys(3)).revealed())
        val g = pxRect("safe_glass")
        val before = lum(capture().getPixel(g.centerX(), g.top + 40))
        dark.value = false
        composeRule.waitForIdle()
        val after = lum(capture().getPixel(g.centerX(), g.top + 40))
        assertThat(after).isGreaterThan(before)
        composeRule.onNodeWithTag("safe_panel", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("safe_locked", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("safe_content", useUnmergedTree = true).assertExists()
        // A2: the title and the apps' labels and click actions stay exposed.
        composeRule.onAllNodesWithText("Safe", useUnmergedTree = true).assertCountEquals(1)
        for (key in safeKeys(3)) {
            composeRule.onNodeWithTag("icon_${key.stableId}")
                .assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnClick))
                .assert(hasContentDescription(label(key), substring = true))
        }
    }

    @Test
    fun `the reveal is a short crossfade with animations on and instant under reduced motion (FR-004 V6 V8 P2)`() {
        for (reduce in listOf(false, true)) {
            reduced.value = reduce
            scene(state(safeKeys(3)).locked())
            val glass = bounds("safe_glass")
            composeRule.mainClock.autoAdvance = false
            holder.value = holder.value.revealed()
            fun count(tag: String) =
                composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size
            // The fade starts on the frame the revealed contents first compose; time from there,
            // not from the state write (the paused clock delivers it a few frames later).
            var frames = 0
            while (count("safe_content") == 0) {
                composeRule.mainClock.advanceTimeByFrame()
                assertThat(++frames).isLessThan(30)
            }
            val start = composeRule.mainClock.currentTime
            if (reduce) {
                assertThat(count("safe_locked")).isEqualTo(0)
            } else {
                composeRule.mainClock.advanceTimeBy(REVEAL_MS / 2L)
                // Mid-crossfade: both bodies are there, and the card neither moves nor scales.
                assertThat(count("safe_locked")).isEqualTo(1)
                assertThat(bounds("safe_glass")).isEqualTo(glass)
                while (count("safe_locked") > 0) {
                    composeRule.mainClock.advanceTimeByFrame()
                    assertWithMessage("locked body still shown").that(composeRule.mainClock.currentTime - start)
                        .isAtMost(REVEAL_MS + 2 * 16L)
                }
            }
            composeRule.onNodeWithTag("safe_content", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("safe_locked", useUnmergedTree = true).assertDoesNotExist()
            assertThat(bounds("safe_glass")).isEqualTo(glass)
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `the backdrop is ready only on images, rebuilt for the new bitmap, and blurred off main (V11 P1)`() {
        selected.value = HomeBackground.BLACK
        scene(state(safeKeys(1)).locked())
        composeRule.onNodeWithTag("safe_backdrop_ready", useUnmergedTree = true).assertDoesNotExist()

        val resources = ApplicationProvider.getApplicationContext<android.content.Context>().resources
        val ios4 = dev.klarheit.launcher.ui.home.decodeForWindow(resources, dev.klarheit.launcher.R.drawable.wallpaper_ios4, 786, 1704)
        val ios6 = dev.klarheit.launcher.ui.home.decodeForWindow(resources, dev.klarheit.launcher.R.drawable.wallpaper_ios6, 786, 1704)
        forcedWallpaper.value = dev.klarheit.launcher.ui.home.HoistedWallpaper(HomeBackground.IOS4, ios4)
        selected.value = HomeBackground.IOS4
        awaitBackdrop()
        fun ready() = composeRule.onNodeWithTag("safe_backdrop_ready", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        composeRule.waitUntil(10_000) { ready() == "IOS4:${System.identityHashCode(ios4)}" }
        assertThat(GlassBlurProbe.lastThread).isNotNull()
        assertThat(GlassBlurProbe.lastThread).isNotEqualTo(android.os.Looper.getMainLooper().thread)

        // The selection moves on while the pair still holds the IOS4 bitmap: never "IOS6:<ios4>".
        selected.value = HomeBackground.IOS6
        repeat(5) {
            composeRule.mainClock.advanceTimeBy(50)
            composeRule.waitForIdle()
            assertThat(ready()).isNotEqualTo("IOS6:${System.identityHashCode(ios4)}")
        }
        forcedWallpaper.value = dev.klarheit.launcher.ui.home.HoistedWallpaper(HomeBackground.IOS6, ios6)
        composeRule.waitUntil(10_000) { ready() == "IOS6:${System.identityHashCode(ios6)}" }
    }

    @Test
    fun `a suspended Safe app shows once revealed and never while locked (edge case)`() {
        val safe = safeKeys(2)
        val base = state(safe).let { s ->
            s.copy(apps = s.apps + (safe[0] to s.apps.getValue(safe[0]).copy(isSuspended = true)))
        }
        scene(base.locked())
        composeRule.onNodeWithTag("icon_${safe[0].stableId}", useUnmergedTree = true).assertDoesNotExist()
        holder.value = base.revealed()
        composeRule.waitForIdle()
        composeRule.onNode(hasTestTag("icon_${safe[0].stableId}") and hasAnyAncestor(hasTestTag("safe_panel")), useUnmergedTree = true)
            .assertExists()
    }
}
