package dev.klarheit.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.klarheit.launcher.BuildConfig
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutDecodeResult
import dev.klarheit.launcher.layout.LayoutMigration
import androidx.datastore.preferences.core.MutablePreferences
import java.security.MessageDigest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

private val Context.layoutDataStore: DataStore<Preferences> by preferencesDataStore(name = "layout")

data class StoredLayout(
    val layout: HomeLayout,
    val migrated: Boolean = false,
    val readOnly: Boolean = false,
)

sealed interface LayoutLoad {
    data object Loading : LayoutLoad

    data object Missing : LayoutLoad

    data class Ready(val stored: StoredLayout) : LayoutLoad
}

/**
 * Persists the home layout. The store is injectable so JVM tests can use an
 * isolated temp-file DataStore (005 T051); production uses the `layout` file.
 */
class LayoutRepository(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.layoutDataStore)

    private val mutex = Mutex()

    @Volatile
    private var writesLocked = false

    @Volatile
    private var writesUnlocked = false

    val load: Flow<LayoutLoad> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                AppDiagnostics.log("DataStore read failed: ${error.message}")
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences ->
            val raw = preferences[LAYOUT_KEY]
            when {
                raw == null -> LayoutLoad.Missing
                else -> when (val decoded = LayoutMigration.decode(raw)) {
                    LayoutDecodeResult.Empty -> LayoutLoad.Missing

                    is LayoutDecodeResult.Supported -> {
                        writesLocked = false
                        LayoutLoad.Ready(StoredLayout(decoded.layout, migrated = decoded.migrated))
                    }

                    is LayoutDecodeResult.NewerVersion -> {
                        writesLocked = true
                        AppDiagnostics.log(
                            "Layout snapshot version is newer than supported; keeping it read-only",
                        )
                        LayoutLoad.Ready(
                            StoredLayout(HomeLayout.empty(), readOnly = true),
                        )
                    }

                    is LayoutDecodeResult.Corrupt -> {
                        AppDiagnostics.log("Corrupt layout snapshot: ${decoded.message}")
                        backupCorrupt(raw)
                        LayoutLoad.Missing
                    }
                }
            }
        }

    /** Reset the read-only state after the user deliberately changes the layout. */
    suspend fun unlockWrites() {
        writesUnlocked = true
    }

    suspend fun save(layout: HomeLayout, userInitiated: Boolean = false) {
        if (writesLocked && !(userInitiated && writesUnlocked)) return
        mutex.withLock {
            dataStore.edit { preferences ->
                dropStaleCopy(preferences)
                val encoded = LayoutMigration.encode(layout, BuildConfig.VERSION_NAME)
                preferences[LAYOUT_KEY] = encoded
                if (userInitiated) {
                    // 007 FR-011: a person-made change ends the Undo Reset window.
                    preferences.remove(PRE_RESET_KEY)
                    preferences.remove(PRE_RESET_FINGERPRINT_KEY)
                } else if (preferences[PRE_RESET_KEY] != null) {
                    // A system reconcile keeps the window; the copy follows the new layout.
                    preferences[PRE_RESET_FINGERPRINT_KEY] = fingerprint(encoded)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 007 Reset / Undo Reset (research R4, data-model `PreResetSnapshot`)
    // ------------------------------------------------------------------

    /**
     * True while a valid pre-reset copy exists: it decodes as a supported version and its
     * fingerprint matches the stored layout. A bad or stale copy is removed, except while the
     * stored layout is a newer version (read-only store), which is never written by a read.
     */
    val hasPreReset: Flow<Boolean> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { preferences ->
            val raw = preferences[PRE_RESET_KEY] ?: return@map false
            if (isNewerVersion(preferences[LAYOUT_KEY])) return@map false
            if (validCopy(preferences) != null) return@map true
            runCatching {
                mutex.withLock {
                    dataStore.edit { current ->
                        // Re-check inside the edit: never remove a copy written meanwhile.
                        if (current[PRE_RESET_KEY] == raw && !isNewerVersion(current[LAYOUT_KEY]) &&
                            validCopy(current) == null
                        ) {
                            current.remove(PRE_RESET_KEY)
                            current.remove(PRE_RESET_FINGERPRINT_KEY)
                        }
                    }
                }
            }
            false
        }

    /** Writes the reset [layout] together with the [previous] layout as the undo copy. */
    suspend fun resetTo(previous: HomeLayout, layout: HomeLayout) {
        if (writesLocked && !writesUnlocked) return
        mutex.withLock {
            dataStore.edit { preferences ->
                val encoded = LayoutMigration.encode(layout, BuildConfig.VERSION_NAME)
                preferences[LAYOUT_KEY] = encoded
                preferences[PRE_RESET_KEY] = LayoutMigration.encode(previous, BuildConfig.VERSION_NAME)
                preferences[PRE_RESET_FINGERPRINT_KEY] = fingerprint(encoded)
            }
        }
    }

    /** The pre-reset layout, or null when there is none or it is bad or stale. Removes nothing. */
    suspend fun readPreReset(): HomeLayout? = runCatching { validCopy(dataStore.data.first()) }.getOrNull()

    /**
     * Saves the restored [layout] and removes the copy in one write. Returns false, and writes
     * no layout, when the store is locked or the copy turned out stale inside the write.
     */
    suspend fun undoTo(layout: HomeLayout): Boolean {
        if (writesLocked && !writesUnlocked) return false
        var written = false
        mutex.withLock {
            dataStore.edit { preferences ->
                if (dropStaleCopy(preferences) || preferences[PRE_RESET_KEY] == null) return@edit
                preferences[LAYOUT_KEY] = LayoutMigration.encode(layout, BuildConfig.VERSION_NAME)
                preferences.remove(PRE_RESET_KEY)
                preferences.remove(PRE_RESET_FINGERPRINT_KEY)
                written = true
            }
        }
        return written
    }

    private fun validCopy(preferences: Preferences): HomeLayout? {
        val raw = preferences[PRE_RESET_KEY] ?: return null
        val layoutRaw = preferences[LAYOUT_KEY] ?: return null
        if (preferences[PRE_RESET_FINGERPRINT_KEY] != fingerprint(layoutRaw)) return null
        return (LayoutMigration.decode(raw) as? LayoutDecodeResult.Supported)?.layout
    }

    /** Removes a stale or bad copy (not on a newer-version store). Returns true when it did. */
    private fun dropStaleCopy(preferences: MutablePreferences): Boolean {
        if (preferences[PRE_RESET_KEY] == null && preferences[PRE_RESET_FINGERPRINT_KEY] == null) return false
        if (isNewerVersion(preferences[LAYOUT_KEY])) return false
        if (validCopy(preferences) != null) return false
        preferences.remove(PRE_RESET_KEY)
        preferences.remove(PRE_RESET_FINGERPRINT_KEY)
        return true
    }

    private fun isNewerVersion(raw: String?): Boolean =
        raw != null && LayoutMigration.decode(raw) is LayoutDecodeResult.NewerVersion

    private suspend fun backupCorrupt(raw: String) {
        mutex.withLock {
            dataStore.edit { preferences ->
                preferences[CORRUPT_KEY] = raw
                preferences.remove(LAYOUT_KEY)
            }
        }
    }

    companion object {
        /** SHA-256 (hex) of the exact UTF-8 bytes written; never of a re-encode. */
        fun fingerprint(encoded: String): String =
            MessageDigest.getInstance("SHA-256").digest(encoded.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        val LAYOUT_KEY = stringPreferencesKey("layout_snapshot")
        val CORRUPT_KEY = stringPreferencesKey("layout_backup_corrupt")
        val PRE_RESET_KEY = stringPreferencesKey("pre_reset_snapshot")
        val PRE_RESET_FINGERPRINT_KEY = stringPreferencesKey("pre_reset_layout_fingerprint")
    }
}
