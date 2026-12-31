package dev.klarheit.launcher.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.klarheit.launcher.icons.IconCache
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.icons.IconSource
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.ui.home.HomeActions
import dev.klarheit.launcher.ui.home.HomeSurface
import dev.klarheit.launcher.ui.home.HomeUiState
import dev.klarheit.launcher.ui.theme.KlarheitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 013 T021 (contract F1–F4, research R8): folder previews show each app's icon, never a letter, in
 * portrait and landscape.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class FolderPreviewIconTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val colours = listOf(0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFFFDD835, 0xFF8E24AA, 0xFF00ACC1, 0xFFFB8C00)
        .map { it.toInt() }

    private fun key(i: Int) = AppKey("com.example.fp$i", "com.example.fp$i.Main", 0)

    /** Apps named "Alpha …" so a letter preview would show "A". */
    private fun apps(count: Int) = (0 until count).map(::key).associateWith { InstalledApp(it, "Alpha ${it.packageName.takeLast(1)}") }

    private fun loader(nullFor: Set<AppKey> = emptySet()) = IconLoader(
        ApplicationProvider.getApplicationContext(),
        IconCache(16 * 1024 * 1024),
        IconSource { app ->
            if (app.key in nullFor) null else ColorDrawable(colours[app.key.packageName.takeLast(1).toInt()])
        },
    )

    private fun folder(count: Int) = Folder("f", "Folder", listOf((0 until count).associateWith(::key)))

    private fun show(count: Int, iconLoader: IconLoader) {
        val apps = apps(count)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                FolderIcon(
                    folder = folder(count), apps = apps, iconEdge = 120.dp, cellWidth = 150.dp, fontSizePx = 30f,
                    editMode = false, reducedMotion = true,
                    onClick = {}, onLongPress = {}, onHoldStart = {}, onHoldEnd = {},
                    onDragStart = {}, onDrag = {}, onDragEnd = {},
                    iconLoader = iconLoader,
                )
            }
        }
        waitForIcons(count)
    }

    private fun waitForIcons(count: Int) {
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { slotCentres().size >= minOf(count, 9) }
        composeRule.waitForIdle()
    }

    private fun slotCentres() = composeRule.onAllNodesWithTag("folder_preview_slot", useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.boundsInRoot.center }

    private fun capture(): Bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()

    private fun close(a: Int, b: Int, tol: Int = 6): Boolean =
        listOf(16, 8, 0).all { s -> kotlin.math.abs((a shr s and 0xFF) - (b shr s and 0xFF)) <= tol }

    private fun lum(c: Int) = (299 * (c shr 16 and 0xFF) + 587 * (c shr 8 and 0xFF) + 114 * (c and 0xFF)) / 1000

    /** Icons load off the main thread: poll (up to 5 s) until the tiles show them, then assert. */
    private fun assertSlotsShow(@Suppress("UNUSED_PARAMETER") first: Bitmap, count: Int, expected: (Int) -> Int) {
        fun matches(b: Bitmap) = slotCentres().take(count).withIndex().all { (i, c) -> close(b.getPixel(c.x.toInt(), c.y.toInt()), expected(i)) }
        runCatching { composeRule.waitUntil(5_000) { matches(capture()) } }
        val bitmap = capture()
        val centres = slotCentres()
        (0 until count).forEach { i ->
            val c = centres[i]
            val p = bitmap.getPixel(c.x.toInt(), c.y.toInt())
            assertWithMessage("slot $i centre #${Integer.toHexString(p)} want #${Integer.toHexString(expected(i))}").that(close(p, expected(i))).isTrue()
        }
    }

    @Test
    fun `occupied 2 x 2 tiles show each app's icon colour and no letter (F1, F2)`() {
        show(3, loader())
        assertThat(slotCentres()).hasSize(4)
        val bitmap = capture()
        assertSlotsShow(bitmap, 3) { colours[it] }
        assertThat(composeRule.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()
        // The empty tile: white α 0.08 over the folder, lighter than the gap between tiles (F3).
        val empty = slotCentres()[3]
        val gapX = ((slotCentres()[2].x + empty.x) / 2f).toInt()
        assertThat(lum(bitmap.getPixel(empty.x.toInt(), empty.y.toInt()))).isGreaterThan(lum(bitmap.getPixel(gapX, empty.y.toInt())))
    }

    @Test
    fun `3 x 3 previews keep 9 tiles with 7 icons (F2)`() {
        show(7, loader())
        assertThat(slotCentres()).hasSize(9)
        assertSlotsShow(capture(), 7) { colours[it] }
    }

    @Test
    fun `an icon that cannot load keeps the placeholder colour (F3)`() {
        show(2, loader(nullFor = setOf(key(1))))
        assertSlotsShow(capture(), 2) { if (it == 1) placeholderColor(key(1).packageName).toArgb() else colours[it] }
    }

    /** 013 T047 (FR-010, FR-011, SC-005): a drag-out starting on an existing preview never leaves a stale icon. */
    @Test
    fun `starting a drag-out on a shown preview moves the icons up and empties the freed tile`() {
        val apps = apps(3)
        var draggedOut by mutableStateOf<AppKey?>(null)
        val loader = loader()
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                FolderIcon(
                    folder = folder(3), apps = apps, iconEdge = 120.dp, cellWidth = 150.dp, fontSizePx = 30f,
                    editMode = false, reducedMotion = true,
                    onClick = {}, onLongPress = {}, onHoldStart = {}, onHoldEnd = {},
                    onDragStart = {}, onDrag = {}, onDragEnd = {},
                    iconLoader = loader, draggedOut = draggedOut,
                )
            }
        }
        waitForIcons(3)
        assertSlotsShow(capture(), 3) { colours[it] }
        val emptyLook = capture().let { b -> slotCentres()[3].let { b.getPixel(it.x.toInt(), it.y.toInt()) } }
        draggedOut = key(0)
        composeRule.waitForIdle()
        // First frame after the change: no tile may show another app's icon, and the freed tile is empty.
        val first = capture()
        val centres = slotCentres()
        fun at(b: Bitmap, i: Int) = b.getPixel(centres[i].x.toInt(), centres[i].y.toInt())
        assertWithMessage("tile 0 never shows the dragged app").that(close(at(first, 0), colours[0])).isFalse()
        assertWithMessage("tile 1 never shows app 2's predecessor").that(close(at(first, 1), colours[1])).isFalse()
        assertWithMessage("freed tile 2 is empty, not app 2's stale icon").that(close(at(first, 2), emptyLook)).isTrue()
        assertSlotsShow(capture(), 2) { colours[it + 1] }
        assertWithMessage("freed tile 2 stays empty").that(close(at(capture(), 2), emptyLook)).isTrue()
        // Drag cancelled: the dragged app comes back first.
        draggedOut = null
        composeRule.waitForIdle()
        assertSlotsShow(capture(), 3) { colours[it] }
    }

    @Test
    fun `an app dragged out is left out of the preview, compacted (F2)`() {
        val apps = apps(5)
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                FolderIcon(
                    folder = folder(5), apps = apps, iconEdge = 120.dp, cellWidth = 150.dp, fontSizePx = 30f,
                    editMode = false, reducedMotion = true,
                    onClick = {}, onLongPress = {}, onHoldStart = {}, onHoldEnd = {},
                    onDragStart = {}, onDrag = {}, onDragEnd = {},
                    iconLoader = loader(), draggedOut = key(1),
                )
            }
        }
        waitForIcons(4)
        // 4 remaining apps: a 2 × 2 grid, in order without app 1.
        assertThat(slotCentres()).hasSize(4)
        assertSlotsShow(capture(), 4) { listOf(0, 2, 3, 4).map(colours::get)[it] }
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-xhdpi")
    fun `landscape page and dock folders show the same icon previews (F4)`() {
        val pageApps = (0 until 3).map(::key)
        val all = apps(5)
        val layout = HomeLayout(
            pages = listOf(HomePage(0, mapOf(0 to ItemRef.Folder("f")))),
            dock = Dock(listOf(ItemRef.Folder("g"), null, null, null)),
            folders = mapOf(
                "f" to Folder("f", "Folder", listOf(pageApps.withIndex().associate { it.index to it.value })),
                "g" to Folder("g", "Dock", listOf(mapOf(0 to key(3), 1 to key(4)))),
            ),
        ).validate()
        composeRule.setContent {
            KlarheitTheme(darkTheme = true) {
                HomeSurface(
                    state = HomeUiState(layout = layout, apps = all, pageCount = 1, isDefaultLauncher = true),
                    iconLoader = loader(),
                    actions = HomeActions(),
                )
            }
        }
        waitForIcons(8)
        runCatching {
            composeRule.waitUntil(5_000) {
                val b = capture()
                composeRule.onAllNodesWithTag("folder_preview_slot", useUnmergedTree = true).fetchSemanticsNodes()
                    .mapNotNull { n -> n.config.getOrElseNullable(PreviewAppKey) { null }?.let { it to n.boundsInRoot.center } }
                    .all { (pkg, c) -> close(b.getPixel(c.x.toInt(), c.y.toInt()), colours[pkg.takeLast(1).toInt()]) }
            }
        }
        val bitmap = capture()
        val byPackage = composeRule.onAllNodesWithTag("folder_preview_slot", useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { n -> n.config.getOrElseNullable(PreviewAppKey) { null }?.let { it to n.boundsInRoot.center } }
        assertThat(byPackage.map { it.first }).containsExactly(*(0 until 5).map { key(it).packageName }.toTypedArray())
        byPackage.forEach { (pkg, c) ->
            val p = bitmap.getPixel(c.x.toInt(), c.y.toInt())
            assertWithMessage("$pkg #${Integer.toHexString(p)}").that(close(p, colours[pkg.takeLast(1).toInt()])).isTrue()
        }
        assertThat(composeRule.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()
    }
}
