package com.businessdatamanager.whole

import androidx.compose.ui.test.hasText
import com.businessdatamanager.core.data.storage.StorageEncryptionState
import com.businessdatamanager.core.l10n.R
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.robolectric.RuntimeEnvironment

/** The Keystore fails at start (claude/features/storage-encryption.md, *Key states*). */
@HiltAndroidTest
class KeystoreFailureTest : WholeAppTest() {
    @Inject
    lateinit var storage: StorageEncryptionState

    @Test
    fun withoutEncryptedDataTheAppOpensAnyway() {
        keystore.isFailing = true
        openAfterOnboarding()
    }

    @Test
    fun encryptedDataIsOfferedForDeletionOnlyAfterSeveralTries() {
        runBlocking { storage.setEncrypted(true) }
        // Without its key files the app would know that the keys are gone.
        RuntimeEnvironment.getApplication().noBackupFilesDir.resolve("crypto/keys.complete").apply {
            parentFile?.mkdirs()
            createNewFile()
        }
        keystore.isFailing = true
        app.open()
        app.waitForText(R.string.security_recovery_title)
        val delete = hasText(OpenedApp.string(R.string.security_recovery_delete))
        compose.onNode(delete).assertDoesNotExist()
        app.tap(R.string.common_action_retry)
        app.waitUntil {
            compose.onAllNodes(delete).fetchSemanticsNodes().isNotEmpty().also { isShown ->
                if (!isShown) app.tap(R.string.common_action_retry)
            }
        }
        app.waitForText(R.string.security_recovery_delete)
        app.waitForText(R.string.common_action_retry)
    }
}
