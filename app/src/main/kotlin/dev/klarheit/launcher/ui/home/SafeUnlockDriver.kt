package dev.klarheit.launcher.ui.home

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import dev.klarheit.launcher.platform.SafeAuth
import dev.klarheit.launcher.platform.SafeAuthenticator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 008 research R2 (Ownership): runs the Safe unlock for the activity that owns it, so the view
 * model never holds an Activity. `MainActivity` passes the platform prompt; `SafeFlowTest`
 * passes a fake.
 *
 * - It watches `state.safeUnlocking` in [owner]'s `lifecycleScope` with no STARTED gating: on
 *   API 29 the credential screen is a separate activity that stops the launcher, and stopping
 *   must not cancel the unlock.
 * - It starts [authenticator] only when `safeUnlocking` turns from false to true, and reports
 *   the outcome with `onSafeAuthResult`, or `Denied` if [owner] is destroyed first.
 * - It calls `onHomeHidden()` on every `ON_STOP` (FR-014a), which closes an open Safe.
 */
class SafeUnlockDriver(
    owner: LifecycleOwner,
    private val viewModel: HomeViewModel,
    private val authenticator: SafeAuthenticator,
) {
    init {
        owner.lifecycleScope.launch {
            var previous = false
            viewModel.state.map { it.safeUnlocking }.distinctUntilChanged().collect { unlocking ->
                if (unlocking && !previous) launch { runUnlock() }
                previous = unlocking
            }
        }
        owner.lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) viewModel.onHomeHidden()
            },
        )
    }

    private suspend fun runUnlock() {
        val result = try {
            authenticator.authenticate()
        } catch (cancelled: CancellationException) {
            viewModel.onSafeAuthResult(SafeAuth.Denied)
            throw cancelled
        } catch (error: Exception) {
            SafeAuth.Denied
        }
        viewModel.onSafeAuthResult(result)
    }
}
