package dev.klarheit.launcher.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.layout.AppOrder
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.layout.LayoutMigration
import dev.klarheit.launcher.layout.LayoutSnapshot
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.DockAppResolver
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** 007 T007 / T019: Reset, Undo Reset and the fresh layout in the view model. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class HomeViewModelResetTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    /** Fail fast instead of hanging the suite (watchdog rule). */
    @get:Rule
    val timeout: org.junit.rules.Timeout = org.junit.rules.Timeout.builder()
        .withTimeout(30, java.util.concurrent.TimeUnit.SECONDS).withLookingForStuckThread(true).build()

    private val dispatcher = UnconfinedTestDispatcher()
    private val jobs = mutableListOf<Job>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    /** View models are cleared after each test, so none keeps collecting a closed store. */
    private val viewModelStore = androidx.lifecycle.ViewModelStore()

    @After
    fun tearDown() = runBlocking {
        viewModelStore.clear()
        jobs.forEach { it.cancelAndJoin() }
        Dispatchers.resetMain()
    }

    private fun create(make: () -> HomeViewModel): HomeViewModel {
        val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = make() as T
        }
        return androidx.lifecycle.ViewModelProvider(viewModelStore, factory)
            .get("vm-${System.nanoTime()}", HomeViewModel::class.java)
    }

    private fun newStore(): DataStore<Preferences> {
        val job = Job()
        jobs += job
        val file = File(tempFolder.root, "layout-${System.nanoTime()}.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
    }

    private val layoutKey = stringPreferencesKey("layout_snapshot")

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)

    private fun app(pkg: String, label: String = pkg.substringAfterLast('.')) =
        InstalledApp(key(pkg), label)

    /** Vendor and other packages; the arranged layout below uses all of them. */
    private val baseApps = listOf(
        app("com.google.android.calendar"),
        app("com.google.android.GoogleCamera"),
        app("com.android.settings"),
        app("com.brave.browser"),
        app("com.tpcstld.twozerogame"),
        app("org.example.notes"),
        app("com.example.phone"),
        app("com.example.sms"),
    )

    private class FakeSource(initial: List<InstalledApp>) : InstalledAppsSource {
        @Volatile
        var apps: List<InstalledApp> = initial
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        override suspend fun installedApps(): List<InstalledApp> = apps
        override fun changes(): Flow<Unit> = changes
    }

    private class NoLauncher : AppLauncher {
        override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult = LaunchResult.Success
        override fun openAppInfo(app: InstalledApp): LaunchResult = LaunchResult.Success
        override fun requestUninstall(app: InstalledApp): LaunchResult = LaunchResult.Success
    }

    /**
     * Fills all four dock slots with non-vendor apps, so the vendor block stays on the grid.
     * Slot 0 is the first `com.example.*` key in the order it is given, so label order would show.
     */
    private inner class FirstExampleResolver : DockAppResolver(ApplicationProvider.getApplicationContext()) {
        override fun resolvePreferredDock(installed: List<AppKey>): List<AppKey?> {
            val examples = installed.filter { it.packageName.startsWith("com.example.") }
            val fixed = installed.filter {
                it.packageName == "org.example.notes" || it.packageName == "com.tpcstld.twozerogame"
            }
            return (examples.take(2) + fixed).take(4).let { it + List(4 - it.size) { null } }
        }
    }

    private suspend fun await(label: String, condition: () -> Boolean) {
        withTimeout(10_000) { while (!condition()) delay(20) }
        assertThat(label).isNotEmpty()
    }

    private fun arranged(apps: List<InstalledApp>): HomeLayout {
        val keys = apps.map { it.key }
        return HomeLayout(
            pages = listOf(
                dev.klarheit.launcher.layout.HomePage(
                    0,
                    cells = mapOf(
                        0 to ItemRef.App(keys[4]),
                        1 to ItemRef.Folder("f1"),
                        2 to ItemRef.App(keys[0]),
                        4 to ItemRef.App(keys[5]),
                        5 to ItemRef.App(keys[1]),
                    ),
                    pinnedGaps = setOf(3),
                ),
            ),
            dock = dev.klarheit.launcher.layout.Dock(
                listOf(ItemRef.App(keys[3]), ItemRef.App(keys[6]), null, ItemRef.App(keys[7])),
            ),
            folders = mapOf(
                "f1" to dev.klarheit.launcher.layout.Folder("f1", "Tools", listOf(mapOf(0 to keys[2]))),
            ),
        ).validate()
    }

    private class Harness(
        val viewModel: HomeViewModel,
        val source: FakeSource,
        val installed: InstalledAppsRepository,
        val store: DataStore<Preferences>,
    )

    private suspend fun harness(
        apps: List<InstalledApp> = baseApps,
        seed: HomeLayout? = arranged(apps),
        resolver: DockAppResolver? = FirstExampleResolver(),
        rawSeed: String? = null,
    ): Harness {
        val store = newStore()
        val repository = LayoutRepository(store)
        if (rawSeed != null) {
            store.edit { it[layoutKey] = rawSeed }
        } else if (seed != null) {
            repository.save(seed, userInitiated = true)
        }
        val source = FakeSource(apps)
        val installed = InstalledAppsRepository(source)
        installed.start()
        await("apps loaded") { installed.state.value.hasLoaded }
        val viewModel = create {
            HomeViewModel(
                layoutRepository = repository,
                installedAppsRepository = installed,
                appLauncher = NoLauncher(),
                savedStateHandle = SavedStateHandle(),
                dockAppResolver = resolver,
            )
        }
        return Harness(viewModel, source, installed, store)
    }

    private suspend fun Harness.awaitAll(apps: List<InstalledApp>) = await("reconciled") {
        LayoutEngine.allApps(viewModel.state.value.layout).toSet() == apps.map { it.key }.toSet()
    }

    private fun HomeLayout.content() = Triple(pages, dock, folders)

    private fun expectedReset(apps: List<InstalledApp>, previous: HomeLayout = HomeLayout.empty()): HomeLayout {
        val keys = apps.map { it.key }
        val dock = FirstExampleResolver().resolvePreferredDock(keys.sortedWith(AppOrder.byPackage))
        // 008 FR-004: vendor apps by package, the others by label (the dock pre-sort stays by package).
        val labels = apps.associate { it.key to it.label }
        return LayoutEngine.reset(previous, keys, dock, AppOrder.comparator({ labels[it] }, java.util.Locale.getDefault()))
    }

    private fun gridKeys(layout: HomeLayout) = layout.pages.flatMap { page ->
        page.cells.toSortedMap().values.map { (it as ItemRef.App).key }
    }

    @Test
    fun `reset gives the sorted fresh layout and offers undo`() = runBlocking {
        val h = harness()
        h.awaitAll(baseApps)
        val before = h.viewModel.state.value.layout
        assertThat(h.viewModel.state.value.canReset).isTrue()
        assertThat(h.viewModel.state.value.canUndoReset).isFalse()

        h.viewModel.onReset()

        val after = h.viewModel.state.value.layout
        assertThat(after.content()).isEqualTo(expectedReset(baseApps).content())
        assertThat(after.folders).isEmpty()
        assertThat(gridKeys(after).first().packageName).isEqualTo("com.android.settings")
        assertThat(after.revision).isGreaterThan(before.revision)
        await("undo offered") { h.viewModel.state.value.canUndoReset }
        assertThat(h.viewModel.state.value.resetStartedAtNanos).isNotNull()
        h.viewModel.onResetFrameLogged()
        assertThat(h.viewModel.state.value.resetStartedAtNanos).isNull()
    }

    @Test
    fun `undo restores the pre-reset layout exactly and ends the window`() = runBlocking {
        val h = harness()
        h.awaitAll(baseApps)
        val before = h.viewModel.state.value.layout
        h.viewModel.onReset()
        await("undo offered") { h.viewModel.state.value.canUndoReset }

        h.viewModel.onUndoReset()

        await("restored") { h.viewModel.state.value.layout.content() == before.content() }
        await("undo ended") { !h.viewModel.state.value.canUndoReset }
    }

    @Test
    fun `undo drops apps removed and inserts apps installed in between`() = runBlocking {
        val h = harness()
        h.awaitAll(baseApps)
        h.viewModel.onReset()
        await("undo offered") { h.viewModel.state.value.canUndoReset }

        val removed = baseApps[5] // org.example.notes, on the grid before the reset
        val added = app("com.example.camera2")
        val now = baseApps - removed + added
        h.source.apps = now
        h.installed.refresh()
        h.awaitAll(now)
        assertThat(h.viewModel.state.value.canUndoReset).isTrue()

        h.viewModel.onUndoReset()

        await("restored with changes") {
            val layout = h.viewModel.state.value.layout
            layout.folders.containsKey("f1") &&
                LayoutEngine.allApps(layout).toSet() == now.map { it.key }.toSet()
        }
        val layout = h.viewModel.state.value.layout
        assertThat(LayoutEngine.allApps(layout)).hasSize(now.size)
        assertThat(LayoutEngine.contains(layout, removed.key)).isFalse()
    }

    @Test
    fun `a move after the reset ends the window, a system reconcile keeps it`() = runBlocking {
        val h = harness()
        h.awaitAll(baseApps)
        h.viewModel.onReset()
        await("undo offered") { h.viewModel.state.value.canUndoReset }

        val now = baseApps + app("com.example.extra")
        h.source.apps = now
        h.installed.refresh()
        h.awaitAll(now)
        delay(200)
        assertThat(h.viewModel.state.value.canUndoReset).isTrue()

        h.viewModel.onMove(SlotLocation.Page(0, 0), SlotLocation.Page(0, 1))
        await("undo ended") { !h.viewModel.state.value.canUndoReset }
    }

    @Test
    fun `reset and undo do nothing during a drag or with a folder open`() = runBlocking {
        val h = harness()
        h.awaitAll(baseApps)
        val before = h.viewModel.state.value.layout

        h.viewModel.onDragStart(ItemRef.App(baseApps[4].key), SlotLocation.Page(0, 0), Offset(1f, 1f))
        h.viewModel.onReset()
        assertThat(h.viewModel.state.value.layout).isEqualTo(before)
        h.viewModel.onDragCancel()

        h.viewModel.onOpenFolder("f1")
        h.viewModel.onReset()
        assertThat(h.viewModel.state.value.layout).isEqualTo(before)
        h.viewModel.onUndoReset()
        assertThat(h.viewModel.state.value.layout).isEqualTo(before)
    }

    @Test
    fun `undo without a stored copy does nothing`() = runBlocking {
        val h = harness()
        h.awaitAll(baseApps)
        val before = h.viewModel.state.value.layout
        h.viewModel.onUndoReset()
        delay(200)
        assertThat(h.viewModel.state.value.layout).isEqualTo(before)
    }

    @Test
    fun `reset before the layout and apps have loaded does nothing`() = runBlocking {
        val store = newStore()
        val repository = LayoutRepository(store)
        repository.save(arranged(baseApps), userInitiated = true)
        // The installed-apps repository is never started: apps never load.
        val viewModel = create {
            HomeViewModel(
                layoutRepository = repository,
                installedAppsRepository = InstalledAppsRepository(FakeSource(baseApps)),
                appLauncher = NoLauncher(),
                savedStateHandle = SavedStateHandle(),
                dockAppResolver = FirstExampleResolver(),
            )
        }
        viewModel.onReset()
        delay(300)
        val stored = repository.load.first()
        assertThat((stored as dev.klarheit.launcher.data.LayoutLoad.Ready).stored.layout.content())
            .isEqualTo(arranged(baseApps).content())
        assertThat(viewModel.state.value.canUndoReset).isFalse()
    }

    @Test
    fun `a read-only store hides reset until it becomes writable`() = runBlocking {
        val newer = LayoutMigration.encode(arranged(baseApps), "9.9")
            .replace("\"version\":${LayoutSnapshot.CURRENT_VERSION}", "\"version\":${LayoutSnapshot.CURRENT_VERSION + 1}")
        val h = harness(rawSeed = newer)
        await("read-only known") { !h.viewModel.state.value.canReset }

        val before = h.viewModel.state.value.layout
        h.viewModel.onReset()
        delay(200)
        assertThat(h.viewModel.state.value.layout).isEqualTo(before)
        assertThat(h.store.data.first()[layoutKey]).isEqualTo(newer)

        // The newer document later turns corrupt: the store reads Missing and is writable again.
        h.store.edit { it[layoutKey] = "{broken" }
        await("writable again") { h.viewModel.state.value.canReset }
    }

    @Test
    fun `labels decide the non-vendor order, never the dock`() = runBlocking {
        val renamed = baseApps.mapIndexed { i, a -> a.copy(label = "${'z' - i}") }
        val first = harness(apps = baseApps)
        first.awaitAll(baseApps)
        first.viewModel.onReset()
        val second = harness(apps = renamed)
        second.awaitAll(renamed)
        second.viewModel.onReset()

        val a = first.viewModel.state.value.layout
        val b = second.viewModel.state.value.layout
        // The dock never follows labels (007 O3).
        assertThat(b.dock).isEqualTo(a.dock)
        assertThat(a.dock.slots[0]).isEqualTo(ItemRef.App(key("com.example.phone")))
        // Each reset matches the name order of its own labels.
        assertThat(a.content()).isEqualTo(expectedReset(baseApps).content())
        assertThat(b.content()).isEqualTo(expectedReset(renamed).content())
        // The vendor block and the set of other grid apps are the same (their order is checked above).
        val vendorA = gridKeys(a).filter { AppOrder.isVendor(it.packageName) }
        assertThat(gridKeys(b).filter { AppOrder.isVendor(it.packageName) }).isEqualTo(vendorA)
        val othersA = gridKeys(a).filterNot { AppOrder.isVendor(it.packageName) }
        val othersB = gridKeys(b).filterNot { AppOrder.isVendor(it.packageName) }
        assertThat(othersB).containsExactlyElementsIn(othersA)
        Unit
    }

    @Test
    fun `reset of 150 apps stays within the engine budget`() = runBlocking {
        val many = (0 until 150).map { i ->
            if (i % 3 == 0) app("com.google.android.app%03d".format(i)) else app("org.example.app%03d".format(i))
        }
        val h = harness(apps = many, seed = null)
        h.awaitAll(many)
        // Warm up once, then measure.
        h.viewModel.onReset()
        val start = System.nanoTime()
        h.viewModel.onReset()
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertThat(elapsedMs).isLessThan(200)
        assertThat(LayoutEngine.allApps(h.viewModel.state.value.layout)).hasSize(150)
    }

    /** 007 T019 (US3): a fresh home screen equals a Reset of the same apps. */
    @Test
    fun `a fresh layout equals the reset layout`() = runBlocking {
        val h = harness(seed = null)
        h.awaitAll(baseApps)
        assertThat(h.viewModel.state.value.layout.content()).isEqualTo(expectedReset(baseApps).content())
        assertThat(h.viewModel.state.value.canUndoReset).isFalse()
    }
}
