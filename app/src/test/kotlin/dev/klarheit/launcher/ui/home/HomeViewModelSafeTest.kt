package dev.klarheit.launcher.ui.home

import androidx.compose.ui.geometry.Offset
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
import dev.klarheit.launcher.layout.SlotLocation
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.LaunchResult
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.platform.SafeAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

/**
 * 008 T010, updated by 010 T004: the pre-opened Safe state machine (010 contract S1, S2,
 * S4–S12, S14, S15 and the data-model invariants), 008 FR-019 and 008-S11.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class HomeViewModelSafeTest {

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

    // Labels disagree with package order: by name "Apple" < "Mango" < "Zebra".
    private val zebra = app("com.aaa.zebra", "Zebra")
    private val mango = app("com.mmm.mango", "Mango")
    private val apple = app("com.zzz.apple", "Apple")
    private val notes = app("org.example.notes", "Notes")
    private val apps = listOf(zebra, mango, apple, notes)

    private class FakeSource(initial: List<InstalledApp>) : InstalledAppsSource {
        @Volatile
        var apps: List<InstalledApp> = initial
        val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        override suspend fun installedApps(): List<InstalledApp> = apps
        override fun changes(): Flow<Unit> = changes
    }

    private class RecordingLauncher : AppLauncher {
        val launched = mutableListOf<AppKey>()
        override fun launch(app: InstalledApp, source: LaunchSource?): LaunchResult {
            launched += app.key
            return LaunchResult.Success
        }
        override fun openAppInfo(app: InstalledApp): LaunchResult = LaunchResult.Success
        override fun requestUninstall(app: InstalledApp): LaunchResult = LaunchResult.Success
    }

    private suspend fun await(condition: () -> Boolean) {
        withTimeout(10_000) { while (!condition()) delay(20) }
    }

    /** Page 0: notes, zebra, mango, apple; folder-free; dock empty. */
    private fun seed() = HomeLayout(
        pages = listOf(
            HomePage(
                0,
                mapOf(
                    0 to ItemRef.App(notes.key),
                    1 to ItemRef.App(zebra.key),
                    2 to ItemRef.App(mango.key),
                    3 to ItemRef.App(apple.key),
                ),
            ),
        ),
        dock = Dock(),
    ).validate()

    private class Harness(
        val viewModel: HomeViewModel,
        val repository: LayoutRepository,
        val launcher: RecordingLauncher,
    )

    private suspend fun harness(layout: HomeLayout = seed()): Harness {
        val repository = LayoutRepository(newStore())
        repository.save(layout, userInitiated = true)
        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        await { installed.state.value.hasLoaded }
        val launcher = RecordingLauncher()
        val viewModel = create {
            HomeViewModel(
                layoutRepository = repository,
                installedAppsRepository = installed,
                appLauncher = launcher,
                savedStateHandle = SavedStateHandle(),
            )
        }
        await { LayoutEngine.allApps(viewModel.state.value.layout).size == apps.size }
        viewModel.onRoleChecked(true)
        return Harness(viewModel, repository, launcher)
    }

    private val Harness.state get() = viewModel.state.value

    private suspend fun awaitStoredSafe(h: Harness, expected: List<AppKey>) {
        withTimeout(10_000) {
            while (true) {
                val load = h.repository.load.first()
                if (load is dev.klarheit.launcher.data.LayoutLoad.Ready && load.stored.layout.safe == expected) break
                delay(20)
            }
        }
    }

    private fun HomeLayout.content() = listOf(pages, dock, folders, safe)

    /** 010 data-model §1 invariants, checked after every step. */
    private fun assertInvariants(state: HomeUiState) {
        if (state.safeRevealed) assertThat(state.safeOpen).isTrue()
        if (state.safeLocked) assertThat(state.safeUnlocking).isTrue()
        if (state.safeRevealed) assertThat(state.safeUnlocking).isFalse()
    }

    private val Harness.checked: HomeUiState get() = state.also(::assertInvariants)

    @Test
    fun `a request pre-opens the Safe in one publish and a second request is ignored (010-S1 010-S2)`() = runBlocking {
        val h = harness()
        val seen = mutableListOf<HomeUiState>()
        val collector = kotlinx.coroutines.CoroutineScope(dispatcher).launch {
            h.viewModel.state.collect { seen += it }
        }
        h.viewModel.onSafeRequested()
        collector.cancel()
        // One publish: no state ever had the unlock running with the surface still closed.
        assertThat(seen.none { it.safeUnlocking && !it.safeOpen }).isTrue()
        assertThat(h.checked.safeOpen).isTrue()
        assertThat(h.checked.safeRevealed).isFalse()
        assertThat(h.checked.safeUnlocking).isTrue()
        assertThat(h.checked.safeLocked).isTrue()

        val locked = h.state
        h.viewModel.onSafeRequested()
        assertThat(h.checked).isEqualTo(locked)

        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        val revealed = h.state
        h.viewModel.onSafeRequested()
        assertThat(h.checked).isEqualTo(revealed)
    }

    @Test
    fun `Granted and NoLock reveal in place, Denied closes with the layout unchanged (010-S4 010-S5)`() = runBlocking {
        val h = harness()
        for (result in listOf(SafeAuth.Granted, SafeAuth.NoLock)) {
            h.viewModel.onSafeRequested()
            h.viewModel.onSafeAuthResult(result)
            assertThat(h.checked.safeOpen).isTrue()
            assertThat(h.checked.safeRevealed).isTrue()
            assertThat(h.checked.safeUnlocking).isFalse()
            h.viewModel.onCloseSafe()
            assertThat(h.checked.safeOpen).isFalse()
            assertThat(h.checked.safeRevealed).isFalse()
        }

        val before = h.state.layout
        h.viewModel.onSafeRequested()
        h.viewModel.onSafeAuthResult(SafeAuth.Denied)
        assertThat(h.checked.safeOpen).isFalse()
        assertThat(h.checked.safeRevealed).isFalse()
        assertThat(h.checked.safeUnlocking).isFalse()
        assertThat(h.state.layout).isEqualTo(before)
    }

    @Test
    fun `close and ON_STOP are ignored while locked, a result outside an unlock is ignored (010-S6 010-S7 010-S12)`() = runBlocking {
        val h = harness()
        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        assertThat(h.checked.safeOpen).isFalse()

        h.viewModel.onSafeRequested()
        h.viewModel.onCloseSafe()
        assertThat(h.checked.safeLocked).isTrue()
        h.viewModel.onHomeHidden()
        assertThat(h.checked.safeLocked).isTrue()
        assertThat(h.state.safeUnlocking).isTrue()

        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        assertThat(h.checked.safeRevealed).isTrue()
        // A late result while revealed (no unlock in progress) changes nothing.
        h.viewModel.onSafeAuthResult(SafeAuth.Denied)
        assertThat(h.checked.safeRevealed).isTrue()
        assertThat(h.state.safeOpen).isTrue()
    }

    @Test
    fun `close and ON_STOP close a revealed Safe and the next request asks again (010-S8 010-S9)`() = runBlocking {
        val h = harness()
        h.viewModel.onSafeRequested()
        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        h.viewModel.onHomeHidden()
        assertThat(h.checked.safeOpen).isFalse()
        assertThat(h.state.safeRevealed).isFalse()

        h.viewModel.onSafeRequested()
        assertThat(h.checked.safeUnlocking).isTrue()
        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        h.viewModel.onCloseSafe()
        assertThat(h.checked.safeOpen).isFalse()
        assertThat(h.state.safeRevealed).isFalse()
        h.viewModel.onSafeRequested()
        assertThat(h.checked.safeLocked).isTrue()
    }

    @Test
    fun `launching from the Safe closes it and records InSafe (010-S10)`() = runBlocking {
        val h = harness()
        h.viewModel.onPutToSafe(mango)
        h.viewModel.onSafeRequested()
        h.viewModel.onSafeAuthResult(SafeAuth.Granted)

        h.viewModel.onAppTap(mango, source = null, tappedAtUptimeMs = 10_000, origin = LaunchOrigin.InSafe)

        assertThat(h.launcher.launched).containsExactly(mango.key)
        assertThat(h.checked.safeOpen).isFalse()
        assertThat(h.state.safeRevealed).isFalse()
        assertThat(h.viewModel.pendingLaunch?.origin).isEqualTo(LaunchOrigin.InSafe)
    }

    @Test
    fun `the overlay only receives Safe keys once revealed (010-S14)`() = runBlocking {
        val h = harness()
        h.viewModel.onPutToSafe(mango)
        assertThat(h.state.safeOverlayKeys()).isNull()
        h.viewModel.onSafeRequested()
        assertThat(h.state.layout.safe).isNotEmpty()
        assertThat(h.checked.safeOverlayKeys()).isNull()
        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        assertThat(h.checked.safeOverlayKeys()).containsExactly(mango.key)
        Unit
    }

    @Test
    fun `put to and remove from the Safe are user-initiated saves that end Undo Reset (FR-019 008-S11)`() = runBlocking {
        val h = harness()
        h.viewModel.onReset()
        await { h.state.canUndoReset }

        h.viewModel.onPutToSafe(zebra)
        assertThat(h.state.layout.safe).containsExactly(zebra.key)
        await { !h.state.canUndoReset }
        awaitStoredSafe(h, listOf(zebra.key))

        h.viewModel.onRemoveFromSafe(zebra)
        val grid = h.state.layout.pages.flatMap { page -> page.cells.toSortedMap().values }
        // Name order: Apple, Mango, Notes, Zebra; Zebra goes back after the apps sorting before it.
        assertThat(h.state.layout.safe).isEmpty()
        val zebraIndex = grid.indexOf(ItemRef.App(zebra.key))
        assertThat(zebraIndex).isAtLeast(0)
        assertThat(grid.subList(zebraIndex + 1, grid.size)).isEmpty()
    }

    @Test
    fun `Reset empties a revealed Safe and Undo Reset restores it exactly (010-S11)`() = runBlocking {
        val h = harness()
        h.viewModel.onPutToSafe(apple)
        h.viewModel.onPutToSafe(notes)
        awaitStoredSafe(h, listOf(apple.key, notes.key))
        val before = h.state.layout

        h.viewModel.onSafeRequested()
        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        h.viewModel.onReset()
        assertThat(h.checked.safeOpen).isFalse()
        assertThat(h.state.safeRevealed).isFalse()
        assertThat(h.state.safeUnlocking).isFalse()
        assertThat(h.state.layout.safe).isEmpty()
        assertThat(LayoutEngine.allApps(h.state.layout)).containsExactlyElementsIn(apps.map { it.key })
        await { h.state.canUndoReset }

        h.viewModel.onUndoReset()
        await { h.state.layout.safe.isNotEmpty() }
        assertThat(h.state.layout.content()).isEqualTo(before.content())
        assertThat(h.state.layout.safe).containsExactly(apple.key, notes.key).inOrder()
    }

    @Test
    fun `Reset while locked keeps the Safe locked and the running prompt resolves it (010-S15)`() = runBlocking {
        val h = harness()
        h.viewModel.onPutToSafe(apple)
        awaitStoredSafe(h, listOf(apple.key))

        h.viewModel.onSafeRequested()
        h.viewModel.onReset()
        assertThat(h.state.layout.safe).isEmpty()
        assertThat(h.checked.safeLocked).isTrue()
        assertThat(h.state.safeUnlocking).isTrue()

        // The pending result reveals the (now empty) Safe; no second prompt was needed.
        h.viewModel.onSafeAuthResult(SafeAuth.Granted)
        assertThat(h.checked.safeRevealed).isTrue()
        assertThat(h.state.safeOverlayKeys()).isEmpty()
    }

    @Test
    fun `the request is ignored with a folder open, during a drag or in edit mode (FR-003)`() = runBlocking {
        val h = harness()
        h.viewModel.onEditModeChanged(true)
        h.viewModel.onSafeRequested()
        assertThat(h.state.safeUnlocking).isFalse()
        h.viewModel.onEditModeChanged(false)

        h.viewModel.onDragStart(ItemRef.App(zebra.key), SlotLocation.Page(0, 1), Offset.Zero)
        h.viewModel.onSafeRequested()
        assertThat(h.state.safeUnlocking).isFalse()
        h.viewModel.onDragCancel()

        h.viewModel.onMove(SlotLocation.Page(0, 1), SlotLocation.Page(0, 2))
        val folderId = h.state.layout.folders.keys.single()
        h.viewModel.onOpenFolder(folderId)
        h.viewModel.onSafeRequested()
        assertThat(h.state.safeUnlocking).isFalse()
        h.viewModel.onCloseFolder()

        h.viewModel.onSafeRequested()
        assertThat(h.state.safeUnlocking).isTrue()
    }

    @Test
    fun `putting an app to the Safe records when it started, for SC-005`() = runBlocking {
        val h = harness()
        h.viewModel.onPutToSafe(zebra)
        assertThat(h.state.safePutStartedAtNanos).isNotNull()
        h.viewModel.onSafePutFrameLogged()
        assertThat(h.state.safePutStartedAtNanos).isNull()
    }
}
