package com.businessdatamanager.feature.settings

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.settings.AutoLock
import java.util.Locale

/** The Security section: the only place for encryption settings (`claude/features/storage-encryption.md`). */
internal class SecurityEntries(
    private val context: Context,
    private val locale: Locale,
    private val state: SettingsState,
    private val actions: SettingsActions
) {
    private val security = state.security.settings

    fun group() = SettingGroup(
        title = text(R.string.security_title),
        entries = encryption() + password() + appLock(),
        explanation = text(R.string.security_device_hint),
        isSecurity = true
    )

    /** Why the stored data cannot be encrypted or decrypted now; `null` = it can. */
    private val busy = text(R.string.data_operation_running).takeIf { state.security.isBusy }

    private fun encryption(): List<SettingEntry> = listOf(
        SettingEntry.Toggle(
            text(R.string.security_allow),
            security.allowEncryption,
            enabled = busy == null || !security.allowEncryption,
            hint = busy.takeIf { security.allowEncryption },
            onChange = actions.security.allowEncryption
        ),
        needsEncryption(
            R.string.security_stored,
            security.encryptStoredData,
            hint = busy,
            enabled = busy == null,
            onChange = actions.security.encryptStoredData
        ),
        needsEncryption(R.string.security_files, state.export.encryptFiles) { value ->
            actions.updateExport { it.copy(encryptFiles = value) }
        },
        needsEncryption(
            R.string.security_backups,
            security.encryptBackups,
            onChange = actions.security.encryptBackups
        )
    )

    private fun password(): List<SettingEntry> {
        val saved = state.security.hasSavedPassword
        val remember = needsEncryption(
            R.string.security_remember,
            state.export.rememberPassword,
            hint = text(R.string.security_password_hint).takeIf { saved && !security.appLock },
            onChange = actions.security.rememberPassword
        )
        val forget = SettingEntry.Action(text(R.string.security_forget), actions.security.forgetPassword)
        return if (saved) listOf(remember, forget) else listOf(remember)
    }

    private fun appLock(): List<SettingEntry> {
        val canLock = state.security.hasScreenLock
        val lock = SettingEntry.Toggle(
            text(R.string.security_app_lock),
            security.appLock,
            enabled = canLock,
            hint = text(R.string.security_screen_lock_hint).takeUnless { canLock },
            onChange = actions.security.appLock
        )
        if (!canLock) {
            val open = text(R.string.capture_microphone_settings)
            return listOf(lock, SettingEntry.Action(open, actions.security.openScreenLockSettings))
        }
        val options = AutoLock.entries.map { value ->
            Option(label(value), value == security.autoLock) { actions.security.autoLock(value) }
        }
        return listOf(
            lock,
            SettingEntry.Value(
                text(R.string.security_auto_lock),
                label(security.autoLock),
                SettingEditor.Options(options)
            )
        )
    }

    private fun needsEncryption(
        name: Int,
        checked: Boolean,
        hint: String? = null,
        enabled: Boolean = true,
        onChange: (Boolean) -> Unit
    ) = SettingEntry.Toggle(
        text(name),
        checked,
        enabled = security.allowEncryption && enabled,
        hint = if (security.allowEncryption) {
            hint
        } else {
            context.getString(R.string.security_allow_first, text(R.string.security_allow))
        },
        onChange = onChange
    )

    private fun label(value: AutoLock): String = if (value == AutoLock.IMMEDIATELY) {
        text(R.string.security_auto_lock_now)
    } else {
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE)
            .format(Measure(value.delay.inWholeMinutes, MeasureUnit.MINUTE))
    }

    private fun text(id: Int) = context.getString(id)
}
