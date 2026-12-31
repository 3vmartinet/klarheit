package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

/**
 * 007 contract I1–I5, V1 and spec US2 scenarios 1–6. The spec counts cells from 1; the engine
 * from 0 (spec cell 9 = engine cell 8). Explicit package names, never `LayoutFixtures.app(n)`
 * order, which sorts as text.
 */
class LayoutEngineInsertSortedTest {

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)
    private fun ref(pkg: String) = ItemRef.App(key(pkg))

    private fun keyAt(layout: HomeLayout, page: Int, cell: Int): String? =
        (layout.pages.getOrNull(page)?.cells?.get(cell) as? ItemRef.App)?.key?.packageName

    /** Engine cells 0..9 sorted: two vendor apps, then eight others. */
    private val sortedTen = listOf(
        "com.android.settings",
        "com.google.android.calendar",
        "com.alpha.app",
        "com.bravo.app",
        "com.charlie.app",
        "com.delta.app",
        "com.echo.app",
        "com.foxtrot.app",
        "com.tpcstld.twozerogame",
        "org.zulu.app",
    )

    private fun sortedLayout(names: List<String> = sortedTen) = LayoutFixtures.layout(
        pages = listOf(LayoutFixtures.page(0, *names.mapIndexed { i, n -> i to ref(n) }.toTypedArray())),
    )

    @Test
    fun `scenario 1 - a middle app takes its sorted cell and later apps move one on`() {
        // Spec: brave at cell 8, twozerogame at cell 9 → engine cells 7 and 8 here.
        val names = sortedTen.toMutableList().also { it[7] = "com.brave.browser" }
            .sortedWith(compareBy<String> { !AppOrder.isVendor(it) }.thenBy { it.lowercase() })
        val layout = sortedLayout(names)
        val braveCell = names.indexOf("com.brave.browser")

        val result = LayoutEngine.insertSorted(layout, key("com.example.notes"))

        val expected = (names + "com.example.notes")
            .sortedWith(compareBy<String> { !AppOrder.isVendor(it) }.thenBy { it.lowercase() })
        assertThat(result.pages.single().cells.keys).isEqualTo((0 until expected.size).toSet())
        assertThat(expected.indices.map { keyAt(result, 0, it) }).isEqualTo(expected)
        // Nothing before the insertion point moved.
        val insertCell = expected.indexOf("com.example.notes")
        for (cell in 0 until insertCell) assertThat(keyAt(result, 0, cell)).isEqualTo(names[cell])
        assertThat(insertCell).isGreaterThan(braveCell)
        assertThat(result.revision).isEqualTo(layout.revision + 1)
    }

    @Test
    fun `scenario 2 - a full page spills its last item onto the next page`() {
        val names = (0 until PAGE_CELLS).map { "com.example.p%02d".format(it * 2) }
        val layout = sortedLayout(names)

        val result = LayoutEngine.insertSorted(layout, key("com.example.p03"))

        assertThat(result.pages).hasSize(2)
        assertThat(keyAt(result, 0, 2)).isEqualTo("com.example.p03")
        assertThat(keyAt(result, 0, 1)).isEqualTo("com.example.p02")
        assertThat(keyAt(result, 1, 0)).isEqualTo(names.last())
        assertThat(result.pages[1].cells).hasSize(1)
    }

    @Test
    fun `scenario 2 - a page is added only when the packed items no longer fit`() {
        val page0 = LayoutFixtures.page(0, *(0 until PAGE_CELLS).map { it to ref("com.example.p%02d".format(it * 2)) }.toTypedArray())
        val page1 = LayoutFixtures.page(1, 0 to ref("com.example.z1"))
        val layout = LayoutFixtures.layout(pages = listOf(page0, page1))

        val result = LayoutEngine.insertSorted(layout, key("com.example.p01"))

        assertThat(result.pages).hasSize(2)
        assertThat(keyAt(result, 0, 1)).isEqualTo("com.example.p01")
        assertThat(keyAt(result, 1, 0)).isEqualTo("com.example.p38")
        assertThat(keyAt(result, 1, 1)).isEqualTo("com.example.z1")
    }

    @Test
    fun `scenario 3 - a vendor app goes into the vendor block`() {
        val result = LayoutEngine.insertSorted(sortedLayout(), key("com.google.android.apps.docs"))

        assertThat(keyAt(result, 0, 0)).isEqualTo("com.android.settings")
        assertThat(keyAt(result, 0, 1)).isEqualTo("com.google.android.apps.docs")
        assertThat(keyAt(result, 0, 2)).isEqualTo("com.google.android.calendar")
        assertThat(keyAt(result, 0, 3)).isEqualTo("com.alpha.app")
    }

    @Test
    fun `scenario 4 - empty cells and pinned gaps after the point close, those before stay`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(
                    0,
                    0 to ref("com.alpha.app"),
                    // cell 1 empty, pinned
                    2 to ref("com.bravo.app"),
                    3 to ref("com.delta.app"),
                    // cells 4, 5 empty (5 pinned)
                    6 to ref("com.foxtrot.app"),
                    gaps = setOf(1, 5),
                ),
                LayoutFixtures.page(1, 3 to ref("org.zulu.app")),
            ),
        )

        val result = LayoutEngine.insertSorted(layout, key("com.charlie.app"))

        val page = result.pages.single()
        assertThat(page.cells.keys).containsExactly(0, 2, 3, 4, 5, 6)
        assertThat(keyAt(result, 0, 0)).isEqualTo("com.alpha.app")
        assertThat(keyAt(result, 0, 2)).isEqualTo("com.bravo.app")
        assertThat(keyAt(result, 0, 3)).isEqualTo("com.charlie.app")
        assertThat(keyAt(result, 0, 4)).isEqualTo("com.delta.app")
        assertThat(keyAt(result, 0, 5)).isEqualTo("com.foxtrot.app")
        assertThat(keyAt(result, 0, 6)).isEqualTo("org.zulu.app")
        assertThat(page.pinnedGaps).containsExactly(1)
    }

    @Test
    fun `scenario 5 - a folder after the point moves along with its contents`() {
        val folder = LayoutFixtures.folder("f1", "Tools", listOf(key("com.aaa.inside"), key("com.zzz.inside")))
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(
                    0,
                    0 to ref("com.alpha.app"),
                    1 to ref("com.delta.app"),
                    2 to ItemRef.Folder("f1"),
                    3 to ref("com.echo.app"),
                ),
            ),
            folders = mapOf("f1" to folder),
        )

        val result = LayoutEngine.insertSorted(layout, key("com.charlie.app"))

        assertThat(keyAt(result, 0, 1)).isEqualTo("com.charlie.app")
        assertThat(keyAt(result, 0, 2)).isEqualTo("com.delta.app")
        assertThat(result.pages.single().cells[3]).isEqualTo(ItemRef.Folder("f1"))
        assertThat(keyAt(result, 0, 4)).isEqualTo("com.echo.app")
        assertThat(result.folders["f1"]).isEqualTo(folder)
    }

    @Test
    fun `folders are passed over when choosing the insertion point`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(
                    0,
                    0 to ref("com.alpha.app"),
                    1 to ItemRef.Folder("f1"),
                    2 to ref("com.echo.app"),
                ),
            ),
            folders = mapOf("f1" to LayoutFixtures.folder("f1", apps = listOf(key("org.only.inside")))),
        )

        val result = LayoutEngine.insertSorted(layout, key("com.charlie.app"))

        assertThat(result.pages.single().cells[1]).isEqualTo(ItemRef.Folder("f1"))
        assertThat(keyAt(result, 0, 2)).isEqualTo("com.charlie.app")
        assertThat(keyAt(result, 0, 3)).isEqualTo("com.echo.app")
    }

    @Test
    fun `scenario 6 - empty cells before the point stay empty`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 0 to ref("com.alpha.app"), 5 to ref("com.echo.app")),
            ),
        )

        val result = LayoutEngine.insertSorted(layout, key("com.charlie.app"))

        assertThat(result.pages.single().cells.keys).containsExactly(0, 5, 6)
        assertThat(keyAt(result, 0, 5)).isEqualTo("com.charlie.app")
        assertThat(keyAt(result, 0, 6)).isEqualTo("com.echo.app")
    }

    @Test
    fun `with no later app the new app goes right after the last item, clearing a gap there`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 0 to ref("com.alpha.app"), 5 to ref("com.bravo.app"), gaps = setOf(6)),
            ),
        )

        val result = LayoutEngine.insertSorted(layout, key("org.zulu.app"))

        assertThat(keyAt(result, 0, 6)).isEqualTo("org.zulu.app")
        assertThat(result.pages.single().pinnedGaps).isEmpty()
    }

    @Test
    fun `a full last page spills a new last app onto a new page`() {
        val layout = sortedLayout((0 until PAGE_CELLS).map { "com.example.p%02d".format(it) })
        val result = LayoutEngine.insertSorted(layout, key("org.zulu.app"))
        assertThat(result.pages).hasSize(2)
        assertThat(keyAt(result, 1, 0)).isEqualTo("org.zulu.app")
    }

    @Test
    fun `the new app never goes into the dock or a folder, and is never duplicated`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 0 to ItemRef.Folder("f1"))),
            dock = LayoutFixtures.dock(null, ref("com.zz.dock")),
            folders = mapOf("f1" to LayoutFixtures.folder("f1", apps = listOf(key("com.aa.inside")))),
        )

        val result = LayoutEngine.insertSorted(layout, key("com.bb.new"))

        assertThat(result.dock).isEqualTo(layout.dock)
        assertThat(result.folders).isEqualTo(layout.folders)
        assertThat(keyAt(result, 0, 1)).isEqualTo("com.bb.new")
        assertThat(LayoutEngine.insertSorted(result, key("com.bb.new"))).isEqualTo(result)
    }
}
