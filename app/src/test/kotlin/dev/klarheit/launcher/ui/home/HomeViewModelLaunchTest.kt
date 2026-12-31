package dev.klarheit.launcher.ui.home

import android.content.Context
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import dev.klarheit.launcher.platform.LaunchSource
import dev.klarheit.launcher.platform.MotionSettings
import dev.klarheit.launcher.ui.components.placeholderColor
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.data.InstalledAppsRepository
import dev.klarheit.launcher.data.LayoutRepository
import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.InstalledApp
import dev.klarheit.launcher.model.ItemRef
import dev.klarheit.launcher.platform.AppLauncher
import dev.klarheit.launcher.platform.DockAppResolver
import dev.klarheit.launcher.platform.LaunchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** FR-016: tap launches, and every failure stays on the home surface. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class HomeViewModelLaunchTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "datastore/layout.preferences_pb").delete()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        storeScope.cancel()
    }

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 005 T051: a per-test layout store, so layouts never leak between tests. */
    private fun isolatedLayoutRepository() = LayoutRepository(
        PreferenceDataStoreFactory.create(scope = storeScope) {
            tempFolder.newFile("layout-${System.nanoTime()}.preferences_pb")
        },
    )

    @Test
    fun `tap launches or reports a message without leaving home`() = runBlocking {
        val apps = listOf(
            app(0),
            app(1),
            app(2),
            app(3),
            app(4).copy(isSuspended = true),
            app(5).copy(isEnabled = false),
        )
        val source = FakeSource(apps)
        val installed = InstalledAppsRepository(source)
        installed.start()
        await("apps loaded") { installed.state.value.hasLoaded }

        val launcher = RecordingLauncher()
        val viewModel = HomeViewModel(
            layoutRepository = isolatedLayoutRepository(),
            installedAppsRepository = installed,
            appLauncher = launcher,
            savedStateHandle = SavedStateHandle(),
        )
        await("layout reconciled") {
            LayoutEngine.allApps(viewModel.state.value.layout).toSet() == apps.map { it.key }.toSet()
        }

        // Role not yet held: a tap must be ignored.
        viewModel.onAppTap(apps[0], null, 1_000L)
        assertThat(launcher.launched).isEmpty()

        viewModel.onRoleChecked(true)
        viewModel.onAppTap(apps[0], null, 2_000L)
        assertThat(launcher.launched.map { it.key }).containsExactly(apps[0].key)

        launcher.result = LaunchResult.Failure("gone")
        viewModel.onAppTap(apps[1], null, 3_000L)
        assertThat(withTimeout(2_000) { viewModel.events.first() })
            .isEqualTo(HomeEvent.ShowSnackbar("Can't open App 1"))

        viewModel.onAppTap(apps[4], null, 4_000L)
        assertThat(withTimeout(2_000) { viewModel.events.first() })
            .isEqualTo(HomeEvent.ShowSnackbar("App 4 is unavailable in its profile"))

        viewModel.onAppTap(apps[5], null, 5_000L)
        assertThat(withTimeout(2_000) { viewModel.events.first() })
            .isEqualTo(HomeEvent.ShowSnackbar("App 5 is disabled"))

        assertThat(launcher.launched.map { it.key })
            .containsExactly(apps[0].key, apps[1].key)
        assertThat(viewModel.state.value.isDefaultLauncher).isTrue()
        assertThat(viewModel.state.value.layout.pages).isNotEmpty()
    }

    @Test
    fun `first launch initializes dock with preferred dock apps`() = runBlocking {
        val apps = (0 until 8).map(::app)
        val source = FakeSource(apps)
        val installed = InstalledAppsRepository(source)
        installed.start()
        await("apps loaded") { installed.state.value.hasLoaded }

        val preferred = listOf(apps[4].key, apps[5].key, apps[6].key, apps[7].key)
        val resolver = object : DockAppResolver(context) {
            override fun resolvePreferredDock(installed: List<AppKey>): List<AppKey?> = preferred
        }
        val viewModel = HomeViewModel(
            layoutRepository = isolatedLayoutRepository(),
            installedAppsRepository = installed,
            appLauncher = RecordingLauncher(),
            savedStateHandle = SavedStateHandle(),
            dockAppResolver = resolver,
        )
        await("layout initialized") {
            viewModel.state.value.layout.dock.slots.filterNotNull().size == 4
        }

        assertThat(viewModel.state.value.layout.dock.slots.map { (it as ItemRef.App).key })
            .containsExactlyElementsIn(preferred)
            .inOrder()
    }

    private suspend fun readyViewModel(
        apps: List<InstalledApp>,
        handle: SavedStateHandle = SavedStateHandle(),
        animationsOff: Boolean = false,
    ): HomeViewModel {
        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        await("apps loaded") { installed.state.value.hasLoaded }
        val viewModel = HomeViewModel(
            layoutRepository = isolatedLayoutRepository(),
            installedAppsRepository = installed,
            appLauncher = RecordingLauncher(),
            savedStateHandle = handle,
            motionSettings = MotionSettings { animationsOff },
        )
        await("layout reconciled") {
            LayoutEngine.allApps(viewModel.state.value.layout).toSet() == apps.map { it.key }.toSet()
        }
        viewModel.onRoleChecked(true)
        return viewModel
    }

    private val window = IntSize(1080, 2424)

    private fun source() = LaunchSource(
        View(context).apply { layout(0, 0, window.width, window.height) },
        android.graphics.Rect(10, 20, 110, 120),
    )

    /** 006 T014: the launch record is consumed exactly once by onLauncherVisible. */
    @Test
    fun `the launch record is consumed exactly once`() = runBlocking {
        val apps = (0 until 6).map(::app)
        val viewModel = readyViewModel(apps)
        // initialise docks apps 0..3, so app 4 sits on page 0 cell 0.
        viewModel.onAppTap(apps[4], source(), 1_000L, LaunchOrigin.Page(0, 0), 0xFF112233.toInt())
        assertThat(viewModel.pendingLaunch?.origin).isEqualTo(LaunchOrigin.Page(0, 0))

        viewModel.onLauncherVisible(window)
        assertThat(viewModel.state.value.returnAnimation)
            .isEqualTo(ReturnAnimation.Bounce(LaunchOrigin.Page(0, 0), apps[4].key))
        assertThat(viewModel.pendingLaunch).isNull()

        viewModel.onReturnAnimationFinished()
        viewModel.onLauncherVisible(window)
        assertThat(viewModel.state.value.returnAnimation).isEqualTo(ReturnAnimation.None)
    }

    /** 008 R3: a configuration change before the return means no bounce. */
    @Test
    fun `a configuration change before the return gives no bounce`() = runBlocking {
        val apps = (0 until 6).map(::app)
        val viewModel = readyViewModel(apps)
        viewModel.onAppTap(apps[4], source(), 1_000L, LaunchOrigin.Page(0, 0), null)
        viewModel.onConfigurationChanged()
        viewModel.onLauncherVisible(window)

        assertThat(viewModel.state.value.returnAnimation).isEqualTo(ReturnAnimation.None)
        assertThat(viewModel.pendingLaunch).isNull()
    }

    /** 006 contract R4: with animations off there is no return card at all. */
    @Test
    fun `no return card when animations are off`() = runBlocking {
        val apps = (0 until 6).map(::app)
        val viewModel = readyViewModel(apps, animationsOff = true)
        viewModel.onAppTap(apps[4], source(), 1_000L, LaunchOrigin.Page(0, 0), null)
        viewModel.onLauncherVisible(window)
        assertThat(viewModel.state.value.returnAnimation).isEqualTo(ReturnAnimation.None)
    }

    /** 006 T019: an open folder and its page survive process death through SavedStateHandle. */
    @Test
    fun `an open folder is restored from saved state`() = runBlocking {
        val apps = (0 until 6).map(::app)
        val first = readyViewModel(apps)
        val folderLayout = first.state.value.layout
        // Make a folder from the two page apps, then open it on page 0.
        first.onMove(
            dev.klarheit.launcher.layout.SlotLocation.Page(0, 0),
            dev.klarheit.launcher.layout.SlotLocation.Page(0, 1),
        )
        val folderId = first.state.value.layout.folders.keys.single()
        first.onOpenFolder(folderId)
        assertThat(folderLayout).isNotEqualTo(first.state.value.layout)

        val handle = SavedStateHandle(mapOf("open_folder" to folderId, "open_folder_page" to 0))
        val installed = InstalledAppsRepository(FakeSource(apps))
        installed.start()
        val repository = isolatedLayoutRepository()
        repository.save(first.state.value.layout)
        val restored = HomeViewModel(
            layoutRepository = repository,
            installedAppsRepository = installed,
            appLauncher = RecordingLauncher(),
            savedStateHandle = handle,
        )
        await("folder restored") { restored.state.value.openFolderId == folderId }
        assertThat(restored.state.value.openFolderPage).isEqualTo(0)
    }

    private fun app(index: Int): InstalledApp {
        val key = AppKey(
            packageName = "com.example.app$index",
            className = "com.example.app$index.MainActivity",
            userSerial = 0,
        )
        return InstalledApp(key = key, label = "App $index")
    }

    private suspend fun await(label: String, condition: () -> Boolean) {
        withTimeout(10_000) {
            while (!condition()) delay(25)
        }
        assertThat(label).isNotEmpty()
    }

    private class FakeSource(private val apps: List<InstalledApp>) : InstalledAppsSource {
        override suspend fun installedApps(): List<InstalledApp> = apps

        override fun changes(): Flow<Unit> = emptyFlow()
    }

    private class RecordingLauncher : AppLauncher {
        val launched = mutableListOf<InstalledApp>()
        var result: LaunchResult = LaunchResult.Success

        override fun launch(app: InstalledApp, source: dev.klarheit.launcher.platform.LaunchSource?): LaunchResult {
            launched += app
            return result
        }

        override fun openAppInfo(app: InstalledApp): LaunchResult = result

        override fun requestUninstall(app: InstalledApp): LaunchResult = result
    }
}
