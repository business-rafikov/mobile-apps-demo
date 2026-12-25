package com.businessdatamanager.feature.export.backup

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import com.businessdatamanager.core.export.backup.BackupFile
import com.businessdatamanager.core.export.backup.BackupPhase
import com.businessdatamanager.core.export.backup.BackupState
import com.businessdatamanager.core.export.backup.RestorePhase
import com.businessdatamanager.core.export.backup.RestoreProblem
import com.businessdatamanager.core.export.backup.RestoreState
import com.businessdatamanager.core.model.progress.OperationProgress
import com.businessdatamanager.core.model.record.RestoreMode
import com.businessdatamanager.core.share.ShareApps
import com.businessdatamanager.core.testing.ScreenCapture
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import com.businessdatamanager.feature.export.ShareActions
import com.businessdatamanager.feature.export.ShareUiState
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The backup and restore screens in their states (claude/dev/testing.md); the values are generated. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class BackupScreenshotTest {
    private val capture = ScreenCapture("")

    @get:Rule
    val compose = createComposeRule()

    private val checked by lazy {
        RestoreState.Checked(LocalDateTime.of(2026, 12, 23, 9, 0).atZone(ZoneId.systemDefault()).toInstant())
    }

    @Test
    fun plain() = capture("backup_plain") { Backup(BackupUiState(encrypt = false)) }

    @Test
    fun blocked() = capture("backup_blocked_dark", night = true) {
        Backup(BackupUiState(encrypt = false, isBlocked = true))
    }

    @Test
    fun password() = capture("backup_password") { Backup(BackupUiState(encrypt = true, password = "Sample12")) }

    @Test
    fun running() = capture("backup_running") {
        Backup(BackupUiState(run = BackupState.Running(OperationProgress(BackupPhase.ATTACHMENTS, 42, 100, true))))
    }

    @Test
    fun ready() = capture("backup_ready") {
        val backup = BackupFile(File("sample_backup.zip"), isEncrypted = false)
        Backup(BackupUiState(encrypt = false, run = BackupState.Ready(backup)))
    }

    @Test
    fun choose() = capture("restore_failed") { Restore(RestoreState.Idle(RestoreProblem.NOT_A_BACKUP)) }

    @Test
    fun wrongPassword() = capture("restore_password") { Restore(RestoreState.NeedsPassword(isWrong = true)) }

    @Test
    fun mode() = capture("restore_mode") { Restore(checked) }

    @Test
    fun modeRtl() = capture("restore_mode_rtl", rtl = true) { Restore(checked) }

    @Test
    fun modeLargestFont() = capture("restore_mode_font_2x", fontScale = 2f) { Restore(checked) }

    @Test
    fun finishing() = capture("restore_running") {
        Restore(RestoreState.Running(OperationProgress(RestorePhase.ATTACHMENTS, 60, 100, canCancel = true)))
    }

    @Test
    fun done() = capture("restore_done") { Restore(RestoreState.Done(droppedLinks = 2)) }

    @Test
    fun confirmReplace() {
        compose.setContent { BusinessDataManagerTheme { ConfirmRestore(RestoreMode.REPLACE, {}, {}) } }
        captureScreenRoboImage("src/test/screenshots/restore_confirm.png")
    }

    @Composable
    private fun Backup(state: BackupUiState) = BackupScreen(
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = state,
        actions = BackupActions({}, {}, {}, {}, {}),
        share = ShareUiState(ShareApps(hasEmail = true)),
        shareActions = ShareActions({}, {})
    )

    @Composable
    private fun Restore(state: RestoreState) = RestoreScreen(
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        state = RestoreUiState(run = state),
        actions = RestoreActions({}, {}, {}, {}, {})
    )

    @Test
    fun reminder() = capture("backup_reminder") { BackupReminderCard({}, {}) }

    @Test
    fun reminderDark() = capture("backup_reminder_dark", night = true) { BackupReminderCard({}, {}) }

    @Test
    fun reminderFont2x() = capture("backup_reminder_font_2x", fontScale = 2f) { BackupReminderCard({}, {}) }
}
