package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

class LayoutEngineMoveTest {

    private val a = LayoutFixtures.app(0)
    private val b = LayoutFixtures.app(1)
    private val c = LayoutFixtures.app(2)

    @Test
    fun `move to an empty cell leaves a pinned gap at the source`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 0 to ItemRef.App(a), 1 to ItemRef.App(b)),
            ),
        )

        val result = LayoutEngine.moveWithinPage(layout, 0, 0, 3)

        assertThat((result.pages.single().cells[3] as ItemRef.App).key).isEqualTo(a)
        assertThat(result.pages.single().cells).doesNotContainKey(0)
        assertThat(result.pages.single().pinnedGaps).containsExactly(0)
    }

    @Test
    fun `move to an occupied cell swaps and creates no gap`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 0 to ItemRef.App(a), 1 to ItemRef.App(b)),
            ),
        )

        val result = LayoutEngine.moveWithinPage(layout, 0, 0, 1)

        assertThat((result.pages.single().cells[0] as ItemRef.App).key).isEqualTo(b)
        assertThat((result.pages.single().cells[1] as ItemRef.App).key).isEqualTo(a)
        assertThat(result.pages.single().pinnedGaps).isEmpty()
    }

    @Test
    fun `cross-page move deletes an emptied source page`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 0 to ItemRef.App(a), 1 to ItemRef.App(b)),
                LayoutFixtures.page(1, 0 to ItemRef.App(c)),
            ),
        )

        val result = LayoutEngine.moveAcrossPages(layout, 1, 0, 0, 5)

        assertThat(result.pages).hasSize(1)
        assertThat((result.pages.single().cells[5] as ItemRef.App).key).isEqualTo(c)
        assertThat(result.pages.map { it.index }).containsExactly(0)
    }

    @Test
    fun `dock accepts a move into an empty slot`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 0 to ItemRef.App(a))),
            dock = LayoutFixtures.dock(null, null, null, null),
        )

        val result = LayoutEngine.moveToDock(layout, 0, 0, 2)

        assertThat((result.dock.slots[2] as ItemRef.App).key).isEqualTo(a)
        assertThat(LayoutEngine.allApps(result)).containsExactly(a)
    }

    @Test
    fun `dock swaps when it still has a free slot`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 0 to ItemRef.App(a))),
            dock = LayoutFixtures.dock(ItemRef.App(b), null, null, null),
        )

        val result = LayoutEngine.moveToDock(layout, 0, 0, 0)

        assertThat((result.dock.slots[0] as ItemRef.App).key).isEqualTo(a)
        assertThat((result.pages.single().cells[0] as ItemRef.App).key).isEqualTo(b)
    }

    @Test
    fun `a full dock rejects a fifth icon`() {
        val dockApps = LayoutFixtures.apps(4).map(ItemRef::App)
        val outsider = LayoutFixtures.app(10)
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 0 to ItemRef.App(outsider))),
            dock = LayoutFixtures.dock(*dockApps.toTypedArray()),
        )

        val result = LayoutEngine.moveToDock(layout, 0, 0, 1)

        assertThat(result).isEqualTo(layout)
    }

    @Test
    fun `moving out of the dock clears the slot`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0)),
            dock = LayoutFixtures.dock(ItemRef.App(a), null, null, null),
        )

        val result = LayoutEngine.moveFromDock(layout, 0, 0, 5)

        assertThat(result.dock.slots[0]).isNull()
        assertThat((result.pages.single().cells[5] as ItemRef.App).key).isEqualTo(a)
    }

    @Test
    fun `dropping an app on an app creates a folder and pins the source gap`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 0 to ItemRef.App(a), 1 to ItemRef.App(b)),
            ),
        )

        val result = LayoutEngine.move(
            layout = layout,
            from = SlotLocation.Page(0, 0),
            to = SlotLocation.Page(0, 1),
            folderName = "Work",
        )

        assertThat(result.pages.single().pinnedGaps).contains(0)
        val folderRef = result.pages.single().cells[1] as ItemRef.Folder
        val folder = result.folders.getValue(folderRef.folderId)
        assertThat(folder.name).isEqualTo("Work")
        assertThat(folder.apps).containsExactly(b, a).inOrder()
    }

    @Test
    fun `an app can move into an existing folder`() {
        val folder = LayoutFixtures.folder("f", apps = listOf(b))
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(
                    0,
                    0 to ItemRef.App(a),
                    5 to ItemRef.Folder("f"),
                ),
            ),
            folders = mapOf("f" to folder),
        )

        val result = LayoutEngine.moveIntoFolder(layout, "f", SlotLocation.Page(0, 0))

        assertThat(result.folders.getValue("f").apps).containsExactly(b, a).inOrder()
        assertThat(result.pages.single().cells).doesNotContainKey(0)
        assertThat(result.pages.single().pinnedGaps).contains(0)
    }

    @Test
    fun `moving the last-but-one app out keeps a one-app folder (006 Folder rule)`() {
        val folder = LayoutFixtures.folder("f", apps = listOf(a, b))
        val layout = LayoutFixtures.layout(
            pages = listOf(
                LayoutFixtures.page(0, 5 to ItemRef.Folder("f")),
            ),
            folders = mapOf("f" to folder),
        )

        val result = LayoutEngine.moveOutOfFolder(layout, "f", a, 0, 10)

        assertThat(result.folders.getValue("f").apps).containsExactly(b)
        assertThat(result.pages.single().cells[5]).isEqualTo(ItemRef.Folder("f"))
        assertThat((result.pages.single().cells[10] as ItemRef.App).key).isEqualTo(a)
    }

    @Test
    fun `dissolve returns all folder members to free cells`() {
        val folder = LayoutFixtures.folder("f", apps = listOf(a, b, c))
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 5 to ItemRef.Folder("f"))),
            folders = mapOf("f" to folder),
        )

        val result = LayoutEngine.dissolveFolder(layout, "f")

        assertThat(result.folders).isEmpty()
        assertThat(result.pages.single().cells).doesNotContainKey(5)
        assertThat(LayoutEngine.allApps(result)).containsExactly(a, b, c)
    }

    @Test
    fun `rename trims blanks and caps at forty characters`() {
        val folder = LayoutFixtures.folder("f", apps = listOf(a, b))
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 0 to ItemRef.Folder("f"))),
            folders = mapOf("f" to folder),
        )

        assertThat(LayoutEngine.renameFolder(layout, "f", "   ").folders.getValue("f").name)
            .isEqualTo("Folder")
        val longName = "x".repeat(60)
        assertThat(LayoutEngine.renameFolder(layout, "f", longName).folders.getValue("f").name)
            .hasLength(40)
    }

    @Test
    fun `folder name suggestion prefers the most common shared word`() {
        val name = LayoutEngine.folderNameFrom(
            listOf("Work Mail", "Work Calendar", "Personal"),
        )

        assertThat(name).isEqualTo("Work")
    }

    @Test
    fun `all transitions keep invariants`() {
        var layout = LayoutEngine.initialise(LayoutFixtures.apps(30))
        layout = LayoutEngine.moveWithinPage(layout, 0, 0, 10)
        layout = LayoutEngine.moveAcrossPages(layout, 0, 1, 1, 0)
        layout = LayoutEngine.moveToDock(layout, 0, 2, 3)
        layout = LayoutEngine.moveFromDock(layout, 3, 0, 0)
        layout = LayoutEngine.move(
            layout,
            SlotLocation.Page(0, 0),
            SlotLocation.Page(0, 1),
        )

        layout.validate()
        assertThat(LayoutEngine.allApps(layout)).containsNoDuplicates()
    }

    @Test
    fun `twenty-cell bounds accept cell nineteen and reject cell twenty`() {
        val layout = LayoutFixtures.layout(
            pages = listOf(LayoutFixtures.page(0, 0 to ItemRef.App(a))),
        )

        val moved = LayoutEngine.moveWithinPage(layout, 0, 0, 19)
        assertThat((moved.pages.single().cells[19] as ItemRef.App).key).isEqualTo(a)

        val rejected = LayoutEngine.moveWithinPage(moved, 0, 19, 20)
        assertThat(rejected).isEqualTo(moved)
    }
}
