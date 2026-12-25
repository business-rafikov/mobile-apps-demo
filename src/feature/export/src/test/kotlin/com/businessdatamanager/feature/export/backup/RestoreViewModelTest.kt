package com.businessdatamanager.feature.export.backup

import android.net.Uri
import android.os.Looper
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.export.backup.RestoreController
import com.businessdatamanager.core.export.backup.RestoreState
import com.businessdatamanager.core.model.record.RestoreMode
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class RestoreViewModelTest {
    private val restores = FakeRestores()
    private val vm = RestoreViewModel(RuntimeEnvironment.getApplication(), restores, LongOperations())

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    /** The view model outlives the screen when the device is rotated. */
    @Test
    fun theTypedPasswordIsKeptUntilItIsUsed() {
        vm.setPassword("secret")
        idle()
        assertEquals("secret", vm.state.value.password)
        vm.unlock()
        idle()
        assertEquals(listOf("secret"), restores.passwords)
        assertEquals("", vm.state.value.password)
    }

    @Test
    fun anotherBackupStartsWithoutTheTypedPassword() {
        vm.setPassword("secret")
        vm.open(Uri.EMPTY)
        idle()
        assertEquals("", vm.state.value.password)
    }
}

private class FakeRestores : RestoreController {
    val passwords = mutableListOf<String>()
    override val state = MutableStateFlow<RestoreState>(RestoreState.Idle())

    override fun open(source: () -> InputStream?) = Unit

    override fun unlock(password: CharArray) {
        passwords += password.concatToString()
    }

    override fun restore(mode: RestoreMode) = Unit

    override fun cancel() = Unit

    override fun close() = Unit
}
