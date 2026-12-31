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
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.data.SettingsRepository
import androidx.datastore.preferences.core.edit
import java.io.IOException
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
import kotlinx.coroutines.flow.emitAll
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

/** 011 T010: the icon background choice in the view model (research R1, R5; contract IP1). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class HomeViewModelIconBackgroundTest {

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

    private suspend fun viewModel(
        settings: SettingsRepository?,
        layout: HomeLayout = seed(),
    ): Pair<HomeViewModel, LayoutRepository> {
        val repository = LayoutRepository(newStore())
        repository.save(layout, userInitiated = true)
        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        await { installed.state.value.hasLoaded }
        val viewModel = create {
            HomeViewModel(
                layoutRepository = repository,
                installedAppsRepository = installed,
                appLauncher = RecordingLauncher(),
                savedStateHandle = SavedStateHandle(),
                settingsRepository = settings,
            )
        }
        await { LayoutEngine.allApps(viewModel.state.value.layout).size == apps.size }
        viewModel.onRoleChecked(true)
        return viewModel to repository
    }

    @Test
    fun `without a settings store the choice starts as original`() = runBlocking {
        val (viewModel, _) = viewModel(settings = null)
        assertThat(viewModel.state.value.iconBackground).isEqualTo(IconBackground.ORIGINAL)
    }

    @Test
    fun `the choice is unknown until the store emits, then the saved value`() = runBlocking {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val inner = newStore()
        inner.edit { it[SettingsRepository.ICON_BACKGROUND_KEY] = IconBackground.DARK.name }
        val gated = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = kotlinx.coroutines.flow.flow {
                gate.await()
                emitAll(inner.data)
            }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = inner.updateData(transform)
        }
        val repository = LayoutRepository(newStore())
        repository.save(seed(), userInitiated = true)
        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        await { installed.state.value.hasLoaded }
        val viewModel = create {
            HomeViewModel(
                layoutRepository = repository,
                installedAppsRepository = installed,
                appLauncher = RecordingLauncher(),
                savedStateHandle = SavedStateHandle(),
                settingsRepository = SettingsRepository(gated),
            )
        }
        await { LayoutEngine.allApps(viewModel.state.value.layout).size == apps.size }
        assertThat(viewModel.state.value.iconBackground).isNull()
        gate.complete(Unit)
        await { viewModel.state.value.iconBackground == IconBackground.DARK }
    }

    @Test
    fun `choosing applies at once and persists`() = runBlocking {
        val settings = SettingsRepository(newStore())
        val (viewModel, _) = viewModel(settings)
        await { viewModel.state.value.iconBackground == IconBackground.ORIGINAL }
        viewModel.onIconBackgroundChosen(IconBackground.TRANSPARENT)
        assertThat(viewModel.state.value.iconBackground).isEqualTo(IconBackground.TRANSPARENT)
        await { runBlocking { settings.iconBackground.first() } == IconBackground.TRANSPARENT }
    }

    @Test
    fun `a failed write keeps the choice for the session`() = runBlocking {
        val inner = newStore()
        val failing = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = inner.data
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val (viewModel, _) = viewModel(SettingsRepository(failing))
        await { viewModel.state.value.iconBackground == IconBackground.ORIGINAL }
        viewModel.onIconBackgroundChosen(IconBackground.DARK)
        delay(200)
        assertThat(viewModel.state.value.iconBackground).isEqualTo(IconBackground.DARK)
    }

    @Test
    fun `reset and undo reset keep the choice`() = runBlocking {
        val settings = SettingsRepository(newStore())
        val (viewModel, _) = viewModel(settings)
        await { viewModel.state.value.iconBackground == IconBackground.ORIGINAL }
        viewModel.onIconBackgroundChosen(IconBackground.DARK)
        viewModel.onReset()
        await { viewModel.state.value.canUndoReset }
        assertThat(viewModel.state.value.iconBackground).isEqualTo(IconBackground.DARK)
        viewModel.onUndoReset()
        await { !viewModel.state.value.canUndoReset }
        assertThat(viewModel.state.value.iconBackground).isEqualTo(IconBackground.DARK)
        assertThat(settings.iconBackground.first()).isEqualTo(IconBackground.DARK)
    }
}
