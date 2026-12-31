package dev.klarheit.launcher

import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.Folder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.layout.PAGE_CELLS
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef

/** Builders shared by the JVM layout, snapshot and reconciliation tests. */
object LayoutFixtures {

    fun app(index: Int, userSerial: Long = 0): AppKey {
        require(index >= 0)
        val packageName = "com.example.app$index"
        return AppKey(
            packageName = packageName,
            className = "$packageName.MainActivity",
            userSerial = userSerial,
        )
    }

    fun apps(count: Int): List<AppKey> = (0 until count).map(::app)

    fun appRef(index: Int): ItemRef.App = ItemRef.App(app(index))

    fun page(
        index: Int = 0,
        vararg cells: Pair<Int, ItemRef>,
        gaps: Set<Int> = emptySet(),
    ): HomePage = HomePage(
        index = index,
        cells = cells.toMap(),
        pinnedGaps = gaps,
    )

    fun dock(vararg slots: ItemRef?): Dock = Dock(
        List(4) { index -> slots.getOrNull(index) },
    )

    fun layout(
        pages: List<HomePage>,
        dock: Dock = dock(),
        folders: Map<String, Folder> = emptyMap(),
    ): HomeLayout = HomeLayout(pages = pages, dock = dock, folders = folders).validate()

    fun folder(
        id: String,
        name: String = "Folder",
        apps: List<AppKey>,
    ): Folder = Folder(
        id = id,
        name = name,
        pages = apps.chunked(9).map { chunk ->
            chunk.mapIndexed { index, app -> index to app }.toMap()
        }.ifEmpty { listOf(emptyMap()) },
    )

    fun fullPage(index: Int = 0, offset: Int = 0): HomePage = HomePage(
        index = index,
        cells = (0 until PAGE_CELLS).associateWith { cell ->
            ItemRef.App(app(offset + cell))
        },
    )
}
