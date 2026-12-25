package com.businessdatamanager.security

import android.app.Activity
import com.businessdatamanager.core.settings.AutoLock
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.settings.SecuritySettingsRepository
import com.businessdatamanager.core.testing.FakeDiagnostics
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the app locks (claude/features/storage-encryption.md, *App lock*). */
class AppLockTest {
    private class Activity1(private val rotating: Boolean = false) : Activity() {
        override fun isChangingConfigurations(): Boolean = rotating
    }

    private class FakeRepository(initial: SecuritySettings) : SecuritySettingsRepository {
        override val securitySettings = MutableStateFlow(initial)
        var isFull = false

        override suspend fun setEncryptBackups(enabled: Boolean) = Unit

        override suspend fun setAppLock(enabled: Boolean) {
            if (isFull) throw IOException("ENOSPC")
            securitySettings.update { it.copy(appLock = enabled) }
        }

        override suspend fun confirmReset() {
            if (isFull) throw IOException("ENOSPC")
            securitySettings.update { it.copy(wereReset = false) }
        }

        override suspend fun setAutoLock(value: AutoLock) = securitySettings.update { it.copy(autoLock = value) }

        override suspend fun disallowEncryption() = Unit
    }

    private var now = Duration.ZERO
    private var hasScreenLock = true
    private var isUnlocking = false

    private val diagnostics = FakeDiagnostics()

    private fun lock(repository: FakeRepository) = AppLock(
        repository,
        diagnostics,
        { hasScreenLock },
        { isUnlocking },
        { now },
        CoroutineScope(Dispatchers.Unconfined)
    )

    private fun AppLock.leaveFor(time: Duration, activity: Activity = Activity1()) {
        onActivityStopped(activity)
        now += time
        onActivityStarted(activity)
    }

    @Test
    fun theAppStartsLockedOnlyWithAppLock() {
        assertTrue(lock(FakeRepository(SecuritySettings(appLock = true))).state.value.locked)
        assertFalse(lock(FakeRepository(SecuritySettings())).state.value.locked)
    }

    @Test
    fun turningAppLockOnDoesNotLockTheOpenApp() {
        val repository = FakeRepository(SecuritySettings())
        val lock = lock(repository)
        repository.securitySettings.value = SecuritySettings(appLock = true)
        assertFalse(lock.state.value.locked)
        assertTrue(lock.state.value.isSecret)
    }

    @Test
    fun theAppLocksAfterTheChosenTimeInTheBackground() {
        val repository = FakeRepository(SecuritySettings(appLock = true))
        val lock = lock(repository)
        lock.onActivityStarted(Activity1())
        lock.unlocked()
        lock.leaveFor(59.seconds)
        assertFalse(lock.state.value.locked)
        lock.leaveFor(1.minutes)
        assertTrue(lock.state.value.locked)

        lock.unlocked()
        repository.securitySettings.update { it.copy(autoLock = AutoLock.IMMEDIATELY) }
        lock.leaveFor(Duration.ZERO, Activity1(rotating = true))
        assertFalse("a rotation is not leaving", lock.state.value.locked)
        isUnlocking = true
        lock.leaveFor(5.seconds)
        assertFalse("the system's unlock window is not leaving", lock.state.value.locked)
        lock.leaveFor(1.minutes)
        assertTrue("left with the unlock window open", lock.state.value.locked)
        lock.unlocked()
        isUnlocking = false
        lock.leaveFor(Duration.ZERO)
        assertTrue(lock.state.value.locked)
    }

    @Test
    fun aRemovedScreenLockTurnsAppLockOffWithANotice() {
        val repository = FakeRepository(SecuritySettings(appLock = true))
        val lock = lock(repository)
        lock.onActivityStarted(Activity1())
        hasScreenLock = false
        lock.leaveFor(1.seconds)
        assertFalse(repository.securitySettings.value.appLock)
        assertFalse(lock.state.value.locked)
        assertTrue(lock.state.value.lockRemoved)
        lock.noticeShown()
        assertFalse(lock.state.value.lockRemoved)

        assertFalse(lock(FakeRepository(SecuritySettings(appLock = true))).state.value.locked)
    }

    @Test
    fun unreadableSettingsLockTheAppUntilTheyAreKnown() {
        val repository = FakeRepository(SecuritySettings(isReadable = false))
        val lock = lock(repository)
        assertTrue(lock.state.value.locked)
        assertTrue(lock.state.value.isSecret)
        lock.onActivityStarted(Activity1())
        lock.unlocked()
        lock.leaveFor(1.minutes)
        assertTrue(lock.state.value.locked)

        repository.securitySettings.value = SecuritySettings()
        assertFalse(lock.state.value.locked)

        hasScreenLock = false
        val without = lock(FakeRepository(SecuritySettings(isReadable = false)))
        assertFalse("nobody is locked out", without.state.value.locked)
        assertFalse(without.state.value.lockRemoved)
    }

    @Test
    fun aSettingThatCannotBeSavedIsOnlyReported() {
        hasScreenLock = false
        val repository = FakeRepository(SecuritySettings(appLock = true, wereReset = true)).apply { isFull = true }
        val lock = lock(repository)
        assertFalse(lock.state.value.locked)
        assertTrue(lock.state.value.lockRemoved)
        lock.resetConfirmed()
        assertEquals(false, lock.state.value.settings?.wereReset)
        assertEquals(2, diagnostics.codes.size)
        assertTrue("asked again at the next start", repository.securitySettings.value.wereReset)
    }

    @Test
    fun theWindowIsSecretWithAppLockOrEncryptedData() {
        assertTrue("until the settings are known", AppLockState().isSecret)
        assertEquals(false, AppLockState(SecuritySettings(allowEncryption = true)).isSecret)
        assertTrue(AppLockState(SecuritySettings(appLock = true)).isSecret)
        assertTrue(AppLockState(SecuritySettings(allowEncryption = true, encryptStoredData = true)).isSecret)
    }
}
