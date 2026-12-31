package dev.klarheit.launcher.platform

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import dev.klarheit.launcher.dev.AppDiagnostics
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** 008 research R2: the outcome of one Safe unlock. */
enum class SafeAuth {
    /** The person unlocked with a biometric or the device credential. */
    Granted,

    /** Cancelled, failed for good, or interrupted (screen off, app switch, activity gone). */
    Denied,

    /** The device has no screen lock: the Safe opens without a prompt (FR-014). */
    NoLock,
}

/** 008 research R2: asks for the device unlock before the Safe opens. */
fun interface SafeAuthenticator {
    suspend fun authenticate(): SafeAuth
}

/**
 * 008 research R2: the platform [BiometricPrompt] with the device credential allowed, so a
 * PIN, pattern or password always works. Created and used only by `MainActivity` (through
 * `SafeUnlockDriver`), never held by the view model.
 */
class PlatformSafeAuthenticator(private val activity: Activity) : SafeAuthenticator {

    override suspend fun authenticate(): SafeAuth {
        val keyguard = activity.getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isDeviceSecure) return SafeAuth.NoLock

        val builder = BiometricPrompt.Builder(activity).setTitle("Open Safe")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        val prompt = builder.build()

        return suspendCancellableCoroutine { continuation ->
            val cancel = CancellationSignal()
            continuation.invokeOnCancellation { cancel.cancel() }
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (continuation.isActive) continuation.resume(SafeAuth.Granted)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    AppDiagnostics.log("SAFE auth error=$errorCode")
                    if (continuation.isActive) continuation.resume(SafeAuth.Denied)
                }
                // onAuthenticationFailed: one wrong attempt; the prompt stays and lets them retry.
            }
            try {
                prompt.authenticate(cancel, activity.mainExecutor, callback)
            } catch (error: Exception) {
                AppDiagnostics.log("SAFE auth failed to start: ${error.message}")
                if (continuation.isActive) continuation.resume(SafeAuth.Denied)
            }
        }
    }
}
