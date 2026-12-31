package dev.klarheit.launcher.layout

import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef

/** One grid page. [cells] is sparse; absent key = empty cell. */
data class HomePage(
    val index: Int,
    val cells: Map<Int, ItemRef> = emptyMap(),
    val pinnedGaps: Set<Int> = emptySet(),
) {
    init {
        require(index >= 0) { "page index must be >= 0" }
        require(cells.keys.all(CellIndex::isGridCell)) { "cell index out of 0..${PAGE_CELLS - 1}: ${cells.keys}" }
        require(pinnedGaps.all(CellIndex::isGridCell)) { "pinned gap out of 0..${PAGE_CELLS - 1}: $pinnedGaps" }
        require(pinnedGaps.none { it in cells }) { "a pinned gap cannot also hold an item" }
    }

    val lastOccupied: Int? get() = cells.keys.maxOrNull()
}

/** The four-slot dock shared by every page. `null` = empty slot. */
data class Dock(val slots: List<ItemRef?> = List(DOCK_SLOTS) { null }) {
    init {
        require(slots.size == DOCK_SLOTS) { "dock must have exactly $DOCK_SLOTS slots" }
    }
}

/** A named folder and its internal 3 × 3 mini-grid pages. */
data class Folder(
    val id: String,
    val name: String,
    val pages: List<Map<Int, AppKey>> = listOf(emptyMap()),
) {
    init {
        require(id.isNotBlank()) { "folder id must not be blank" }
        require(name.isNotBlank()) { "folder name must not be blank" }
        require(name.length <= 40) { "folder name must be at most 40 characters" }
        require(pages.isNotEmpty()) { "a folder has at least one page" }
        pages.forEach { page ->
            require(page.keys.all(CellIndex::isFolderCell)) { "folder cell index out of 0..8" }
            require(page.size <= FOLDER_CELLS) { "a folder page holds at most $FOLDER_CELLS apps" }
        }
        require(apps.distinct().size == apps.size) { "a folder cannot contain the same app twice" }
    }

    /** Apps in row-major order across all mini-grid pages. */
    val apps: List<AppKey>
        get() = pages.flatMap { page -> page.entries.sortedBy { it.key }.map { it.value } }

    val previewApps: List<AppKey> get() = apps.take(FOLDER_CELLS)

    val size: Int get() = apps.size
}

/** Aggregate root of the runtime layout model. */
data class HomeLayout(
    val pages: List<HomePage> = listOf(HomePage(0)),
    val dock: Dock = Dock(),
    val folders: Map<String, Folder> = emptyMap(),
    val revision: Long = 0L,
    /**
     * 008 data-model `HomeLayout.safe`: hidden apps, in the order they were put to the Safe
     * (oldest first). Never referenced from a page, the dock or a folder.
     */
    val safe: List<AppKey> = emptyList(),
) {
    /**
     * Structural invariants I1–I6 and I8 (008). I7 (every key is installed) belongs to
     * reconciliation, not to the pure layout.
     */
    fun validate(): HomeLayout {
        require(pages.isNotEmpty()) { "I4: at least one page is required" }
        pages.forEachIndexed { i, page ->
            require(page.index == i) { "I4: page indices must be contiguous from 0" }
        }

        val slots = pages.flatMap { it.cells.values } + dock.slots.filterNotNull()
        val folderRefs = slots.filterIsInstance<ItemRef.Folder>()
        require(folderRefs.map { it.folderId }.distinct().size == folderRefs.size) {
            "I2: every folder must be referenced exactly once"
        }
        require(folderRefs.all { it.folderId in folders }) {
            "I2: every folder reference must resolve"
        }
        require(folderRefs.map { it.folderId }.toSet() == folders.keys) {
            "I2: every folder must be referenced exactly once"
        }

        val appKeys = slots.filterIsInstance<ItemRef.App>().map { it.key } +
            folders.values.flatMap { it.apps }
        require(appKeys.distinct().size == appKeys.size) {
            "I1: an app may appear in at most one place"
        }
        // 008 I8: the Safe extends I1.
        require(safe.distinct().size == safe.size && safe.none { it in appKeys.toSet() }) {
            "I8: an app may appear in at most one place, Safe included"
        }

        return this
    }

    companion object {
        /** A single empty page is the smallest valid layout. */
        fun empty(): HomeLayout = HomeLayout().validate()
    }
}
