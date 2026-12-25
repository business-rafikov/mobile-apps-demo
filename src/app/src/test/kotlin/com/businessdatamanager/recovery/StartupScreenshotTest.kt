package com.businessdatamanager.recovery

import android.app.Application
import androidx.compose.runtime.Composable
import com.businessdatamanager.core.crypto.KeyState
import com.businessdatamanager.core.data.recovery.RecoveryStatus
import com.businessdatamanager.core.data.storage.MigrationPhase
import com.businessdatamanager.core.data.storage.MigrationRequest
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.testing.ScreenCapture
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The screens shown instead of the app at start (claude/dev/testing.md). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h640dp-xhdpi")
class StartupScreenshotTest {
    private val capture = ScreenCapture("startup_")

    @Test
    @Config(qualifiers = TALL)
    fun recovery() = capture("recovery") { Recovery() }

    @Test
    @Config(qualifiers = TALL)
    fun recoveryDark() = capture("recovery_dark", night = true) { Recovery() }

    @Test
    @Config(qualifiers = "+ar-ldrtl-w360dp-h1000dp")
    fun recoveryRtl() = capture("recovery_rtl", rtl = true) { Recovery() }

    @Test
    @Config(qualifiers = "+h2200dp")
    fun recoveryFont2x() = capture("recovery_font_2x", fontScale = 2f) { Recovery() }

    @Test
    @Config(qualifiers = "+en-rXA-w360dp-h1300dp")
    fun recoveryPseudo() = capture("recovery_pseudo") { Recovery() }

    @Test
    @Config(qualifiers = TALL)
    fun recoveryOfSecretsOnly() = capture("recovery_secrets") { Recovery(isStorageEncrypted = false) }

    @Test
    @Config(qualifiers = TALL)
    fun recoveryFailed() = capture("recovery_failed") { Recovery(phase = RecoveryPhase.FAILED) }

    @Test
    fun migration() = capture("migration") { Migration() }

    @Test
    fun migrationDark() = capture("migration_dark", night = true) { Migration() }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun migrationRtl() = capture("migration_rtl", rtl = true) { Migration() }

    @Test
    fun migrationFont2x() = capture("migration_font_2x", fontScale = 2f) { Migration() }

    @Test
    @Config(qualifiers = "+en-rXA")
    fun migrationPseudo() = capture("migration_pseudo") { Migration() }

    @Test
    fun migrationFailed() = capture("migration_failed") {
        MigrationFailedScreen(missingBytes = 250_000_000, onContinue = {})
    }

    @Test
    fun migrationUnfinished() = capture("migration_unfinished") { MigrationUnfinishedScreen(onCloseApp = {}) }

    @Test
    fun wipeFailed() = capture("wipe_failed") { WipeFailedScreen(onRetry = {}, onCloseApp = {}) }

    @Test
    fun damagedData() = capture("damaged_data") { DamagedDataScreen(onOpen = {}, onDelete = {}, onCloseApp = {}) }

    @Test
    fun damagedDataRtlFont2x() = capture("damaged_data_rtl_font_2x", rtl = true, fontScale = 2f) {
        DamagedDataScreen(onOpen = null, onDelete = {}, onCloseApp = {})
    }

    @Test
    fun keysUnavailable() = capture("keys_unavailable") { KeysUnavailableScreen(onRetry = {}, onCloseApp = {}) }

    @Composable
    private fun Recovery(isStorageEncrypted: Boolean = true, phase: RecoveryPhase = RecoveryPhase.IDLE) =
        KeyRecoveryScreen(RecoveryStatus(KeyState.CORRUPT, isStorageEncrypted), phase, {}, {}, {})

    @Composable
    private fun Migration() = MigrationScreen(
        request = MigrationRequest(encrypt = true),
        progress = OperationProgress(MigrationPhase.ENCRYPTING, unitsDone = 42, unitsTotal = 100, canCancel = true),
        onCancel = {}
    )

    private companion object {
        /** The whole recovery screen, which scrolls on a phone. */
        const val TALL = "+h1000dp"
    }
}
