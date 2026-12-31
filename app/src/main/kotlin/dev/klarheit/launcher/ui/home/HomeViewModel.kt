package dev.klarheit.launcher.ui.home

import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import dev.klarheit.launcher.platform.MotionSettings
import dev.klarheit.launcher.ui.components.placeholderColor
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutLoad
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.SettingsRepository
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.layout.AppOrder
import dev.klarheit.launcher.layout.DOCK_SLOTS
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.DockAppResolver
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.platform.SafeAuth
import java.util.Locale
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlin.math.max

sealed interface HomeEvent {
    data class ShowSnackbar(val message: String) : HomeEvent
}

/**
 * The single owner of home-screen state. Layout transitions are pure engine
 * calls; this class only sequences reconciliation, persistence and events.
 */
class HomeViewModel(
    private val layoutRepository: LayoutRepository,
    private val installedAppsRepository: InstalledAppsRepository,
    private val appLauncher: AppLauncher,
    private val savedStateHandle: SavedStateHandle,
    private val dockAppResolver: DockAppResolver? = null,
    /** 005: optional so direct constructions (tests) default to Black, not persisted. */
    private val settingsRepository: SettingsRepository? = null,
    /** 006 (contract R4): "animations on" by default; production passes the system settings. */
    private val motionSettings: MotionSettings = MotionSettings { false },
    /** 006: the clock for launch records (research §R2 30-minute rule). */
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _events = Channel<HomeEvent>(Channel.BUFFERED)
    val events: Flow<HomeEvent> = _events.receiveAsFlow()

    private var layout: HomeLayout = HomeLayout.empty()
    private var appsByKey: Map<AppKey, InstalledApp> = emptyMap()
    private var appsLoaded = false
    private var missingDocument = false
    private var layoutKnown = false

    /** 006 T031 (research §R6): a v1 document was read; save it back once as v2. */
    private var resaveMigrated = false
    private var openFolderId: String? = savedStateHandle[OPEN_FOLDER_KEY]
    private var openFolderPage: Int = savedStateHandle[OPEN_FOLDER_PAGE_KEY] ?: 0
    private var returnAnimation: ReturnAnimation = ReturnAnimation.None

    /** 006 (data-model `LaunchRecord`): the last app this launcher opened, until it returns. */
    @VisibleForTesting
    internal var pendingLaunch: LaunchRecord? = null
        private set
    private var editMode = false
    private var drag: DragState? = null
    private var isDefaultLauncher = false
    private var currentPage: Int = savedStateHandle[PAGE_KEY] ?: 0
    private val lastLaunchUptime = mutableMapOf<AppKey, Long>()
    private var background: HomeBackground = HomeBackground.DEFAULT

    /** 011 research R1/R5: unknown (null) until the first DataStore emission; Original without a store. */
    private var iconBackground: IconBackground? =
        if (settingsRepository == null) IconBackground.DEFAULT else null

    /** 007: false while the stored layout is a newer version (read-only). */
    private var canReset = true
    private var hasPreReset = false
    private var resetStartedAtNanos: Long? = null

    /** 008 data-model "State transitions: the Safe". */
    private var safeOpen = false
    /** 010 R1: the unlock succeeded; `safeOpen && !safeRevealed` is the pre-opened `Locked` panel. */
    private var safeRevealed = false
    private var safeUnlocking = false
    private var safePutStartedAtNanos: Long? = null

    init {
        observeLayout()
        observeInstalledApps()
        observeBackground()
        observeIconBackground()
        observePreReset()
    }

    private fun observePreReset() {
        viewModelScope.launch {
            layoutRepository.hasPreReset.collect { present ->
                if (present != hasPreReset) {
                    hasPreReset = present
                    publish()
                }
            }
        }
    }

    private fun observeBackground() {
        val repository = settingsRepository ?: return
        viewModelScope.launch {
            repository.background.collect { stored ->
                if (stored != background) {
                    background = stored
                    publish()
                }
            }
        }
    }

    private fun observeIconBackground() {
        val repository = settingsRepository ?: return
        viewModelScope.launch {
            repository.iconBackground.collect { stored ->
                if (iconBackground == null) AppDiagnostics.log("ICONBG011 loaded=$stored")
                if (stored != iconBackground) {
                    iconBackground = stored
                    publish()
                }
            }
        }
    }

    /**
     * 011 research R1: apply in memory first (next frame), then persist. A failed write keeps
     * the in-memory choice for the session. Reset and Undo Reset never touch it.
     */
    fun onIconBackgroundChosen(choice: IconBackground) {
        if (choice != iconBackground) {
            iconBackground = choice
            publish()
        }
        val repository = settingsRepository ?: return
        viewModelScope.launch {
            runCatching { repository.setIconBackground(choice) }
                .onFailure { AppDiagnostics.log("Icon background write failed: ${it.message}") }
        }
    }

    /**
     * 005 E3 / data-model.md §1: apply in memory first (next frame), then persist.
     * A failed write keeps the in-memory choice for the session.
     */
    fun onBackgroundChosen(choice: HomeBackground) {
        if (choice != background) {
            background = choice
            publish()
        }
        val repository = settingsRepository ?: return
        viewModelScope.launch {
            runCatching { repository.setBackground(choice) }
                .onFailure { AppDiagnostics.log("Background write failed: ${it.message}") }
        }
    }

    // ------------------------------------------------------------------
    // Observation and reconciliation
    // ------------------------------------------------------------------

    private fun observeLayout() {
        viewModelScope.launch {
            layoutRepository.load.collect { load ->
                when (load) {
                    LayoutLoad.Loading -> Unit
                    LayoutLoad.Missing -> {
                        missingDocument = true
                        canReset = true
                        reconcileIfPossible()
                    }

                    is LayoutLoad.Ready -> {
                        missingDocument = false
                        canReset = !load.stored.readOnly
                        if (!layoutKnown) {
                            layoutKnown = true
                            layout = load.stored.layout
                            resaveMigrated = load.stored.migrated
                        }
                        reconcileIfPossible()
                    }
                }
            }
        }
    }

    private fun observeInstalledApps() {
        viewModelScope.launch {
            installedAppsRepository.state.collect { installed ->
                if (installed.hasLoaded) {
                    appsLoaded = true
                    appsByKey = installed.apps.associateBy { it.key }
                    reconcileIfPossible()
                } else {
                    publish()
                }
            }
        }
    }

    private fun reconcileIfPossible() {
        if (!appsLoaded) {
            publish()
            return
        }
        // 007 FR-008: until the store says "Ready" or "Missing", the empty in-memory layout is
        // not the person's; reconciling it would append apps in label order with no dock.
        if (!layoutKnown && !missingDocument) {
            publish()
            return
        }
        val installedKeys = appsByKey.keys.toList()
        if (missingDocument && !layoutKnown) {
            layoutKnown = true
            // 007 US3 (research R7): the fresh layout is the Reset layout.
            layout = LayoutEngine.reset(layout, installedKeys, preferredDock(installedKeys), nameOrder())
            persist(userInitiated = false)
        } else {
            val reconciled = LayoutEngine.reconcile(layout, installedKeys, nameOrder())
            if (reconciled != layout || resaveMigrated) {
                layout = reconciled
                resaveMigrated = false
                persist(userInitiated = false)
            }
        }
        publish()
    }

    // ------------------------------------------------------------------
    // Public actions
    // ------------------------------------------------------------------

    fun onRoleChecked(isDefault: Boolean) {
        if (isDefaultLauncher == isDefault) return
        isDefaultLauncher = isDefault
        publish()
    }

    fun onPageChanged(page: Int) {
        val bounded = page.coerceIn(0, max(1, layout.pages.size) - 1)
        if (bounded == currentPage) return
        currentPage = bounded
        savedStateHandle[PAGE_KEY] = bounded
        publish()
    }

    fun onOpenFolder(folderId: String) {
        if (folderId !in layout.folders) return
        setOpenFolder(folderId, 0)
        publish()
    }

    fun onCloseFolder() {
        if (openFolderId == null) return
        setOpenFolder(null, 0)
        publish()
    }

    /** 006 FR-011c: the folder page shown, kept so a return can shrink into it. */
    fun onFolderPageChanged(page: Int) {
        if (openFolderId == null || page == openFolderPage) return
        setOpenFolder(openFolderId, page)
        publish()
    }

    /** 006 research §R3: the open folder and its page survive launches and process death. */
    private fun setOpenFolder(folderId: String?, page: Int) {
        openFolderId = folderId
        openFolderPage = if (folderId == null) 0 else page
        savedStateHandle[OPEN_FOLDER_KEY] = folderId
        savedStateHandle[OPEN_FOLDER_PAGE_KEY] = openFolderPage
    }

    fun onEditModeChanged(enabled: Boolean) {
        if (editMode == enabled) return
        editMode = enabled
        if (enabled) drag = null
        publish()
    }

    /**
     * 005 contract T3/T5/T7: launch synchronously on the tap, never in edit mode,
     * and ignore a repeat of the same app within [RELAUNCH_GUARD_MS] of its last
     * successful launch. Ignored requests do not arm the guard.
     */
    fun onAppTap(
        app: InstalledApp,
        source: LaunchSource?,
        tappedAtUptimeMs: Long,
        origin: LaunchOrigin? = null,
        iconColor: Int? = null,
    ) {
        if (!isDefaultLauncher) return
        if (editMode) return
        val lastLaunch = lastLaunchUptime[app.key]
        if (lastLaunch != null && tappedAtUptimeMs - lastLaunch in 0 until RELAUNCH_GUARD_MS) return
        if (app.isSuspended) {
            snackbar("${app.label} is unavailable in its profile")
            return
        }
        if (!app.isEnabled) {
            snackbar("${app.label} is disabled")
            return
        }
        when (val result = appLauncher.launch(app, source)) {
            LaunchResult.Success -> {
                lastLaunchUptime[app.key] = tappedAtUptimeMs
                pendingLaunch = origin?.let { recordLaunch(app, source, it, iconColor) }
                // 008 FR-014a: launching an app from the Safe closes it at once.
                if (origin == LaunchOrigin.InSafe && safeOpen && safeRevealed) {
                    safeOpen = false
                    safeRevealed = false
                    publish()
                }
            }
            is LaunchResult.Failure -> snackbar("Can't open ${app.label}")
        }
    }

    private fun recordLaunch(
        app: InstalledApp,
        source: LaunchSource?,
        origin: LaunchOrigin,
        iconColor: Int?,
    ): LaunchRecord {
        val bounds = source?.boundsInView
        return LaunchRecord(
            app = app.key,
            origin = origin,
            iconBoundsInWindow = if (bounds == null) {
                IntRect.Zero
            } else {
                IntRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
            },
            iconColor = iconColor ?: placeholderColor(app.key.packageName).toArgb(),
            launchedAtElapsedMs = elapsedRealtime(),
            // The decor view, so it matches what MainActivity passes to onLauncherVisible.
            windowSizePx = source?.view?.rootView?.let { IntSize(it.width, it.height) } ?: IntSize.Zero,
        )
    }

    /**
     * 006 research §R2: the launcher window has focus again. Consumes the launch
     * record exactly once and decides the return bounce (008; none when animations are off).
     */
    fun onLauncherVisible(windowSizePx: IntSize) {
        val record = pendingLaunch ?: return
        pendingLaunch = null
        if (motionSettings.animationsOff()) return
        returnAnimation = decideReturn(
            record = record,
            layout = layout,
            currentPage = currentPage,
            openFolderId = openFolderId,
            openFolderPage = openFolderPage,
            windowSizePx = windowSizePx,
            nowElapsedMs = elapsedRealtime(),
        )
        // Grepped by scripts/record-launches.sh (debug builds only).
        AppDiagnostics.log("return: ${returnAnimation::class.simpleName} origin=${record.origin}")
        publish()
    }

    /** 006: a rotation or similar while the app was in front; the stored bounds are void. */
    fun onConfigurationChanged() {
        pendingLaunch = pendingLaunch?.copy(boundsStale = true)
    }

    /** 008 contract R4: the return bounce has finished. */
    fun onReturnAnimationFinished() {
        if (returnAnimation == ReturnAnimation.None) return
        returnAnimation = ReturnAnimation.None
        publish()
    }

    fun onAppInfo(app: InstalledApp) {
        when (val result = appLauncher.openAppInfo(app)) {
            LaunchResult.Success -> Unit
            is LaunchResult.Failure -> snackbar("Can't open app info for ${app.label}")
        }
    }

    fun onUninstall(app: InstalledApp) {
        when (val result = appLauncher.requestUninstall(app)) {
            LaunchResult.Success -> Unit
            is LaunchResult.Failure -> snackbar("Can't uninstall ${app.label}")
        }
    }

    // ------------------------------------------------------------------
    // 007 Reset and Undo Reset
    // ------------------------------------------------------------------

    private fun resetBlocked(): Boolean =
        !layoutKnown || !appsLoaded || !canReset || drag != null || openFolderId != null

    /** 007 FR-005: the confirmed Reset. Same layout as a fresh home screen. */
    fun onReset() {
        if (resetBlocked()) return
        // 008: Reset empties the Safe; a revealed Safe closes first. 010 S15: a locked one stays
        // locked, so the running prompt's result resolves it (no stale prompt is left behind).
        if (safeRevealed) {
            safeOpen = false
            safeRevealed = false
        }
        val started = System.nanoTime()
        val previous = layout
        val installedKeys = appsByKey.keys.toList()
        val reset = LayoutEngine.reset(previous, installedKeys, preferredDock(installedKeys), nameOrder())
        layout = reset
        currentPage = 0
        savedStateHandle[PAGE_KEY] = 0
        resetStartedAtNanos = started
        publish()
        viewModelScope.launch {
            layoutRepository.unlockWrites()
            runCatching { layoutRepository.resetTo(previous, reset) }
                .onFailure { snackbar("Couldn't save the home screen") }
        }
    }

    /** 007 FR-011: restore the home screen from before the last Reset. */
    fun onUndoReset() {
        if (resetBlocked() || !(hasPreReset && canReset)) return
        viewModelScope.launch {
            val restored = runCatching { layoutRepository.readPreReset() }.getOrNull() ?: return@launch
            val previous = layout
            val reconciled = LayoutEngine.reconcile(restored, appsByKey.keys.toList(), nameOrder())
                .copy(revision = previous.revision + 1)
            layout = reconciled
            publish()
            layoutRepository.unlockWrites()
            val written = runCatching { layoutRepository.undoTo(reconciled) }
                .onFailure { snackbar("Couldn't save the home screen") }
                .getOrDefault(false)
            if (!written && layout == reconciled) {
                layout = previous
                publish()
            }
        }
    }

    /** 007 SC-005: the reset frame has been logged. */
    fun onResetFrameLogged() {
        if (resetStartedAtNanos == null) return
        resetStartedAtNanos = null
        publish()
    }

    // ------------------------------------------------------------------
    // 008 The Safe
    // ------------------------------------------------------------------

    /**
     * 008 FR-013 / research R2: a triple tap on empty space. The view model never runs the
     * prompt: it only marks the unlock as in progress, and `SafeUnlockDriver` (owned by the
     * activity) shows it and reports through [onSafeAuthResult].
     */
    fun onSafeRequested() {
        if (resetBlocked() || editMode || safeOpen || safeUnlocking) return
        // 010 S1 (research R1): one publish pre-opens the locked panel and starts the unlock.
        safeOpen = true
        safeRevealed = false
        safeUnlocking = true
        publish()
    }

    /** 008 research R2: the unlock finished. Ignored unless an unlock is in progress (010 S12). */
    fun onSafeAuthResult(result: SafeAuth) {
        if (!safeUnlocking) return
        safeUnlocking = false
        // 010 S4/S5: Granted/NoLock reveal in the same panel; Denied closes it.
        safeRevealed = result != SafeAuth.Denied
        safeOpen = safeRevealed
        AppDiagnostics.log("SAFE auth=$result open=$safeOpen")
        publish()
    }

    /** 008 FR-014a: the Safe panel was closed. 010 S6: a locked panel only closes on the result. */
    fun onCloseSafe() {
        if (!safeOpen || !safeRevealed) return
        safeOpen = false
        safeRevealed = false
        publish()
    }

    /**
     * 008 FR-014a: home left the foreground (`ON_STOP`) or the screen went off. A revealed Safe
     * closes; a locked (pre-opened) one with its unlock in progress is left alone, because on
     * API 29 the credential screen itself stops the launcher (008 R2, 010 S7).
     */
    fun onHomeHidden() {
        onCloseSafe()
    }

    /** 008 FR-012: hide [app] in the Safe; a user-initiated save (FR-019). */
    fun onPutToSafe(app: InstalledApp) {
        val hidden = LayoutEngine.putToSafe(layout, app.key)
        if (hidden == layout) return
        safePutStartedAtNanos = System.nanoTime()
        applyUserLayout(hidden)
    }

    /** 008 FR-015: take [app] out of the Safe, inserted at its name-ordered place. */
    fun onRemoveFromSafe(app: InstalledApp) {
        val restored = LayoutEngine.removeFromSafe(layout, app.key, nameOrder())
        if (restored != layout) applyUserLayout(restored)
    }

    /** 008 SC-005: the first frame without the hidden app has been logged. */
    fun onSafePutFrameLogged() {
        if (safePutStartedAtNanos == null) return
        safePutStartedAtNanos = null
        publish()
    }

    /** 008 FR-004 (research R6): vendor apps by package, the others by label in the phone's locale. */
    private fun nameOrder(): Comparator<AppKey> =
        AppOrder.comparator({ appsByKey[it]?.label }, Locale.getDefault())

    /** 007 O3: the dock resolver sees the apps in vendor-first order, never in label order. */
    private fun preferredDock(installedKeys: List<AppKey>): List<AppKey?> =
        dockAppResolver?.resolvePreferredDock(installedKeys.sortedWith(AppOrder.byPackage))
            ?: List(DOCK_SLOTS) { null }

    fun onMove(from: SlotLocation, to: SlotLocation) {
        if (from == to) return
        val moved = LayoutEngine.move(
            layout = layout,
            from = from,
            to = to,
            folderName = suggestedFolderName(from, to),
        )
        if (moved != layout) applyUserLayout(moved)
    }

    /** Where an app currently sits; the accessible move dialog starts from here. */
    fun locationOf(app: AppKey): SlotLocation? {
        layout.pages.forEachIndexed { pageIndex, page ->
            for ((cell, item) in page.cells) {
                if (item == ItemRef.App(app)) return SlotLocation.Page(pageIndex, cell)
            }
        }
        layout.dock.slots.forEachIndexed { index, item ->
            if (item == ItemRef.App(app)) return SlotLocation.DockSlot(index)
        }
        // 006 T012: "Move icon" also works for an app inside a folder.
        layout.folders.values.forEach { folder ->
            folder.pages.forEachIndexed { folderPage, cells ->
                for ((cell, key) in cells) {
                    if (key == app) return SlotLocation.InsideFolder(folder.id, folderPage, cell)
                }
            }
        }
        return null
    }

    fun onRenameFolder(folderId: String, name: String) {
        val renamed = LayoutEngine.renameFolder(layout, folderId, name)
        if (renamed != layout) applyUserLayout(renamed)
    }

    fun onDissolveFolder(folderId: String) {
        val dissolved = LayoutEngine.dissolveFolder(layout, folderId)
        if (dissolved != layout) {
            if (openFolderId == folderId) openFolderId = null
            applyUserLayout(dissolved)
        }
    }

    fun onMoveOutOfFolder(folderId: String, app: AppKey, page: Int, cell: Int) {
        val moved = LayoutEngine.moveOutOfFolder(layout, folderId, app, page, cell)
        if (moved != layout) applyUserLayout(moved)
    }

    fun onDragStart(item: ItemRef, source: SlotLocation, pointer: Offset) {
        drag = DragState(item = item, source = source, pointer = pointer)
        publish()
    }

    fun onDragUpdate(
        pointer: Offset,
        hoveredPage: Int? = null,
        hoveredCell: Int? = null,
        hoveredDockSlot: Int? = null,
        isOverDock: Boolean = false,
    ) {
        val current = drag ?: return
        // 006 F3: no drop target while a folder-source drag is still inside the panel.
        val inside = current.source is SlotLocation.InsideFolder && !current.leftFolder
        drag = current.copy(
            pointer = pointer,
            hoveredPage = hoveredPage,
            hoveredCell = if (inside) null else hoveredCell,
            hoveredDockSlot = if (inside) null else hoveredDockSlot,
            isOverDock = !inside && isOverDock,
        )
        publish()
    }

    fun onDragEnd(target: SlotLocation?) {
        val current = drag ?: return
        drag = null
        val fromFolder = current.source is SlotLocation.InsideFolder
        // 006 F3: no drop target until a folder-source drag has left the panel.
        val effectiveTarget = if (fromFolder && !current.leftFolder) null else target
        if (effectiveTarget != null) {
            val target = effectiveTarget
            val moved = LayoutEngine.move(
                layout = layout,
                from = current.source,
                to = target,
                folderName = suggestedFolderName(current.source, target),
            )
            if (moved != layout) {
                // 006 F4: the folder closes only after an app really left it.
                if (fromFolder) setOpenFolder(null, 0)
                applyUserLayout(moved)
                return
            }
            if (target is SlotLocation.DockSlot && LayoutEngine.isDockFull(layout)) {
                snackbar("The dock is full")
            }
        }
        publish()
    }

    /** 006 F2: the pointer left the open folder's panel during a folder-source drag. */
    fun onFolderDragExit() {
        val current = drag ?: return
        if (current.source !is SlotLocation.InsideFolder || current.leftFolder) return
        drag = current.copy(leftFolder = true)
        publish()
    }

    /** 006 F6 "Remove from Folder": the app goes to the first free home cell. */
    fun onRemoveFromFolder(folderId: String, app: AppKey) {
        val moved = LayoutEngine.removeFromFolder(layout, folderId, app)
        if (moved != layout) applyUserLayout(moved)
    }

    fun onDragCancel() {
        if (drag == null) return
        drag = null
        publish()
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private fun applyUserLayout(newLayout: HomeLayout) {
        layout = newLayout
        publish()
        persist(userInitiated = true)
    }

    private fun persist(userInitiated: Boolean) {
        val snapshot = layout
        viewModelScope.launch {
            if (userInitiated) layoutRepository.unlockWrites()
            runCatching { layoutRepository.save(snapshot, userInitiated) }
                .onFailure { snackbar("Couldn't save the home screen") }
        }
    }

    private fun publish() {
        val pageCount = max(1, layout.pages.size)
        // 006 T019: before the stored layout is known, the empty initial layout would
        // wipe the page and open folder restored from SavedStateHandle.
        if (layoutKnown) {
            currentPage = currentPage.coerceIn(0, pageCount - 1)
            if (openFolderId != null && openFolderId !in layout.folders) {
                setOpenFolder(null, 0)
            }
        }
        _state.value = HomeUiState(
            layout = layout,
            apps = appsByKey,
            currentPage = currentPage,
            openFolderId = openFolderId.takeIf { layoutKnown },
            openFolderPage = openFolderPage,
            editMode = editMode,
            drag = drag,
            pageCount = pageCount,
            isDefaultLauncher = isDefaultLauncher,
            background = background,
            iconBackground = iconBackground,
            returnAnimation = returnAnimation,
            canReset = canReset,
            canUndoReset = hasPreReset && canReset,
            resetStartedAtNanos = resetStartedAtNanos,
            // 010 data-model invariants: revealed implies open; locked implies an unlock.
            safeOpen = safeOpen && layoutKnown,
            safeRevealed = safeRevealed && safeOpen && layoutKnown,
            safeUnlocking = safeUnlocking,
            safePutStartedAtNanos = safePutStartedAtNanos,
        )
    }

    private fun suggestedFolderName(from: SlotLocation, to: SlotLocation): String {
        val keys = listOfNotNull(
            (itemAt(from) as? ItemRef.App)?.key,
            (itemAt(to) as? ItemRef.App)?.key,
        )
        return LayoutEngine.folderNameFrom(keys.mapNotNull { appsByKey[it]?.label })
    }

    private fun itemAt(location: SlotLocation): ItemRef? = when (location) {
        is SlotLocation.Page ->
            layout.pages.getOrNull(location.pageIndex)?.cells?.get(location.cell)

        is SlotLocation.DockSlot -> layout.dock.slots.getOrNull(location.index)
        is SlotLocation.InsideFolder -> layout.folders[location.folderId]
            ?.pages?.getOrNull(location.folderPage)
            ?.get(location.cell)
            ?.let(ItemRef::App)
    }

    private fun snackbar(message: String) {
        viewModelScope.launch { _events.send(HomeEvent.ShowSnackbar(message)) }
    }

    companion object {
        private const val PAGE_KEY = "home_page"
        private const val OPEN_FOLDER_KEY = "open_folder"
        private const val OPEN_FOLDER_PAGE_KEY = "open_folder_page"
        const val RELAUNCH_GUARD_MS = 500L

        fun factory(
            layoutRepository: LayoutRepository,
            installedAppsRepository: InstalledAppsRepository,
            appLauncher: AppLauncher,
            dockAppResolver: DockAppResolver? = null,
            settingsRepository: SettingsRepository? = null,
            motionSettings: MotionSettings = MotionSettings { false },
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    layoutRepository = layoutRepository,
                    installedAppsRepository = installedAppsRepository,
                    appLauncher = appLauncher,
                    savedStateHandle = createSavedStateHandle(),
                    dockAppResolver = dockAppResolver,
                    settingsRepository = settingsRepository,
                    motionSettings = motionSettings,
                )
            }
        }
    }
}
