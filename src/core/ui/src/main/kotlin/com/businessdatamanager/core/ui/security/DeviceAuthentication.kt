package com.businessdatamanager.core.ui.security

import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** The device's own screen lock (claude/features/storage-encryption.md, *App lock*). */
object DeviceAuthentication {
    /**
     * The system's unlock window is open. Before Android 11 it can be an activity of its own, so the app goes to the
     * background although the user has not left it.
     */
    var isOpen: Boolean = false
        internal set

    /** The device has a PIN, pattern or password. */
    fun isAvailable(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}

/**
 * Opens the system's unlock window: fingerprint or face, or the PIN, pattern or password of the device. The system
 * handles failed attempts and lockouts; a cancelled window changes nothing.
 *
 * @param title the localized title of the window
 * @param onSuccess gets the action given to the returned function; also after the activity was recreated meanwhile,
 *   then with `null`
 */
@Composable
fun rememberDeviceAuthentication(title: String, onSuccess: ((() -> Unit)?) -> Unit = { it?.invoke() }): DeviceUnlock {
    val activity = LocalActivity.current as? FragmentActivity
    val succeeded by rememberUpdatedState(onSuccess)
    val unlock = remember(activity, title) { DeviceUnlock(activity, title) { succeeded(it) } }
    DisposableEffect(unlock) {
        onDispose { if (activity?.isChangingConfigurations != true) unlock.abandon() }
    }
    return unlock
}

/** See [rememberDeviceAuthentication]. */
class DeviceUnlock internal constructor(
    private val activity: FragmentActivity?,
    private val title: String,
    private val onSuccess: ((() -> Unit)?) -> Unit
) {
    private var action: (() -> Unit)? = null

    /** Also for a window that was opened before the activity was recreated, whose result comes here. */
    private var isWaiting = DeviceAuthentication.isOpen
    private val prompt = activity?.let { BiometricPrompt(it, ContextCompat.getMainExecutor(it), Callback()) }

    /** Runs [action] after the user has unlocked. */
    fun unlock(action: (() -> Unit)? = null) {
        if (prompt == null) return
        this.action = action
        isWaiting = true
        DeviceAuthentication.isOpen = true
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
                .build()
        )
    }

    /** As [unlock]; a device without a screen lock has nothing to ask for, so [action] runs at once. */
    fun unlockIfAvailable(action: () -> Unit) {
        if (activity != null && DeviceAuthentication.isAvailable(activity)) unlock(action) else action()
    }

    /** Its screen is gone for good, and an activity that is destroyed gets no result of the window anymore. */
    internal fun abandon() {
        if (isWaiting) closed()
    }

    private fun closed() {
        isWaiting = false
        DeviceAuthentication.isOpen = false
    }

    private inner class Callback : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            closed()
            onSuccess(action)
            action = null
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            closed()
            action = null
        }
    }
}
