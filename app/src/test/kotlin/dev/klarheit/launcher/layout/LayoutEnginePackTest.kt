package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

class LayoutEnginePackTest {

    @Test
    fun `empty install set still yields one page and an empty dock`() {
        val layout = LayoutEngine.initialise(emptyList())

        assertThat(layout.pages).hasSize(1)
        assertThat(layout.pages.single().cells).isEmpty()
        assertThat(layout.dock.slots).containsExactly(null, null, null, null)
    }

    @Test
    fun `twenty-four apps fill four dock slots and twenty grid cells on one page`() {
        val apps = LayoutFixtures.apps(24)
        val layout = LayoutEngine.initialise(apps)

        assertThat(layout.dock.slots.map { (it as ItemRef.App).key })
            .containsExactlyElementsIn(apps.take(4))
            .inOrder()
        assertThat(layout.pages).hasSize(1)
        val cells = layout.pages.single().cells
        assertThat(cells.keys).containsExactlyElementsIn(0 until PAGE_CELLS)
        (0 until PAGE_CELLS).forEach { cell ->
            assertThat((cells[cell] as ItemRef.App).key).isEqualTo(apps[4 + cell])
        }
    }

    @Test
    fun `twenty-fifth app starts page two at cell zero`() {
        val apps = LayoutFixtures.apps(25)
        val layout = LayoutEngine.initialise(apps)

        assertThat(layout.pages).hasSize(2)
        assertThat(layout.pages[0].cells.keys).containsExactlyElementsIn(0 until PAGE_CELLS)
        assertThat(layout.pages[1].cells.keys).containsExactly(0)
        assertThat((layout.pages[1].cells[0] as ItemRef.App).key).isEqualTo(apps[24])
    }

    @Test
    fun `thirty-four apps fill two pages of twenty and ten grid apps plus four dock slots`() {
        val apps = LayoutFixtures.apps(34)
        val layout = LayoutEngine.initialise(apps)

        assertThat(layout.pages).hasSize(2)
        assertThat(layout.pages[0].cells.keys).containsExactlyElementsIn(0 until PAGE_CELLS)
        assertThat(layout.pages[1].cells.keys).containsExactlyElementsIn(0 until 10)
        assertThat((layout.pages[1].cells[0] as ItemRef.App).key).isEqualTo(apps[24])
        assertThat((layout.pages[1].cells[9] as ItemRef.App).key).isEqualTo(apps[33])
        assertThat(layout.dock.slots.filterNotNull()).hasSize(4)
    }

    @Test
    fun `preferred dock apps take ordered dock slots and are excluded from grid pages`() {
        val apps = LayoutFixtures.apps(26)
        val preferred = listOf(apps[10], apps[11], apps[12], apps[13])
        val layout = LayoutEngine.initialise(apps, preferredDock = preferred)

        assertThat(layout.dock.slots.map { (it as ItemRef.App).key })
            .containsExactlyElementsIn(preferred)
            .inOrder()
        val gridKeys = layout.pages.flatMap { page ->
            page.cells.entries.sortedBy { it.key }.map { (it.value as ItemRef.App).key }
        }
        assertThat(gridKeys).containsExactlyElementsIn(apps.filterNot { it in preferred }).inOrder()
        assertThat(layout.pages).hasSize(2)
        assertThat(layout.pages[0].cells).hasSize(PAGE_CELLS)
        assertThat(layout.pages[1].cells).hasSize(2)
    }

    @Test
    fun `missing, unknown or duplicate preferred dock entries fall back cleanly`() {
        val apps = LayoutFixtures.apps(8)
        val uninstalled = LayoutFixtures.app(99)
        val preferred = listOf(apps[5], uninstalled, apps[5], null)
        val layout = LayoutEngine.initialise(apps, preferredDock = preferred)

        assertThat(layout.dock.slots.map { (it as ItemRef.App).key })
            .containsExactly(apps[5], apps[0], apps[1], apps[2])
            .inOrder()
        val gridKeys = layout.pages.single().cells.entries
            .sortedBy { it.key }
            .map { (it.value as ItemRef.App).key }
        assertThat(gridKeys).containsExactly(apps[3], apps[4], apps[6], apps[7]).inOrder()
    }

    @Test
    fun `duplicate install entries do not duplicate layout entries`() {
        val apps = LayoutFixtures.apps(3)
        val layout = LayoutEngine.initialise(apps + apps)

        assertThat(LayoutEngine.allApps(layout)).containsExactlyElementsIn(apps)
    }

    @Test
    fun `page indices stay contiguous from zero`() {
        val layout = LayoutEngine.initialise(LayoutFixtures.apps(80))

        assertThat(layout.pages.map { it.index }).isEqualTo((0 until layout.pages.size).toList())
    }
}
