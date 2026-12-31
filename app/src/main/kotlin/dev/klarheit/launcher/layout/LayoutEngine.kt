package dev.klarheit.launcher.layout

import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef
import java.util.UUID

/** Where a slot lives in the runtime layout. */
sealed interface SlotLocation {
    data class Page(val pageIndex: Int, val cell: Int) : SlotLocation

    data class DockSlot(val index: Int) : SlotLocation

    /** 006: [folderPage] is the folder page the app sits on (folders hold 9 apps a page). */
    data class InsideFolder(val folderId: String, val folderPage: Int, val cell: Int) : SlotLocation
}

/**
 * Pure, total layout transitions. Every function returns a new validated
 * [HomeLayout]; no Android or Compose types are used here.
 */
object LayoutEngine {

    fun initialise(
        installed: List<AppKey>,
        preferredDock: List<AppKey?> = List(DOCK_SLOTS) { null },
    ): HomeLayout {
        val distinct = installed.distinct()
        if (distinct.isEmpty()) return HomeLayout.empty()

        val distinctSet = distinct.toSet()
        val dockApps = arrayOfNulls<AppKey>(DOCK_SLOTS)
        val used = HashSet<AppKey>(DOCK_SLOTS)

        for (slot in 0 until DOCK_SLOTS) {
            val candidate = preferredDock.getOrNull(slot)
            if (candidate != null && candidate in distinctSet && used.add(candidate)) {
                dockApps[slot] = candidate
            }
        }

        val fallbackIterator = distinct.iterator()
        for (slot in 0 until DOCK_SLOTS) {
            if (dockApps[slot] != null) continue
            while (fallbackIterator.hasNext()) {
                val candidate = fallbackIterator.next()
                if (used.add(candidate)) {
                    dockApps[slot] = candidate
                    break
                }
            }
        }

        val gridApps = distinct.filterNot { it in used }
        val pages = if (gridApps.isEmpty()) {
            listOf(HomePage(0))
        } else {
            gridApps.chunked(PAGE_CELLS).mapIndexed { pageIndex, apps ->
                HomePage(
                    index = pageIndex,
                    cells = apps.mapIndexed { cell, app -> cell to ItemRef.App(app) }.toMap(),
                )
            }
        }
        val dock = Dock(dockApps.map { it?.let(ItemRef::App) })
        return HomeLayout(pages = pages, dock = dock).validate()
    }

    /**
     * 007 Reset (research R3): the fresh-install layout for [installed], sorted by [order] —
     * no folders, no pinned gaps, the preferred dock — with the revision moved on from
     * [previous]. The first start uses the same path, so both are identical.
     */
    fun reset(
        previous: HomeLayout,
        installed: List<AppKey>,
        preferredDock: List<AppKey?>,
        order: Comparator<AppKey> = AppOrder.byPackage,
    ): HomeLayout = initialise(installed.distinct().sortedWith(order), preferredDock)
        .copy(revision = previous.revision + 1)

    /**
     * 007 FR-007 (research R5): insert [app] before the first grid **app** that sorts after it
     * (folders are passed over), or right after the last grid item. Cells before that point are
     * unchanged; from it on, the new app and every later grid item are packed into consecutive
     * cells, closing empty cells and pinned gaps and spilling onto later pages.
     */
    fun insertSorted(
        layout: HomeLayout,
        app: AppKey,
        order: Comparator<AppKey> = AppOrder.byPackage,
    ): HomeLayout {
        if (contains(layout, app)) return layout
        data class Entry(val page: Int, val cell: Int, val item: ItemRef)

        val entries = layout.pages.flatMapIndexed { pageIndex, page ->
            page.cells.toSortedMap().map { (cell, item) -> Entry(pageIndex, cell, item) }
        }
        val targetIndex = entries.indexOfFirst {
            val item = it.item
            item is ItemRef.App && order.compare(item.key, app) > 0
        }
        val (startPage, startCell) = when {
            targetIndex >= 0 -> entries[targetIndex].page to entries[targetIndex].cell
            entries.isEmpty() -> 0 to 0
            else -> entries.last().let { last ->
                if (last.cell + 1 < PAGE_CELLS) last.page to last.cell + 1 else last.page + 1 to 0
            }
        }
        val moving = listOf<ItemRef>(ItemRef.App(app)) +
            (if (targetIndex >= 0) entries.drop(targetIndex).map { it.item } else emptyList())

        fun before(page: Int, cell: Int) = page < startPage || (page == startPage && cell < startCell)

        val pages = layout.pages.mapIndexed { pageIndex, page ->
            page.copy(
                cells = page.cells.filterKeys { before(pageIndex, it) },
                pinnedGaps = page.pinnedGaps.filterTo(mutableSetOf()) { before(pageIndex, it) },
            )
        }.toMutableList()

        var position = startPage * PAGE_CELLS + startCell
        for (item in moving) {
            val pageIndex = position / PAGE_CELLS
            val cell = position % PAGE_CELLS
            while (pages.size <= pageIndex) pages += HomePage(index = pages.size)
            val page = pages[pageIndex]
            pages[pageIndex] = page.copy(cells = page.cells + (cell to item))
            position++
        }

        return layout.copy(pages = pages)
            .withoutEmptyPages()
            .reindexPages()
            .validate()
            .bump()
    }

    /**
     * 008 data-model "Layout transitions": hide [app]. It leaves its cell, dock slot or folder
     * under the same rules as an uninstall ([removeApp]) and goes last in the Safe. One revision
     * bump. No-op if the app is absent or already in the Safe.
     */
    fun putToSafe(layout: HomeLayout, app: AppKey): HomeLayout {
        if (app in layout.safe || !contains(layout, app)) return layout
        val removed = removeApp(layout, app)
        return removed.copy(safe = removed.safe + app).validate()
    }

    /** 008: [app] leaves the Safe and is inserted at its sorted place ([insertSorted]). */
    fun removeFromSafe(layout: HomeLayout, app: AppKey, order: Comparator<AppKey>): HomeLayout {
        if (app !in layout.safe) return layout
        return insertSorted(layout.copy(safe = layout.safe - app), app, order)
    }

    fun removeApp(layout: HomeLayout, app: AppKey): HomeLayout {
        if (!contains(layout, app)) return layout

        var pages = layout.pages.map { page ->
            val removedCell = page.cells.entries.firstOrNull {
                it.value == ItemRef.App(app)
            }?.key ?: return@map page
            val cells = page.cells.toMutableMap()
            cells.remove(removedCell)

            // Close the vacated cell upward, stopping at the next pinned gap.
            val barrier = page.pinnedGaps.filter { it > removedCell }.minOrNull() ?: PAGE_CELLS
            val shifting = cells.entries
                .filter { it.key in (removedCell + 1) until barrier }
                .sortedBy { it.key }
            shifting.forEach { (cell, item) ->
                cells.remove(cell)
                cells[cell - 1] = item
            }
            page.copy(cells = cells)
        }

        var dock = layout.dock
        if (dock.slots.any { it == ItemRef.App(app) }) {
            dock = dock.copy(slots = dock.slots.map { if (it == ItemRef.App(app)) null else it })
        }

        var folders = layout.folders
        val containingFolder = folders.values.firstOrNull { app in it.apps }
        if (containingFolder != null) {
            val updatedPages = containingFolder.pages
                .map { page -> page.filterValues { it != app } }
                .filter { it.isNotEmpty() }
            val remaining = updatedPages.flatMap { page ->
                page.entries.sortedBy { it.key }.map { it.value }
            }
            // 006 data-model `Folder` rule: kept with >= 1 app, removed only at 0.
            if (remaining.isEmpty()) {
                folders = folders - containingFolder.id
                pages = pages.map { page ->
                    page.copy(cells = page.cells.filterValues { it != ItemRef.Folder(containingFolder.id) })
                }
                dock = dock.copy(
                    slots = dock.slots.map { if (it == ItemRef.Folder(containingFolder.id)) null else it },
                )
            } else {
                folders = folders + (
                    containingFolder.id to containingFolder.copy(pages = packFolderPages(remaining))
                    )
            }
        }

        return layout.copy(pages = pages, dock = dock, folders = folders, safe = layout.safe - app)
            .withoutEmptyPages()
            .reindexPages()
            .validate()
            .bump()
    }

    /** Remove missing apps, then insert installed apps that have no slot at their sorted place. */
    fun reconcile(
        layout: HomeLayout,
        installed: List<AppKey>,
        order: Comparator<AppKey> = AppOrder.byPackage,
    ): HomeLayout {
        val installedSet = installed.toSet()
        val present = allApps(layout)
        var result = layout
        present.filterNot { it in installedSet }.forEach { missing ->
            result = removeApp(result, missing)
        }
        // 007 I4: several new apps are inserted one by one, in sort order.
        installed.distinct().filterNot { contains(result, it) }.sortedWith(order).forEach { added ->
            result = insertSorted(result, added, order)
        }
        return result.validate()
    }

    fun moveWithinPage(
        layout: HomeLayout,
        pageIndex: Int,
        fromCell: Int,
        toCell: Int,
    ): HomeLayout {
        if (fromCell == toCell) return layout
        val page = layout.pages.getOrNull(pageIndex) ?: return layout
        val item = page.cells[fromCell] ?: return layout
        val target = page.cells[toCell]
        if (target != null) return swap(layout, pageIndex, fromCell, toCell)
        if (!CellIndex.isGridCell(toCell)) return layout

        val cells = page.cells - fromCell + (toCell to item)
        val gaps = page.pinnedGaps - toCell + fromCell
        return replacePage(layout, pageIndex, page.copy(cells = cells, pinnedGaps = gaps))
            .validate()
            .bump()
    }

    fun swap(
        layout: HomeLayout,
        pageIndex: Int,
        fromCell: Int,
        toCell: Int,
    ): HomeLayout {
        if (fromCell == toCell) return layout
        val page = layout.pages.getOrNull(pageIndex) ?: return layout
        val from = page.cells[fromCell] ?: return layout
        val to = page.cells[toCell] ?: return layout
        val cells = page.cells.toMutableMap()
        cells[fromCell] = to
        cells[toCell] = from
        return replacePage(
            layout,
            pageIndex,
            page.copy(cells = cells, pinnedGaps = page.pinnedGaps - fromCell - toCell),
        ).validate().bump()
    }

    fun moveAcrossPages(
        layout: HomeLayout,
        fromPageIndex: Int,
        fromCell: Int,
        toPageIndex: Int,
        toCell: Int,
    ): HomeLayout {
        if (fromPageIndex == toPageIndex) return moveWithinPage(layout, fromPageIndex, fromCell, toCell)
        val fromPage = layout.pages.getOrNull(fromPageIndex) ?: return layout
        val toPage = layout.pages.getOrNull(toPageIndex) ?: return layout
        val item = fromPage.cells[fromCell] ?: return layout
        if (!CellIndex.isGridCell(toCell)) return layout

        val target = toPage.cells[toCell]
        var pages = layout.pages.toMutableList()
        if (target == null) {
            pages[fromPageIndex] = fromPage.copy(
                cells = fromPage.cells - fromCell,
                pinnedGaps = fromPage.pinnedGaps + fromCell,
            )
            pages[toPageIndex] = toPage.copy(
                cells = toPage.cells + (toCell to item),
                pinnedGaps = toPage.pinnedGaps - toCell,
            )
        } else {
            pages[fromPageIndex] = fromPage.copy(
                cells = fromPage.cells - fromCell + (fromCell to target),
                pinnedGaps = fromPage.pinnedGaps - fromCell,
            )
            pages[toPageIndex] = toPage.copy(
                cells = toPage.cells - toCell + (toCell to item),
                pinnedGaps = toPage.pinnedGaps - toCell,
            )
        }
        return layout.copy(pages = pages)
            .withoutEmptyPages()
            .reindexPages()
            .validate()
            .bump()
    }

    fun moveToDock(
        layout: HomeLayout,
        pageIndex: Int,
        cell: Int,
        dockIndex: Int,
    ): HomeLayout {
        if (dockIndex !in 0 until DOCK_SLOTS) return layout
        if (isDockFull(layout)) return layout
        val page = layout.pages.getOrNull(pageIndex) ?: return layout
        val item = page.cells[cell] ?: return layout
        val dockItem = layout.dock.slots[dockIndex]

        val slots = layout.dock.slots.toMutableList()
        val cells = page.cells.toMutableMap()
        if (dockItem == null) {
            slots[dockIndex] = item
            cells.remove(cell)
        } else {
            slots[dockIndex] = item
            cells[cell] = dockItem
        }
        val pages = layout.pages.toMutableList()
        pages[pageIndex] = page.copy(cells = cells, pinnedGaps = page.pinnedGaps - cell)
        return layout.copy(pages = pages, dock = Dock(slots))
            .withoutEmptyPages()
            .reindexPages()
            .validate()
            .bump()
    }

    fun moveFromDock(
        layout: HomeLayout,
        dockIndex: Int,
        toPageIndex: Int,
        toCell: Int,
    ): HomeLayout {
        if (dockIndex !in 0 until DOCK_SLOTS) return layout
        if (!CellIndex.isGridCell(toCell)) return layout
        val item = layout.dock.slots[dockIndex] ?: return layout
        val pages = layout.pages.toMutableList()
        if (toPageIndex !in pages.indices) return layout
        val page = pages[toPageIndex]
        val target = page.cells[toCell]

        val slots = layout.dock.slots.toMutableList()
        val cells = page.cells.toMutableMap()
        if (target == null) {
            slots[dockIndex] = null
            cells[toCell] = item
        } else {
            slots[dockIndex] = target
            cells[toCell] = item
        }
        pages[toPageIndex] = page.copy(cells = cells, pinnedGaps = page.pinnedGaps - toCell)
        return layout.copy(pages = pages, dock = Dock(slots)).validate().bump()
    }

    fun createFolder(
        layout: HomeLayout,
        from: SlotLocation,
        to: SlotLocation,
        name: String,
        folderId: String = UUID.randomUUID().toString(),
    ): HomeLayout {
        if (from == to) return layout
        val source = itemAt(layout, from) as? ItemRef.App ?: return layout
        val target = itemAt(layout, to) as? ItemRef.App ?: return layout
        if (source.key == target.key) return layout
        if (containsFolder(layout, folderId)) return layout

        if (to is SlotLocation.InsideFolder) return layout
        var result = layout
        result = if (from is SlotLocation.InsideFolder) {
            takeFromFolder(result, from.folderId, source.key)
        } else {
            setItem(result, from, null, pinGap = from is SlotLocation.Page)
        }
        result = setItem(result, to, ItemRef.Folder(folderId))
        result = result.copy(
            folders = result.folders + (
                folderId to Folder(
                    id = folderId,
                    name = cleanFolderName(name),
                    pages = listOf(mapOf(0 to target.key, 1 to source.key)),
                )
                ),
        )
        return result.withoutEmptyPages().reindexPages().validate().bump()
    }

    fun moveIntoFolder(
        layout: HomeLayout,
        folderId: String,
        from: SlotLocation,
    ): HomeLayout {
        val folder = layout.folders[folderId] ?: return layout
        val app = (itemAt(layout, from) as? ItemRef.App)?.key ?: return layout

        var result = setItem(layout, from, null, pinGap = from is SlotLocation.Page)
        val apps = folder.apps + app
        result = result.copy(
            folders = result.folders + (
                folderId to folder.copy(pages = packFolderPages(apps))
                ),
        )
        return result.withoutEmptyPages().reindexPages().validate().bump()
    }

    fun moveOutOfFolder(
        layout: HomeLayout,
        folderId: String,
        app: AppKey,
        toPageIndex: Int,
        toCell: Int,
    ): HomeLayout {
        val folder = layout.folders[folderId] ?: return layout
        if (app !in folder.apps) return layout
        if (!CellIndex.isGridCell(toCell)) return layout
        val pages = layout.pages.toMutableList()
        if (toPageIndex !in pages.indices) return layout
        val page = pages[toPageIndex]
        if (page.cells[toCell] != null) return layout

        var result = takeFromFolder(layout, folderId, app)

        val updatedPages = result.pages.toMutableList()
        val updatedPage = updatedPages[toPageIndex]
        updatedPages[toPageIndex] = updatedPage.copy(
            cells = updatedPage.cells + (toCell to ItemRef.App(app)),
            pinnedGaps = updatedPage.pinnedGaps - toCell,
        )
        result = result.copy(pages = updatedPages)
        return result.withoutEmptyPages().reindexPages().validate().bump()
    }

    /** 006: InsideFolder → empty dock slot. */
    fun moveFromFolderToDock(
        layout: HomeLayout,
        folderId: String,
        app: AppKey,
        dockIndex: Int,
    ): HomeLayout {
        val folder = layout.folders[folderId] ?: return layout
        if (app !in folder.apps) return layout
        if (dockIndex !in 0 until DOCK_SLOTS) return layout
        if (layout.dock.slots[dockIndex] != null) return layout
        val result = takeFromFolder(layout, folderId, app)
        val slots = result.dock.slots.toMutableList()
        slots[dockIndex] = ItemRef.App(app)
        return result.copy(dock = Dock(slots)).withoutEmptyPages().reindexPages().validate().bump()
    }

    /** 006: InsideFolder → a page cell or dock slot holding another folder; appended there. */
    fun moveBetweenFolders(
        layout: HomeLayout,
        fromFolderId: String,
        app: AppKey,
        toFolderId: String,
    ): HomeLayout {
        if (fromFolderId == toFolderId) return layout
        val from = layout.folders[fromFolderId] ?: return layout
        if (app !in from.apps) return layout
        if (layout.folders[toFolderId] == null) return layout
        var result = takeFromFolder(layout, fromFolderId, app)
        val target = result.folders.getValue(toFolderId)
        result = result.copy(
            folders = result.folders + (toFolderId to target.copy(pages = packFolderPages(target.apps + app))),
        )
        return result.withoutEmptyPages().reindexPages().validate().bump()
    }

    /** 006 FR-006 "Remove from Folder": the app goes to the first free cell, or a new page. */
    fun removeFromFolder(layout: HomeLayout, folderId: String, app: AppKey): HomeLayout {
        val folder = layout.folders[folderId] ?: return layout
        if (app !in folder.apps) return layout
        val result = placeInFirstFreeCell(takeFromFolder(layout, folderId, app), app)
        return result.withoutEmptyPages().reindexPages().validate().bump()
    }

    /** Folder menu "Delete": remove the folder and return its apps to free cells. */
    fun dissolveFolder(layout: HomeLayout, folderId: String): HomeLayout {
        val folder = layout.folders[folderId] ?: return layout
        var result = removeFolderReference(layout, folderId)
            .copy(folders = layout.folders - folderId)
        folder.apps.forEach { app ->
            result = placeInFirstFreeCell(result, app)
        }
        return result.validate().bump()
    }

    fun renameFolder(layout: HomeLayout, folderId: String, rawName: String): HomeLayout {
        val folder = layout.folders[folderId] ?: return layout
        val name = cleanFolderName(rawName)
        if (name == folder.name) return layout
        return layout.copy(folders = layout.folders + (folderId to folder.copy(name = name)))
            .validate()
            .bump()
    }

    fun move(
        layout: HomeLayout,
        from: SlotLocation,
        to: SlotLocation,
        folderName: String = "Folder",
        folderIdProvider: () -> String = { UUID.randomUUID().toString() },
    ): HomeLayout {
        if (from == to) return layout
        val source = itemAt(layout, from) ?: return layout
        val target = itemAt(layout, to)
        if (from is SlotLocation.InsideFolder) {
            return moveFromFolder(layout, from, sourceApp(source), to, target, folderName, folderIdProvider)
        }
        return when {
            target is ItemRef.App && source is ItemRef.App -> createFolder(
                layout = layout,
                from = from,
                to = to,
                name = folderName,
                folderId = folderIdProvider(),
            )

            target is ItemRef.Folder && source is ItemRef.App -> moveIntoFolder(layout, target.folderId, from)

            from is SlotLocation.Page && to is SlotLocation.Page && from.pageIndex == to.pageIndex ->
                moveWithinPage(layout, from.pageIndex, from.cell, to.cell)

            from is SlotLocation.Page && to is SlotLocation.Page ->
                moveAcrossPages(layout, from.pageIndex, from.cell, to.pageIndex, to.cell)

            from is SlotLocation.Page && to is SlotLocation.DockSlot ->
                moveToDock(layout, from.pageIndex, from.cell, to.index)

            from is SlotLocation.DockSlot && to is SlotLocation.Page ->
                moveFromDock(layout, from.index, to.pageIndex, to.cell)

            else -> layout
        }
    }

    /** 006 research §R4.3: every drop of an app dragged out of a folder. */
    private fun moveFromFolder(
        layout: HomeLayout,
        from: SlotLocation.InsideFolder,
        app: AppKey,
        to: SlotLocation,
        target: ItemRef?,
        folderName: String,
        folderIdProvider: () -> String,
    ): HomeLayout = when {
        to is SlotLocation.InsideFolder -> layout
        target == ItemRef.Folder(from.folderId) -> layout
        target is ItemRef.Folder -> moveBetweenFolders(layout, from.folderId, app, target.folderId)
        target is ItemRef.App -> createFolder(layout, from, to, folderName, folderIdProvider())
        to is SlotLocation.Page -> moveOutOfFolder(layout, from.folderId, app, to.pageIndex, to.cell)
        to is SlotLocation.DockSlot -> moveFromFolderToDock(layout, from.folderId, app, to.index)
        else -> layout
    }

    fun contains(layout: HomeLayout, app: AppKey): Boolean = app in allApps(layout)

    fun allApps(layout: HomeLayout): List<AppKey> {
        val onPages = layout.pages.flatMap { page ->
            page.cells.values.mapNotNull { (it as? ItemRef.App)?.key }
        }
        val inDock = layout.dock.slots.filterIsInstance<ItemRef.App>().map { it.key }
        val inFolders = layout.folders.values.flatMap { it.apps }
        return onPages + inDock + inFolders + layout.safe
    }

    fun isDockFull(layout: HomeLayout): Boolean = layout.dock.slots.none { it == null }

    fun folderNameFrom(labels: List<String>): String {
        val words = labels
            .flatMap { it.split(WHITESPACE) }
            .filter { it.length > 1 }
        val shared = words
            .groupingBy { it.lowercase() }
            .eachCount()
            .filterValues { it >= 2 }
            .maxByOrNull { it.value }
            ?.key
        val candidate = shared?.replaceFirstChar { it.uppercase() }
            ?: labels.firstOrNull()
            ?: "Folder"
        return cleanFolderName(candidate)
    }

    fun cleanFolderName(rawName: String): String =
        rawName.trim().take(40).takeIf { it.isNotBlank() } ?: "Folder"

    // ---------------------------------------------------------------------
    // Internal helpers
    // ---------------------------------------------------------------------

    private fun itemAt(layout: HomeLayout, location: SlotLocation): ItemRef? = when (location) {
        is SlotLocation.Page -> layout.pages.getOrNull(location.pageIndex)?.cells?.get(location.cell)
        is SlotLocation.DockSlot -> layout.dock.slots.getOrNull(location.index)
        is SlotLocation.InsideFolder -> layout.folders[location.folderId]
            ?.pages?.getOrNull(location.folderPage)
            ?.get(location.cell)
            ?.let(ItemRef::App)
    }

    private fun setItem(
        layout: HomeLayout,
        location: SlotLocation,
        item: ItemRef?,
        pinGap: Boolean = false,
    ): HomeLayout = when (location) {
        is SlotLocation.Page -> {
            val page = layout.pages.getOrNull(location.pageIndex) ?: return layout
            val cells = page.cells.toMutableMap()
            if (item == null) cells.remove(location.cell) else cells[location.cell] = item
            val gaps = page.pinnedGaps.toMutableSet()
            gaps.remove(location.cell)
            if (pinGap && item == null) gaps += location.cell
            replacePage(layout, location.pageIndex, page.copy(cells = cells, pinnedGaps = gaps))
        }

        is SlotLocation.DockSlot -> {
            if (location.index !in 0 until DOCK_SLOTS) return layout
            val slots = layout.dock.slots.toMutableList()
            slots[location.index] = item
            layout.copy(dock = Dock(slots))
        }

        is SlotLocation.InsideFolder -> layout
    }

    private fun replacePage(layout: HomeLayout, pageIndex: Int, page: HomePage): HomeLayout =
        layout.copy(pages = layout.pages.mapIndexed { index, existing ->
            if (index == pageIndex) page else existing
        })

    private fun HomeLayout.bump(): HomeLayout = copy(revision = revision + 1)

    private fun HomeLayout.withoutEmptyPages(): HomeLayout {
        val kept = pages.filter { it.cells.isNotEmpty() }
        return if (kept.isEmpty()) copy(pages = listOf(HomePage(0))) else copy(pages = kept)
    }

    private fun HomeLayout.reindexPages(): HomeLayout =
        copy(pages = pages.mapIndexed { index, page -> page.copy(index = index) })

    private fun removeFolderReference(layout: HomeLayout, folderId: String): HomeLayout {
        val pages = layout.pages.map { page ->
            page.copy(cells = page.cells.filterValues { it != ItemRef.Folder(folderId) })
        }
        val slots = layout.dock.slots.map { if (it == ItemRef.Folder(folderId)) null else it }
        return layout.copy(pages = pages, dock = Dock(slots))
    }

    private fun placeInFirstFreeCell(layout: HomeLayout, app: AppKey): HomeLayout {
        val pages = layout.pages.toMutableList()
        for (pageIndex in pages.indices) {
            val page = pages[pageIndex]
            for (cell in 0 until PAGE_CELLS) {
                if (cell in page.cells || cell in page.pinnedGaps) continue
                pages[pageIndex] = page.copy(cells = page.cells + (cell to ItemRef.App(app)))
                return layout.copy(pages = pages)
            }
        }
        pages += HomePage(index = pages.size, cells = mapOf(0 to ItemRef.App(app)))
        return layout.copy(pages = pages)
    }

    /**
     * Takes [app] out of its folder under the data-model `Folder` rule: the folder is kept
     * while it holds >= 1 app and removed (with its reference) only at 0. Not validated or bumped.
     */
    private fun takeFromFolder(layout: HomeLayout, folderId: String, app: AppKey): HomeLayout {
        val folder = layout.folders[folderId] ?: return layout
        val remaining = folder.apps.filterNot { it == app }
        return if (remaining.isEmpty()) {
            removeFolderReference(layout, folderId).copy(folders = layout.folders - folderId)
        } else {
            layout.copy(folders = layout.folders + (folderId to folder.copy(pages = packFolderPages(remaining))))
        }
    }

    private fun packFolderPages(apps: List<AppKey>): List<Map<Int, AppKey>> =
        apps.chunked(FOLDER_CELLS).map { chunk ->
            chunk.mapIndexed { index, app -> index to app }.toMap()
        }.ifEmpty { listOf(emptyMap()) }

    private fun containsFolder(layout: HomeLayout, folderId: String): Boolean =
        layout.folders.containsKey(folderId) ||
            layout.pages.any { page -> page.cells.values.any { it == ItemRef.Folder(folderId) } } ||
            layout.dock.slots.any { it == ItemRef.Folder(folderId) }

    private fun sourceApp(item: ItemRef): AppKey = (item as ItemRef.App).key

    private val WHITESPACE = Regex("\\s+")
}
