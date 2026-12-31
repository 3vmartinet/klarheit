package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

class ReconciliationTest {

    /** 007 FR-007: an install goes to its sorted cell; a pinned gap after it is closed. */
    @Test
    fun `install is inserted at its sorted place and closes gaps after it`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(
                    0,
                    0 to LayoutFixtures.appRef(1),
                    1 to LayoutFixtures.appRef(3),
                    gaps = setOf(2),
                ),
            ),
        )

        val result = LayoutEngine.reconcile(layout, listOf(1, 3, 2).map(LayoutFixtures::app))

        val page = result.pages.single()
        assertThat((page.cells[0] as ItemRef.App).key).isEqualTo(LayoutFixtures.app(1))
        assertThat((page.cells[1] as ItemRef.App).key).isEqualTo(LayoutFixtures.app(2))
        assertThat((page.cells[2] as ItemRef.App).key).isEqualTo(LayoutFixtures.app(3))
        assertThat(page.pinnedGaps).isEmpty()
    }

    /** 007 I4: several apps added in one reconcile end up in AppOrder order. */
    @Test
    fun `several installs are inserted in sort order`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 0 to LayoutFixtures.appRef(5))),
        )
        val added = listOf(30, 4, 12).map(LayoutFixtures::app)

        val result = LayoutEngine.reconcile(layout, listOf(LayoutFixtures.app(5)) + added)

        val grid = result.pages.single().cells.toSortedMap().values.map { (it as ItemRef.App).key }
        assertThat(grid).isEqualTo((added + LayoutFixtures.app(5)).sortedWith(AppOrder.byPackage))
        // Text order, not numeric: app12 < app30 < app4 < app5.
        assertThat(grid.map { it.packageName.removePrefix("com.example.") })
            .containsExactly("app12", "app30", "app4", "app5").inOrder()
    }

    @Test
    fun `uninstall compacts upward only up to the next pinned gap`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(
                    0,
                    0 to LayoutFixtures.appRef(0),
                    1 to LayoutFixtures.appRef(1),
                    3 to LayoutFixtures.appRef(3),
                    gaps = setOf(2),
                ),
            ),
        )

        val result = LayoutEngine.removeApp(layout, LayoutFixtures.app(0))

        val cells = result.pages.single().cells
        assertThat((cells[0] as ItemRef.App).key).isEqualTo(LayoutFixtures.app(1))
        assertThat((cells[3] as ItemRef.App).key).isEqualTo(LayoutFixtures.app(3))
        assertThat(result.pages.single().pinnedGaps).contains(2)
    }

    @Test
    fun `a folder left with one member is kept (006 Folder rule)`() {
        val folder = LayoutFixtures.folder(
            id = "f",
            apps = listOf(LayoutFixtures.app(0), LayoutFixtures.app(1)),
        )
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 5 to ItemRef.Folder("f")),
            ),
            folders = mapOf("f" to folder),
        )

        val result = LayoutEngine.removeApp(layout, LayoutFixtures.app(0))

        assertThat(result.folders.getValue("f").apps).containsExactly(LayoutFixtures.app(1))
        assertThat(result.pages.single().cells[5]).isEqualTo(ItemRef.Folder("f"))
    }

    @Test
    fun `an emptied page is removed and indices stay contiguous`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 0 to LayoutFixtures.appRef(0)),
                LayoutFixtures.page(1, 0 to LayoutFixtures.appRef(1)),
                LayoutFixtures.page(2, 0 to LayoutFixtures.appRef(2)),
            ),
        )

        val result = LayoutEngine.removeApp(layout, LayoutFixtures.app(1))

        assertThat(result.pages).hasSize(2)
        assertThat(result.pages.map { it.index }).containsExactly(0, 1).inOrder()
        assertThat(LayoutEngine.allApps(result))
            .containsExactly(LayoutFixtures.app(0), LayoutFixtures.app(2))
    }

    @Test
    fun `reconciliation never duplicates an app`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(
                    0,
                    0 to LayoutFixtures.appRef(0),
                    1 to LayoutFixtures.appRef(1),
                ),
            ),
        )
        val installed = listOf(
            LayoutFixtures.app(1),
            LayoutFixtures.app(0),
            LayoutFixtures.app(0),
            LayoutFixtures.app(2),
        )

        val result = LayoutEngine.reconcile(layout, installed)

        val keys = LayoutEngine.allApps(result)
        assertThat(keys).containsNoDuplicates()
        assertThat(keys).containsExactlyElementsIn(
            listOf(LayoutFixtures.app(0), LayoutFixtures.app(1), LayoutFixtures.app(2)),
        )
    }

    @Test
    fun `every layout app is installed after reconciliation`() {
        val layout = LayoutEngine.initialise(LayoutFixtures.apps(30))
        val installed = LayoutFixtures.apps(10).filterIndexed { index, _ -> index % 2 == 0 }

        val result = LayoutEngine.reconcile(layout, installed)

        assertThat(LayoutEngine.allApps(result).toSet()).isEqualTo(installed.toSet())
    }

    /** 007: a sorted insert into a full page spills the last item onto page two cell zero. */
    @Test
    fun `inserting into a full twenty-cell page spills onto page two cell zero`() {
        val sorted = LayoutFixtures.apps(24).sortedWith(AppOrder.byPackage)
        val initial = LayoutEngine.reset(HomeLayout.empty(), sorted, List(DOCK_SLOTS) { null })
        val grid = initial.pages.single().cells.toSortedMap().values.map { (it as ItemRef.App).key }
        // com.example.app24 sorts between app23 and app3 (text order).
        val twentyFirst = LayoutFixtures.app(24)

        val result = LayoutEngine.insertSorted(initial, twentyFirst)

        assertThat(result.pages).hasSize(2)
        assertThat(result.pages[0].cells).hasSize(PAGE_CELLS)
        val all = result.pages.flatMap { p -> p.cells.toSortedMap().values.map { (it as ItemRef.App).key } }
        assertThat(all).isEqualTo((grid + twentyFirst).sortedWith(AppOrder.byPackage))
        assertThat((result.pages[1].cells[0] as ItemRef.App).key).isEqualTo(grid.last())
    }
}
