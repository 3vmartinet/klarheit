package dev.klarheit.launcher.data

import dev.klarheit.launcher.data.source.InstalledAppsSource
import dev.klarheit.launcher.data.source.ProfileLockedException
import dev.klarheit.launcher.dev.AppDiagnostics
import dev.klarheit.launcher.model.InstalledApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class InstalledAppsState(
    val apps: List<InstalledApp> = emptyList(),
    val isLoading: Boolean = true,
    val hasLoaded: Boolean = false,
    val error: String? = null,
)

/** Deduplicated installed apps with change tracking and locked-profile resilience. */
class InstalledAppsRepository(private val source: InstalledAppsSource) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(InstalledAppsState())
    val state: StateFlow<InstalledAppsState> = _state.asStateFlow()

    private var collector: Job? = null

    fun start() {
        if (collector != null) return
        collector = scope.launch {
            refresh()
            source.changes().collectLatest { refresh() }
        }
    }

    suspend fun refresh() {
        mutex.withLock {
            runCatching { source.installedApps() }
                .onSuccess { apps ->
                    val deduplicated = apps
                        .distinctBy { it.key }
                        .sortedWith(compareBy({ it.label.lowercase() }, { it.key.packageName }))
                    _state.value = InstalledAppsState(
                        apps = deduplicated,
                        isLoading = false,
                        hasLoaded = true,
                    )
                    AppDiagnostics.log("Installed apps loaded: ${deduplicated.size}")
                }
                .onFailure { error ->
                    if (error is ProfileLockedException) {
                        AppDiagnostics.log("Keeping previous apps: ${error.message}")
                    } else {
                        AppDiagnostics.log("Installed-app refresh failed: ${error.message}")
                    }
                    _state.value = _state.value.copy(
                        isLoading = false,
                        error = error.message,
                    )
                }
        }
    }
}
