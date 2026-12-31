package dev.klarheit.launcher.ui.home

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.layout.Dock
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.HomePage
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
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

/** 008 T029: contract O5 and O7 — the name order in the view model. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class HomeViewModelNameOrderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    /** Fail fast instead of hanging the suite (watchdog rule). */
    @get:Rule
    val timeout: org.junit.rules.Timeout = org.junit.rules.Timeout.builder()
        .withTimeout(30, java.util.concurrent.TimeUnit.SECONDS).withLookingForStuckThread(true).build()

    private val dispatcher = UnconfinedTestDispatcher()
    private val jobs = mutableListOf<Job>()
    private val viewModelStore = androidx.lifecycle.ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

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

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)
    private fun app(pkg: String, label: String) = InstalledApp(key(pkg), label)

    // Package order: aaa < mmm < zzz; label order: Apple (zzz) < Mango (mmm) < Zebra (aaa).
    private val vendor = app("com.google.android.calendar", "Calendar")
    private val zebra = app("com.aaa.zebra", "Zebra")
    private val mango = app("com.mmm.mango", "Mango")
    private val apple = app("com.zzz.apple", "Apple")
    private val dockApps = (0 until 4).map { app("org.dock.d$it", "Dock $it") }
    private val base = listOf(vendor, zebra, mango, apple) + dockApps

    private class FakeSource(initial: List<InstalledApp>) : InstalledAppsSource {
        @Volatile
        var apps: List<InstalledApp> = initial
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        override suspend fun installedApps(): List<InstalledApp> = apps
        override fun changes(): Flow<Unit> = changes
    }

    private object NoLauncher : AppLauncher {
        override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult = LaunchResult.Success
        override fun openAppInfo(app: InstalledApp): LaunchResult = LaunchResult.Success
        override fun requestUninstall(app: InstalledApp): LaunchResult = LaunchResult.Success
    }

    /** The four `org.dock.*` apps always fill the dock, so the grid holds only the test apps. */
    private inner class DockResolver : dev.klarheit.launcher.platform.DockAppResolver(
        androidx.test.core.app.ApplicationProvider.getApplicationContext(),
    ) {
        override fun resolvePreferredDock(installed: List<AppKey>): List<AppKey?> = dockApps.map { it.key }
    }

    private suspend fun await(condition: () -> Boolean) {
        withTimeout(10_000) { while (!condition()) delay(20) }
    }

    private class Harness(val viewModel: HomeViewModel, val source: FakeSource)

    private suspend fun harness(apps: List<InstalledApp> = base, seed: HomeLayout? = null): Harness {
        val repository = LayoutRepository(newStore())
        if (seed != null) repository.save(seed, userInitiated = true)
        val source = FakeSource(apps)
        val installed = InstalledAppsRepository(source)
        installed.start()
        await { installed.state.value.hasLoaded }
        val viewModel = create {
            HomeViewModel(
                layoutRepository = repository,
                installedAppsRepository = installed,
                appLauncher = NoLauncher,
                savedStateHandle = SavedStateHandle(),
                dockAppResolver = DockResolver(),
            )
        }
        await { LayoutEngine.allApps(viewModel.state.value.layout).size == apps.size }
        viewModel.onRoleChecked(true)
        installed.let { jobs += Job() }
        return Harness(viewModel, source)
    }

    private fun grid(layout: HomeLayout) = layout.pages.flatMap { page -> page.cells.toSortedMap().values }

    private fun refs(vararg apps: InstalledApp) = apps.map { ItemRef.App(it.key) }

    @Test
    fun `a fresh layout orders non-vendor apps by label (O5)`() = runBlocking {
        val h = harness()
        assertThat(grid(h.viewModel.state.value.layout)).isEqualTo(refs(vendor, apple, mango, zebra))
    }

    @Test
    fun `Reset orders non-vendor apps by label (O5)`() = runBlocking {
        val h = harness(seed = HomeLayout(pages = listOf(HomePage(0, refs(zebra, vendor, mango, apple).withIndex().associate { it.index to it.value })), dock = Dock(dockApps.map { ItemRef.App(it.key) })).validate())
        assertThat(grid(h.viewModel.state.value.layout)).isEqualTo(refs(zebra, vendor, mango, apple))
        h.viewModel.onReset()
        assertThat(grid(h.viewModel.state.value.layout)).isEqualTo(refs(vendor, apple, mango, zebra))
    }

    @Test
    fun `a new install is inserted by label (O5)`() = runBlocking {
        val h = harness()
        val kiwi = app("com.aab.kiwi", "Kiwi")
        h.source.apps = base + kiwi
        h.source.changes.tryEmit(Unit)
        await { LayoutEngine.contains(h.viewModel.state.value.layout, kiwi.key) }
        assertThat(grid(h.viewModel.state.value.layout)).isEqualTo(refs(vendor, apple, kiwi, mango, zebra))
    }

    @Test
    fun `Remove from Safe inserts by label (O5)`() = runBlocking {
        val h = harness()
        h.viewModel.onPutToSafe(mango)
        assertThat(grid(h.viewModel.state.value.layout)).isEqualTo(refs(vendor, apple, zebra))
        h.viewModel.onRemoveFromSafe(mango)
        assertThat(grid(h.viewModel.state.value.layout)).isEqualTo(refs(vendor, apple, mango, zebra))
    }

    @Test
    fun `an existing layout is not re-sorted when the app starts (O7)`() = runBlocking {
        val seeded = HomeLayout(
            pages = listOf(HomePage(0, refs(zebra, mango, vendor, apple).withIndex().associate { it.index to it.value })),
            dock = Dock(dockApps.map { ItemRef.App(it.key) }),
        ).validate()
        val h = harness(seed = seeded)
        assertThat(grid(h.viewModel.state.value.layout)).isEqualTo(refs(zebra, mango, vendor, apple))
        assertThat(h.viewModel.state.value.layout.dock).isEqualTo(seeded.dock)
    }
}
