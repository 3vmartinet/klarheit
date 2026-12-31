package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

/** 008 T033: contract F4 — a folder keeps its apps in the order they were added (F-A1..F-A4). */
class FolderOrderTest {

    private fun key(n: String) = AppKey("com.example.$n", "com.example.$n.Main", 0)

    private val z = key("z")
    private val a = key("a")
    private val m = key("m")
    private val b = key("b")

    private fun layout(vararg cells: Pair<Int, ItemRef>) =
        HomeLayout(pages = listOf(HomePage(0, cells.toMap()))).validate()

    @Test
    fun `createFolder stores the target app, then the dropped app (F-A2)`() {
        val start = layout(0 to ItemRef.App(z), 1 to ItemRef.App(a))
        val result = LayoutEngine.move(start, SlotLocation.Page(0, 1), SlotLocation.Page(0, 0)) { "f" }
        assertThat(result.folders.getValue("f").apps).containsExactly(z, a).inOrder()
    }

    @Test
    fun `moveIntoFolder appends, whatever the name (F-A1)`() {
        val start = layout(0 to ItemRef.App(z), 1 to ItemRef.App(m), 2 to ItemRef.App(a), 3 to ItemRef.App(b))
        var result = LayoutEngine.move(start, SlotLocation.Page(0, 1), SlotLocation.Page(0, 0)) { "f" }
        result = LayoutEngine.moveIntoFolder(result, "f", SlotLocation.Page(0, 2))
        result = LayoutEngine.moveIntoFolder(result, "f", SlotLocation.Page(0, 3))
        assertThat(result.folders.getValue("f").apps).containsExactly(z, m, a, b).inOrder()
    }

    @Test
    fun `removals pack the rest without reordering (F-A3)`() {
        val folder = Folder("f", "F", listOf(mapOf(0 to z, 1 to m, 2 to a, 3 to b)))
        val start = HomeLayout(
            pages = listOf(HomePage(0, mapOf(0 to ItemRef.Folder("f")))),
            folders = mapOf("f" to folder),
        ).validate()
        val result = LayoutEngine.removeFromFolder(start, "f", m)
        assertThat(result.folders.getValue("f").apps).containsExactly(z, a, b).inOrder()
    }

    @Test
    fun `a drop inside the folder does not reorder (F-A4)`() {
        val folder = Folder("f", "F", listOf(mapOf(0 to z, 1 to m, 2 to a)))
        val start = HomeLayout(
            pages = listOf(HomePage(0, mapOf(0 to ItemRef.Folder("f")))),
            folders = mapOf("f" to folder),
        ).validate()
        val result = LayoutEngine.move(start, SlotLocation.InsideFolder("f", 0, 2), SlotLocation.InsideFolder("f", 0, 0))
        assertThat(result.folders.getValue("f").apps).containsExactly(z, m, a).inOrder()
    }

    @Test
    fun `the preview shows the 9 added first (F3)`() {
        val keys = (0 until 12).map { key("app%02d".format(11 - it)) }
        val folder = Folder("f", "F", keys.chunked(9).map { chunk -> chunk.withIndex().associate { it.index to it.value } })
        assertThat(folder.previewApps).isEqualTo(keys.take(9))
    }
}
