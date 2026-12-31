package dev.klarheit.launcher.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.IconBackground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config
import java.io.IOException

/** 011 T009: data-model.md IconBackground persistence (research R1). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SettingsRepositoryIconBackgroundTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After
    fun tearDown() = scope.cancel()

    private fun store() = PreferenceDataStoreFactory.create(scope = scope) {
        tempFolder.newFile("settings.preferences_pb")
    }

    @Test
    fun `a fresh store defaults to original`() = runBlocking {
        assertThat(SettingsRepository(store()).iconBackground.first()).isEqualTo(IconBackground.ORIGINAL)
    }

    @Test
    fun `every choice round-trips`() = runBlocking {
        val repository = SettingsRepository(store())
        for (choice in IconBackground.entries) {
            repository.setIconBackground(choice)
            assertThat(repository.iconBackground.first()).isEqualTo(choice)
        }
    }

    @Test
    fun `an unknown stored value decodes to original`() = runBlocking {
        val dataStore = store()
        dataStore.edit { it[SettingsRepository.ICON_BACKGROUND_KEY] = "NEON_FUTURE" }
        assertThat(SettingsRepository(dataStore).iconBackground.first()).isEqualTo(IconBackground.ORIGINAL)
    }

    @Test
    fun `an unreadable store decodes to original`() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("unreadable") }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("unwritable")
        }
        assertThat(SettingsRepository(broken).iconBackground.first()).isEqualTo(IconBackground.ORIGINAL)
    }

    @Test
    fun `the icon background and the home background are independent`() = runBlocking {
        val repository = SettingsRepository(store())
        repository.setIconBackground(IconBackground.DARK)
        repository.setBackground(HomeBackground.IOS6)
        assertThat(repository.iconBackground.first()).isEqualTo(IconBackground.DARK)
        assertThat(repository.background.first()).isEqualTo(HomeBackground.IOS6)
    }
}
