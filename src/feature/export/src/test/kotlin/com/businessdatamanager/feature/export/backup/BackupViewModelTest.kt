package com.businessdatamanager.feature.export.backup

import android.net.Uri
import android.os.Looper
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.export.LongOperation
import com.businessdatamanager.core.export.LongOperations
import com.businessdatamanager.core.export.backup.BackupFile
import com.businessdatamanager.core.export.backup.BackupState
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.SecuritySettings
import com.businessdatamanager.core.share.SaveResult
import com.businessdatamanager.core.share.ShareTexts
import com.businessdatamanager.feature.export.ExportPassword
import com.businessdatamanager.feature.export.FakeExportSettings
import com.businessdatamanager.feature.export.FakeSharer
import com.businessdatamanager.feature.export.ShareChoice
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BackupViewModelTest {
    private val context = RuntimeEnvironment.getApplication()
    private val backups = FakeBackups()
    private val operations = LongOperations()
    private val settings = FakeSecuritySettings(encryptBackups = true)

    private fun viewModel() = BackupViewModel(backups, settings, operations).also { idle() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun anEncryptedBackupNeedsALongPasswordThatIsNotKept() {
        val vm = viewModel()
        vm.setPassword("short")
        idle()
        assertFalse(vm.state.value.canCreate)
        vm.create()
        vm.generatePassword()
        idle()
        val generated = vm.state.value.password
        assertTrue(generated.length > ExportPassword.MIN_LENGTH)
        vm.create()
        idle()

        assertEquals(listOf<String?>(generated), backups.started)
        assertEquals("", vm.state.value.password)
    }

    @Test
    fun nothingIsBackedUpWhileTheSettingsCannotBeRead() {
        val vm = viewModel()
        settings.securitySettings.value = SecuritySettings(isReadable = false)
        idle()
        assertFalse(vm.state.value.canCreate)
        vm.create()
        idle()
        assertTrue(backups.started.isEmpty())
    }

    @Test
    fun aPlainBackupHasNoPassword() = runBlocking {
        settings.setEncryptBackups(false)
        val vm = viewModel()
        vm.create()
        idle()

        assertEquals(listOf<String?>(null), backups.started)
    }

    @Test
    fun anotherOperationBlocksTheBackup() {
        val vm = viewModel()
        vm.setPassword("long enough")
        operations.start(LongOperation.EXPORT)
        idle()
        assertTrue(vm.state.value.isBlocked)
        assertFalse(vm.state.value.canCreate)
        operations.end(LongOperation.EXPORT)
        idle()
        assertTrue(vm.state.value.canCreate)
    }

    @Test
    fun theFinishedBackupIsSharedAsABackup() {
        val sharer = FakeSharer()
        backups.state.value = BackupState.Ready(BackupFile(File("sample_backup.zip"), isEncrypted = true))
        val export = FakeExportSettings(ExportSettings(emailRecipient = "name@example.com"))
        val vm = BackupShareViewModel(backups, export, ShareTexts(context, R.string.data_backup_create), sharer)
        vm.share(context, ShareChoice.Email)
        idle()

        val shared = checkNotNull(sharer.calls.single().second)
        assertEquals(SharedItemKind.BACKUP, shared.kind)
        assertTrue(shared.isEncrypted)
        assertNull(shared.message.body)
        assertNull(shared.exportId)
        assertEquals("name@example.com", shared.message.recipient)

        sharer.saved = SaveResult.EXPIRED
        vm.save(Uri.EMPTY)
        idle()
        assertEquals(BackupState.Idle, backups.state.value)
    }
}
