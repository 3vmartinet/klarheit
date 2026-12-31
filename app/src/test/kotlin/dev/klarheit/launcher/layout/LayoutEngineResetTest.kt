package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

/** 007 contract R1–R3, V1, V2. */
class LayoutEngineResetTest {

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)

    private val vendorA = key("com.google.android.calendar")
    private val vendorB = key("com.android.settings")
    private val other1 = key("com.brave.browser")
    private val other2 = key("com.tpcstld.twozerogame")
    private val other3 = key("org.example.notes")
    private val dockApp = key("com.example.phone")

    private fun arranged(): HomeLayout = LayoutFixtures.layout(
        pages = listOf(
            LayoutFixtures.page(
                0,
                0 to ItemRef.App(other2),
                3 to ItemRef.Folder("f1"),
                5 to ItemRef.App(vendorA),
                gaps = setOf(1, 2),
            ),
        ),
        dock = LayoutFixtures.dock(ItemRef.App(other1), null, null, null),
        folders = mapOf("f1" to LayoutFixtures.folder("f1", "Tools", listOf(vendorB, other3))),
    ).copy(revision = 41)

    private val installed = listOf(other2, vendorA, other1, vendorB, other3, dockApp)
    private val preferred = listOf(dockApp, null, null, null)

    @Test
    fun `reset drops folders, gaps and custom dock`() {
        val result = LayoutEngine.reset(arranged(), installed, preferred)

        assertThat(result.folders).isEmpty()
        assertThat(result.pages.all { it.pinnedGaps.isEmpty() }).isTrue()
        assertThat(result.dock.slots[0]).isEqualTo(ItemRef.App(dockApp))
        assertThat(LayoutEngine.allApps(result).toSet()).isEqualTo(installed.toSet())
        assertThat(LayoutEngine.allApps(result)).hasSize(installed.size)
    }

    @Test
    fun `grid is vendor-first and packed from page 0 cell 0`() {
        val result = LayoutEngine.reset(arranged(), installed, listOf(dockApp, other1, null, null))
        // Remaining dock slots fall back to the first sorted apps (fresh-install rule).
        val dockApps = result.dock.slots.filterNotNull().map { (it as ItemRef.App).key }
        val grid = result.pages.flatMap { page ->
            page.cells.toSortedMap().values.map { (it as ItemRef.App).key }
        }
        val expectedGrid = installed.sortedWith(AppOrder.byPackage).filterNot { it in dockApps }
        assertThat(grid).isEqualTo(expectedGrid)
        assertThat(result.pages.single().cells.keys).isEqualTo((0 until grid.size).toSet())
    }

    @Test
    fun `page count is ceil of grid apps over twenty`() {
        val many = (0 until 45).map { key("com.example.p%02d".format(it)) }
        val result = LayoutEngine.reset(HomeLayout.empty(), many, List(DOCK_SLOTS) { null })
        val gridCount = many.size - DOCK_SLOTS
        assertThat(result.pages).hasSize((gridCount + PAGE_CELLS - 1) / PAGE_CELLS)
        assertThat(result.pages.map { it.index }).isEqualTo(result.pages.indices.toList())
    }

    @Test
    fun `reset equals the fresh layout and bumps the revision`() {
        val previous = arranged()
        val result = LayoutEngine.reset(previous, installed, preferred)
        val fresh = LayoutEngine.reset(HomeLayout.empty(), installed.shuffled(java.util.Random(3)), preferred)

        assertThat(result.copy(revision = 0)).isEqualTo(fresh.copy(revision = 0))
        assertThat(result.revision).isEqualTo(previous.revision + 1)
    }
}
