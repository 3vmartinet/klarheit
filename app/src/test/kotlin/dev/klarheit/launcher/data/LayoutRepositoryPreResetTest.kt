package dev.klarheit.launcher.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.layout.LayoutMigration
import dev.klarheit.launcher.layout.LayoutSnapshot
import dev.klarheit.launcher.model.ItemRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * 007 T006: the pre-reset copy (data-model `PreResetSnapshot.key`, `.content`, `.fingerprint`),
 * contract R4, U3–U6. Robolectric because the newer-version path logs through `Log.d`.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class LayoutRepositoryPreResetTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    /** Fail fast instead of hanging the suite (watchdog rule). */
    @get:Rule
    val timeout: org.junit.rules.Timeout = org.junit.rules.Timeout.builder()
        .withTimeout(30, java.util.concurrent.TimeUnit.SECONDS).withLookingForStuckThread(true).build()

    private val jobs = mutableListOf<Job>()

    @After
    fun tearDown() = runBlocking { jobs.forEach { it.cancelAndJoin() } }

    private fun store(file: File): DataStore<Preferences> {
        val job = Job()
        jobs += job
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
    }

    private fun newFile() = File(tempFolder.root, "layout-${System.nanoTime()}.preferences_pb")

    private val layoutKey = stringPreferencesKey("layout_snapshot")
    private val copyKey = stringPreferencesKey("pre_reset_snapshot")
    private val fingerprintKey = stringPreferencesKey("pre_reset_layout_fingerprint")

    private val before: HomeLayout = LayoutFixtures.layout(
        pages = listOf(
            LayoutFixtures.page(
                0,
                0 to LayoutFixtures.appRef(5),
                2 to ItemRef.Folder("f1"),
                gaps = setOf(1),
            ),
        ),
        dock = LayoutFixtures.dock(LayoutFixtures.appRef(6)),
        folders = mapOf("f1" to LayoutFixtures.folder("f1", "Tools", listOf(LayoutFixtures.app(7), LayoutFixtures.app(8)))),
    )

    private val after: HomeLayout =
        LayoutEngine.reset(before, LayoutEngine.allApps(before), List(4) { null })

    private fun HomeLayout.content() = Triple(pages, dock, folders)

    @Test
    fun `resetTo stores layout, copy and fingerprint together`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.save(before, userInitiated = true)

        repo.resetTo(before, after)

        val prefs = ds.data.first()
        assertThat(prefs[layoutKey]).isNotNull()
        assertThat(prefs[copyKey]).isNotNull()
        assertThat(prefs[fingerprintKey]).isEqualTo(LayoutRepository.fingerprint(prefs[layoutKey]!!))
        assertThat(repo.hasPreReset.first()).isTrue()
        assertThat(repo.readPreReset()!!.content()).isEqualTo(before.content())
        val loaded = (repo.load.first() as LayoutLoad.Ready).stored.layout
        assertThat(loaded.content()).isEqualTo(after.content())
    }

    @Test
    fun `a user change clears the copy, a system save keeps it`() = runBlocking {
        val repo = LayoutRepository(store(newFile()))
        repo.resetTo(before, after)

        val reconciled = LayoutEngine.reconcile(after, LayoutEngine.allApps(after) + LayoutFixtures.app(9))
        repo.save(reconciled, userInitiated = false)
        assertThat(repo.hasPreReset.first()).isTrue()

        repo.save(reconciled, userInitiated = true)
        assertThat(repo.hasPreReset.first()).isFalse()
        assertThat(repo.readPreReset()).isNull()
    }

    @Test
    fun `undoTo restores the layout and removes the copy in one write`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.resetTo(before, after)

        val restored = repo.readPreReset()!!
        assertThat(repo.undoTo(restored)).isTrue()

        val prefs = ds.data.first()
        assertThat(prefs[copyKey]).isNull()
        assertThat(prefs[fingerprintKey]).isNull()
        assertThat(repo.hasPreReset.first()).isFalse()
        val loaded = (repo.load.first() as LayoutLoad.Ready).stored.layout
        assertThat(loaded.content()).isEqualTo(before.content())
    }

    @Test
    fun `an undecodable copy is dropped`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.resetTo(before, after)
        ds.edit { it[copyKey] = "{not json" }

        assertThat(repo.hasPreReset.first()).isFalse()
        val prefs = ds.data.first()
        assertThat(prefs[copyKey]).isNull()
        assertThat(prefs[fingerprintKey]).isNull()
    }

    @Test
    fun `a newer-version copy is dropped`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.resetTo(before, after)
        ds.edit { prefs ->
            prefs[copyKey] = prefs[copyKey]!!
                .replace("\"version\":${LayoutSnapshot.CURRENT_VERSION}", "\"version\":99")
        }

        assertThat(repo.hasPreReset.first()).isFalse()
        assertThat(ds.data.first()[copyKey]).isNull()
    }

    @Test
    fun `an older build changing the layout drops the copy (U6)`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.resetTo(before, after)
        // An older build saves the layout without knowing about the fingerprint.
        ds.edit { it[layoutKey] = LayoutMigration.encode(before, "0.9", savedAtEpochMillis = 1L) }

        assertThat(repo.hasPreReset.first()).isFalse()
        assertThat(repo.readPreReset()).isNull()
        assertThat(ds.data.first()[copyKey]).isNull()
    }

    @Test
    fun `a system save after an older-build change still drops the copy`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.resetTo(before, after)
        ds.edit { it[layoutKey] = LayoutMigration.encode(before, "0.9", savedAtEpochMillis = 1L) }

        // Nothing has collected hasPreReset yet: the save itself must notice the mismatch.
        repo.save(after, userInitiated = false)

        assertThat(ds.data.first()[copyKey]).isNull()
        assertThat(repo.hasPreReset.first()).isFalse()
    }

    @Test
    fun `a stale copy makes undoTo return false and leaves the layout`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.resetTo(before, after)
        val olderLayout = LayoutMigration.encode(before, "0.9", savedAtEpochMillis = 1L)
        ds.edit { it[layoutKey] = olderLayout }

        assertThat(repo.readPreReset()).isNull()
        assertThat(repo.undoTo(before)).isFalse()

        val prefs = ds.data.first()
        assertThat(prefs[layoutKey]).isEqualTo(olderLayout)
        assertThat(prefs[copyKey]).isNull()
        assertThat(prefs[fingerprintKey]).isNull()
    }

    @Test
    fun `a newer-version store is never written by reset or undo, and reading it removes nothing`() = runBlocking {
        val ds = store(newFile())
        val repo = LayoutRepository(ds)
        repo.resetTo(before, after)
        val newer = ds.data.first()[layoutKey]!!
            .replace("\"version\":${LayoutSnapshot.CURRENT_VERSION}", "\"version\":${LayoutSnapshot.CURRENT_VERSION + 1}")
        ds.edit { it[layoutKey] = newer }

        val load = repo.load.first()
        assertThat((load as LayoutLoad.Ready).stored.readOnly).isTrue()

        assertThat(repo.hasPreReset.first()).isFalse()
        assertThat(ds.data.first()[copyKey]).isNotNull()

        repo.resetTo(before, after)
        assertThat(repo.undoTo(before)).isFalse()
        assertThat(ds.data.first()[layoutKey]).isEqualTo(newer)
    }

    @Test
    fun `the copy survives a new repository on the same file (U3)`() = runBlocking {
        val file = newFile()
        val firstJob = Job()
        val first = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + firstJob)) { file }
        LayoutRepository(first).resetTo(before, after)
        firstJob.cancelAndJoin()

        val second = LayoutRepository(store(file))
        assertThat(second.hasPreReset.first()).isTrue()
        assertThat(second.readPreReset()!!.content()).isEqualTo(before.content())
    }
}
