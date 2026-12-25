package com.businessdatamanager.security

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import com.businessdatamanager.core.ui.security.DeviceAuthentication
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * @property settings `null` while they load; nothing of the app is shown until then
 * @property locked the app shows its lock screen instead of its content
 * @property lockRemoved App lock was just turned off, because the device has no screen lock anymore
 */
data class AppLockState(
    val settings: SecuritySettings? = null,
    val locked: Boolean = true,
    val lockRemoved: Boolean = false
) {
    /** No screenshots, no preview among the recent apps (claude/features/storage-encryption.md, *Leak prevention*). */
    val isSecret: Boolean get() = settings == null || settings.locksApp || settings.encryptStoredData
}

/**
 * Locks the app at its start and after it was in the background for "Auto-lock after"
 * (claude/features/storage-encryption.md, *App lock*). The time is measured with a clock that also runs while the
 * device sleeps and that the user cannot change.
 */
@Singleton
class AppLock internal constructor(
    private val repository: SecuritySettingsRepository,
    private val diagnostics: Diagnostics,
    private val hasScreenLock: () -> Boolean,
    private val isUnlocking: () -> Boolean,
    private val now: () -> Duration,
    private val scope: CoroutineScope
) : ForegroundCallbacks {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        repository: SecuritySettingsRepository,
        diagnostics: Diagnostics
    ) : this(
        repository = repository,
        diagnostics = diagnostics,
        hasScreenLock = { DeviceAuthentication.isAvailable(context) },
        isUnlocking = { DeviceAuthentication.isOpen },
        now = { SystemClock.elapsedRealtime().milliseconds },
        scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    )

    private val mutableState = MutableStateFlow(AppLockState())
    val state: StateFlow<AppLockState> = mutableState.asStateFlow()

    private var started = 0
    private var leftAt: Duration? = null

    init {
        scope.launch {
            repository.securitySettings.collect { settings ->
                val before = mutableState.value.settings
                // Settings that cannot be read lock the app too: App lock may be on.
                update { copy(settings = settings, locked = settings.locksApp && (before == null || locked)) }
                if (before?.isReadable != true) checkScreenLock()
            }
        }
    }

    fun unlocked() = update { copy(locked = false) }

    fun noticeShown() = update { copy(lockRemoved = false) }

    /** The user has read that the settings were damaged; if this is not stored, the next start says it again. */
    fun resetConfirmed() {
        update { copy(settings = settings?.copy(wereReset = false)) }
        save { repository.confirmReset() }
    }

    override fun onActivityStarted(activity: Activity) {
        started++
        if (started > 1) return
        val away = leftAt?.let { now() - it }
        leftAt = null
        val settings = mutableState.value.settings
        if (settings == null || !settings.locksApp) return
        // The unlock window can itself be what sent the app to the background, but only for a short time.
        val allowed = if (isUnlocking()) maxOf(settings.autoLock.delay, UNLOCK_TIME) else settings.autoLock.delay
        if (away != null && away >= allowed) update { copy(locked = true) }
        checkScreenLock()
    }

    override fun onActivityStopped(activity: Activity) {
        started--
        // A rotated or newly themed screen is not left.
        if (started == 0 && !activity.isChangingConfigurations) leftAt = now()
    }

    /** The user can never be locked out: without a screen lock there is nothing to unlock with. */
    private fun checkScreenLock() {
        val current = mutableState.value.settings
        if (current?.locksApp != true || hasScreenLock()) return
        if (!current.isReadable) {
            update { copy(locked = false) }
            return
        }
        update { copy(settings = settings?.copy(appLock = false), locked = false, lockRemoved = true) }
        save { repository.setAppLock(false) }
    }

    /** What failed is asked or done again at the next start. */
    private fun save(change: suspend () -> Unit) {
        scope.launch { diagnostics.attempt(ERROR_SAVE, CONTEXT, change) }
    }

    private fun update(change: AppLockState.() -> AppLockState) {
        mutableState.value = mutableState.value.change()
    }

    private companion object {
        val UNLOCK_TIME = 1.minutes
        const val ERROR_SAVE = "security.app_lock.save_failed"
        const val CONTEXT = "app.lock"
    }
}
