package dev.klarheit.launcher.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.HomeBackground
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** 005 data-model.md §1 HomeBackground.value persistence, on an injected temp-file store. */
class SettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After
    fun tearDown() = scope.cancel()

    private fun store() = PreferenceDataStoreFactory.create(scope = scope) {
        tempFolder.newFile("settings.preferences_pb")
    }

    @Test
    fun `a fresh store defaults to black`() = runBlocking {
        assertThat(SettingsRepository(store()).background.first()).isEqualTo(HomeBackground.BLACK)
    }

    @Test
    fun `ios6 and ios4 round-trip`() = runBlocking {
        val repository = SettingsRepository(store())
        repository.setBackground(HomeBackground.IOS6)
        assertThat(repository.background.first()).isEqualTo(HomeBackground.IOS6)
        repository.setBackground(HomeBackground.IOS4)
        assertThat(repository.background.first()).isEqualTo(HomeBackground.IOS4)
    }

    @Test
    fun `an unknown stored value decodes to black`() = runBlocking {
        val dataStore = store()
        dataStore.edit { it[SettingsRepository.BACKGROUND_KEY] = "IOS7_FUTURE" }
        assertThat(SettingsRepository(dataStore).background.first()).isEqualTo(HomeBackground.BLACK)
    }
}
