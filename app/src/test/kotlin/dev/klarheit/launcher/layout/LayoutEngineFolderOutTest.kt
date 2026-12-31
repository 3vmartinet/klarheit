package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

/** 006 US1: every row of the data-model.md "Engine operations" table and the `Folder` rule. */
class LayoutEngineFolderOutTest {

    private val a = LayoutFixtures.app(0)
    private val b = LayoutFixtures.app(1)
    private val c = LayoutFixtures.app(2)
    private val d = LayoutFixtures.app(3)
    private val e = LayoutFixtures.app(4)

    /** Folder "f" (a, b, c) on page 0 cell 0; app d on cell 1; dock slot 0 holds e. */
    private fun base(folderApps: List<AppKey> = listOf(a, b, c)): HomeLayout = LayoutFixtures.layout(
        pages = listOf(LayoutFixtures.page(0, 0 to ItemRef.Folder("f"), 1 to ItemRef.App(d))),
        dock = LayoutFixtures.dock(ItemRef.App(e)),
        folders = mapOf("f" to LayoutFixtures.folder("f", apps = folderApps)),
    )

    private fun inside(cell: Int, folderPage: Int = 0, folderId: String = "f") =
        SlotLocation.InsideFolder(folderId, folderPage, cell)

    private fun HomeLayout.assertEveryAppOnce(expected: Collection<AppKey>) {
        validate()
        assertThat(LayoutEngine.allApps(this)).containsExactlyElementsIn(expected)
    }

    @Test
    fun `folder to empty cell places the app and keeps the folder`() {
        val result = LayoutEngine.move(base(), inside(1), SlotLocation.Page(0, 6))

        assertThat(result.pages.single().cells[6]).isEqualTo(ItemRef.App(b))
        assertThat(result.folders.getValue("f").apps).containsExactly(a, c).inOrder()
        result.assertEveryAppOnce(listOf(a, b, c, d, e))
    }

    @Test
    fun `folder to empty cell on another page`() {
        val layout = base().copy(pages = base().pages + LayoutFixtures.page(1, 0 to ItemRef.App(LayoutFixtures.app(9))))
            .validate()

        val result = LayoutEngine.move(layout, inside(0), SlotLocation.Page(1, 3))

        assertThat(result.pages[1].cells[3]).isEqualTo(ItemRef.App(a))
        result.assertEveryAppOnce(listOf(a, b, c, d, e, LayoutFixtures.app(9)))
    }

    @Test
    fun `folder app on a second folder page is read from that page`() {
        val many = (10 until 21).map(LayoutFixtures::app)
        val layout = base(folderApps = many)

        val result = LayoutEngine.move(layout, inside(cell = 1, folderPage = 1), SlotLocation.Page(0, 7))

        assertThat(result.pages.single().cells[7]).isEqualTo(ItemRef.App(many[10]))
        assertThat(result.folders.getValue("f").apps).doesNotContain(many[10])
        result.assertEveryAppOnce(many + listOf(d, e))
    }

    @Test
    fun `folder to empty dock slot docks the app`() {
        val result = LayoutEngine.move(base(), inside(2), SlotLocation.DockSlot(2))

        assertThat(result.dock.slots[2]).isEqualTo(ItemRef.App(c))
        assertThat(result.folders.getValue("f").apps).containsExactly(a, b).inOrder()
        result.assertEveryAppOnce(listOf(a, b, c, d, e))
    }

    @Test
    fun `folder to a docked app makes a new folder in the dock`() {
        val result = LayoutEngine.move(base(), inside(0), SlotLocation.DockSlot(0), folderIdProvider = { "g" })

        assertThat(result.dock.slots[0]).isEqualTo(ItemRef.Folder("g"))
        assertThat(result.folders.getValue("g").apps).containsExactly(e, a).inOrder()
        assertThat(result.folders.getValue("f").apps).containsExactly(b, c).inOrder()
        result.assertEveryAppOnce(listOf(a, b, c, d, e))
    }

    @Test
    fun `folder to an app on a page makes a new folder`() {
        val result = LayoutEngine.move(base(), inside(0), SlotLocation.Page(0, 1), folderIdProvider = { "g" })

        assertThat(result.pages.single().cells[1]).isEqualTo(ItemRef.Folder("g"))
        assertThat(result.folders.getValue("g").apps).containsExactly(d, a).inOrder()
        result.assertEveryAppOnce(listOf(a, b, c, d, e))
    }

    @Test
    fun `folder to another folder appends the app there`() {
        val layout = base().copy(
            pages = listOf(base().pages.single().copy(cells = base().pages.single().cells + (2 to ItemRef.Folder("g")))),
            folders = base().folders + ("g" to LayoutFixtures.folder("g", apps = listOf(LayoutFixtures.app(7)))),
        ).validate()

        val result = LayoutEngine.move(layout, inside(1), SlotLocation.Page(0, 2))

        assertThat(result.folders.getValue("g").apps).containsExactly(LayoutFixtures.app(7), b).inOrder()
        assertThat(result.folders.getValue("f").apps).containsExactly(a, c).inOrder()
        result.assertEveryAppOnce(listOf(a, b, c, d, e, LayoutFixtures.app(7)))
    }

    @Test
    fun `folder to a docked folder appends the app there`() {
        val layout = base().copy(
            dock = LayoutFixtures.dock(ItemRef.App(e), ItemRef.Folder("g")),
            folders = base().folders + ("g" to LayoutFixtures.folder("g", apps = listOf(LayoutFixtures.app(7)))),
        ).validate()

        val result = LayoutEngine.move(layout, inside(0), SlotLocation.DockSlot(1))

        assertThat(result.folders.getValue("g").apps).containsExactly(LayoutFixtures.app(7), a).inOrder()
        result.assertEveryAppOnce(listOf(a, b, c, d, e, LayoutFixtures.app(7)))
    }

    @Test
    fun `folder to its own tile is a no-op`() {
        val layout = base()

        assertThat(LayoutEngine.move(layout, inside(0), SlotLocation.Page(0, 0))).isSameInstanceAs(layout)
    }

    @Test
    fun `a refused move leaves the layout unchanged`() {
        val layout = base()

        assertThat(LayoutEngine.move(layout, inside(8), SlotLocation.Page(0, 5))).isSameInstanceAs(layout)
        assertThat(LayoutEngine.move(layout, inside(0), SlotLocation.Page(7, 5))).isSameInstanceAs(layout)
    }

    @Test
    fun `a one-app folder is kept after a drag-out leaves one app`() {
        val result = LayoutEngine.move(base(listOf(a, b)), inside(0), SlotLocation.Page(0, 4))

        assertThat(result.pages.single().cells[0]).isEqualTo(ItemRef.Folder("f"))
        assertThat(result.folders.getValue("f").apps).containsExactly(b)
        result.assertEveryAppOnce(listOf(a, b, d, e))
    }

    @Test
    fun `dragging the last app out removes the folder`() {
        val result = LayoutEngine.move(base(listOf(a)), inside(0), SlotLocation.Page(0, 4))

        assertThat(result.folders).isEmpty()
        assertThat(result.pages.single().cells).doesNotContainKey(0)
        assertThat(result.pages.single().cells[4]).isEqualTo(ItemRef.App(a))
        result.assertEveryAppOnce(listOf(a, d, e))
    }

    @Test
    fun `the last app dropped onto another app removes its folder`() {
        val result = LayoutEngine.move(base(listOf(a)), inside(0), SlotLocation.Page(0, 1), folderIdProvider = { "g" })

        assertThat(result.folders.keys).containsExactly("g")
        result.assertEveryAppOnce(listOf(a, d, e))
    }

    @Test
    fun `remove from folder uses the first free cell`() {
        val result = LayoutEngine.removeFromFolder(base(), "f", b)

        assertThat(result.pages.single().cells[2]).isEqualTo(ItemRef.App(b))
        assertThat(result.folders.getValue("f").apps).containsExactly(a, c).inOrder()
        result.assertEveryAppOnce(listOf(a, b, c, d, e))
    }

    @Test
    fun `remove from folder adds a page when every page is full`() {
        val full = LayoutFixtures.fullPage(0, offset = 100)
        val cells = full.cells + (0 to ItemRef.Folder("f"))
        val layout = LayoutFixtures.layout(
            pages = listOf(full.copy(cells = cells)),
            folders = mapOf("f" to LayoutFixtures.folder("f", apps = listOf(a, b))),
        )

        val result = LayoutEngine.removeFromFolder(layout, "f", a)

        assertThat(result.pages).hasSize(2)
        assertThat(result.pages[1].cells).containsExactly(0, ItemRef.App(a))
        assertThat(result.folders.getValue("f").apps).containsExactly(b)
        result.validate()
    }

    @Test
    fun `remove from folder keeps a one-app folder and removes an empty one`() {
        val kept = LayoutEngine.removeFromFolder(base(listOf(a, b)), "f", a)
        assertThat(kept.folders.getValue("f").apps).containsExactly(b)

        val gone = LayoutEngine.removeFromFolder(base(listOf(a)), "f", a)
        assertThat(gone.folders).isEmpty()
        gone.assertEveryAppOnce(listOf(a, d, e))
    }

    @Test
    fun `remove from folder with an unknown app is a no-op`() {
        val layout = base()

        assertThat(LayoutEngine.removeFromFolder(layout, "f", d)).isSameInstanceAs(layout)
    }

    @Test
    fun `uninstalling down to one app keeps the folder, and to zero removes it`() {
        val one = LayoutEngine.removeApp(base(listOf(a, b)), a)
        assertThat(one.folders.getValue("f").apps).containsExactly(b)
        assertThat(one.pages.single().cells[0]).isEqualTo(ItemRef.Folder("f"))

        val none = LayoutEngine.removeApp(base(listOf(a)), a)
        assertThat(none.folders).isEmpty()
        none.assertEveryAppOnce(listOf(d, e))
    }
}
