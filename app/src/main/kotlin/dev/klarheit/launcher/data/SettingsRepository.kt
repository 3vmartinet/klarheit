package dev.klarheit.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.HomeBackground
import dev.klarheit.launcher.model.IconBackground
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * User settings (005 data-model.md §1): the home background and (011) the icon background. The store
 * is injectable so tests use an isolated temp file; production uses `settings`.
 */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.settingsDataStore)

    private val preferences: Flow<Preferences> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                AppDiagnostics.log("Settings read failed: ${error.message}")
                emit(emptyPreferences())
            } else {
                throw error
            }
        }

    val background: Flow<HomeBackground> = preferences
        .map { preferences -> HomeBackground.fromStored(preferences[BACKGROUND_KEY]) }

    /** 011 research R1: missing, unknown or unreadable values are Original. */
    val iconBackground: Flow<IconBackground> = preferences
        .map { preferences -> IconBackground.fromStored(preferences[ICON_BACKGROUND_KEY]) }

    suspend fun setBackground(background: HomeBackground) {
        dataStore.edit { preferences -> preferences[BACKGROUND_KEY] = background.name }
    }

    suspend fun setIconBackground(choice: IconBackground) {
        dataStore.edit { preferences -> preferences[ICON_BACKGROUND_KEY] = choice.name }
    }

    companion object {
        val BACKGROUND_KEY = stringPreferencesKey("home_background")
        val ICON_BACKGROUND_KEY = stringPreferencesKey("icon_background")
    }
}
