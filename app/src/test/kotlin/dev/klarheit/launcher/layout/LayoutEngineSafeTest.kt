package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures.app
import dev.klarheit.launcher.LayoutFixtures.appRef
import dev.klarheit.launcher.LayoutFixtures.apps
import dev.klarheit.launcher.model.ItemRef
import org.junit.Assert.assertThrows
import org.junit.Test

/** 008 contract S1, S2, S11–S13 (engine parts) and data-model `HomeLayout.safe` / rule I8. */
class LayoutEngineSafeTest {

    private fun grid(vararg indices: Int, gaps: Set<Int> = emptySet()) = HomeLayout(
        pages = listOf(HomePage(0, indices.withIndex().associate { (cell, i) -> cell to appRef(i) }, gaps)),
    ).validate()

    @Test
    fun `put to Safe from the grid closes the cell up like an uninstall (S1)`() {
        val layout = grid(0, 1, 2, 3)
        val safe = LayoutEngine.putToSafe(layout, app(1))
        val removed = LayoutEngine.removeApp(layout, app(1))

        assertThat(safe.pages).isEqualTo(removed.pages)
        assertThat(safe.safe).containsExactly(app(1))
        assertThat(safe.revision).isEqualTo(layout.revision + 1)
    }

    @Test
    fun `put to Safe from the dock leaves an empty slot (S2)`() {
        val layout = HomeLayout(
            pages = listOf(HomePage(0, mapOf(0 to appRef(0)))),
            dock = Dock(listOf(appRef(1), appRef(2), null, null)),
        ).validate()
        val safe = LayoutEngine.putToSafe(layout, app(2))

        assertThat(safe.dock.slots).containsExactly(appRef(1), null, null, null).inOrder()
        assertThat(safe.safe).containsExactly(app(2))
    }

    @Test
    fun `put to Safe from a folder follows the folder rule (S2)`() {
        val folder = Folder("f", "Folder", listOf(mapOf(0 to app(1), 1 to app(2))))
        val layout = HomeLayout(
            pages = listOf(HomePage(0, mapOf(0 to appRef(0), 1 to ItemRef.Folder("f")))),
            folders = mapOf("f" to folder),
        ).validate()

        val one = LayoutEngine.putToSafe(layout, app(1))
        assertThat(one.folders.getValue("f").apps).containsExactly(app(2))

        val none = LayoutEngine.putToSafe(one, app(2))
        assertThat(none.folders).isEmpty()
        assertThat(none.pages.single().cells.values).containsExactly(appRef(0))
        assertThat(none.safe).containsExactly(app(1), app(2)).inOrder()
    }

    @Test
    fun `Safe order is the order apps were put in, and a second put is a no-op`() {
        var layout = grid(0, 1, 2, 3)
        layout = LayoutEngine.putToSafe(layout, app(3))
        layout = LayoutEngine.putToSafe(layout, app(0))
        val again = LayoutEngine.putToSafe(layout, app(3))

        assertThat(layout.safe).containsExactly(app(3), app(0)).inOrder()
        assertThat(again).isSameInstanceAs(layout)
        assertThat(LayoutEngine.putToSafe(layout, app(9))).isSameInstanceAs(layout)
    }

    @Test
    fun `remove from Safe inserts with the given comparator (S11)`() {
        val layout = LayoutEngine.putToSafe(grid(0, 1, 2, 3), app(2))
        val backwards = Comparator<dev.klarheit.launcher.model.AppKey> { a, b -> b.packageName.compareTo(a.packageName) }

        val restored = LayoutEngine.removeFromSafe(layout, app(2), AppOrder.byPackage)
        assertThat(restored.safe).isEmpty()
        assertThat(restored.pages.single().cells.toSortedMap().values.toList())
            .containsExactly(appRef(0), appRef(1), appRef(2), appRef(3)).inOrder()

        val reversed = LayoutEngine.removeFromSafe(layout, app(2), backwards)
        // app2 sorts before app0 (the first grid app sorting after it) in reverse order.
        assertThat(reversed.pages.single().cells[0]).isEqualTo(appRef(2))
        assertThat(LayoutEngine.removeFromSafe(restored, app(2), AppOrder.byPackage)).isSameInstanceAs(restored)
    }

    @Test
    fun `removeApp drops a Safe app, and reconcile drops uninstalled Safe apps (S13)`() {
        val layout = LayoutEngine.putToSafe(grid(0, 1, 2), app(1))

        assertThat(LayoutEngine.removeApp(layout, app(1)).safe).isEmpty()
        val reconciled = LayoutEngine.reconcile(layout, listOf(app(0), app(2)))
        assertThat(reconciled.safe).isEmpty()
        assertThat(LayoutEngine.allApps(reconciled)).containsExactly(app(0), app(2))
    }

    @Test
    fun `reconcile keeps Safe apps out of the grid and never adds new installs to the Safe (S13)`() {
        val layout = LayoutEngine.putToSafe(grid(0, 1, 2), app(1))
        val reconciled = LayoutEngine.reconcile(layout, apps(4))

        assertThat(reconciled.safe).containsExactly(app(1))
        val onGrid = reconciled.pages.flatMap { it.cells.values }
        assertThat(onGrid).doesNotContain(appRef(1))
        assertThat(onGrid).contains(appRef(3))
    }

    @Test
    fun `reset empties the Safe and lays out every app (S12)`() {
        val layout = LayoutEngine.putToSafe(grid(0, 1, 2, 3, 4, 5), app(4))
        val reset = LayoutEngine.reset(layout, apps(6), List(DOCK_SLOTS) { null })

        assertThat(reset.safe).isEmpty()
        assertThat(LayoutEngine.allApps(reset)).containsExactlyElementsIn(apps(6))
    }

    @Test
    fun `validate rejects an app both in the Safe and on the grid (I8)`() {
        assertThrows(IllegalArgumentException::class.java) {
            HomeLayout(pages = listOf(HomePage(0, mapOf(0 to appRef(0)))), safe = listOf(app(0))).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            HomeLayout(safe = listOf(app(0), app(0))).validate()
        }
    }
}
