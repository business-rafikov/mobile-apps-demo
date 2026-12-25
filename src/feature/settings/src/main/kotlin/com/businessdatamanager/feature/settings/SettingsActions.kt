package com.businessdatamanager.feature.settings

import com.businessdatamanager.core.settings.AutoLock
import com.businessdatamanager.core.settings.BackupReminder
import com.businessdatamanager.core.settings.CleanupInterval
import com.businessdatamanager.core.settings.ExportSettings
import com.businessdatamanager.core.settings.IconStyle
import com.businessdatamanager.core.settings.ThemeMode
import com.businessdatamanager.feature.settings.about.AboutActions
import java.time.Period
import java.util.Currency

/** What the entries of the Settings page change. */
internal class SettingsActions(
    /** `null` = System default. */
    val setLanguage: (String?) -> Unit,
    val setTheme: (ThemeMode) -> Unit,
    val setIconStyle: (IconStyle) -> Unit,
    /** `null` = System default. */
    val setRegion: (String?) -> Unit,
    val setCurrency: (Currency) -> Unit,
    val setFoldDiacritics: (Boolean) -> Unit,
    val updateExport: ((ExportSettings) -> ExportSettings) -> Unit,
    val security: SecurityActions,
    val data: DataActions,
    val about: AboutActions,
    val domain: DomainSettingActions
)

/** What the Data entries do; what deletes records only asks for its new value here. */
internal class DataActions(
    /** `null` = forever. */
    val keepRecords: (Period?) -> Unit,
    val cleanupInterval: (CleanupInterval) -> Unit,
    val deleteExpiredTasks: (Boolean) -> Unit,
    val backupReminder: (BackupReminder) -> Unit,
    val openBackup: () -> Unit,
    val openRestore: () -> Unit,
    val openHistory: () -> Unit,
    val deleteAll: () -> Unit
)

/** What the Security entries do; the switches that need a confirmation only ask for their new value here. */
internal class SecurityActions(
    val allowEncryption: (Boolean) -> Unit,
    val encryptStoredData: (Boolean) -> Unit,
    val encryptBackups: (Boolean) -> Unit,
    val rememberPassword: (Boolean) -> Unit,
    val forgetPassword: () -> Unit,
    val appLock: (Boolean) -> Unit,
    val autoLock: (AutoLock) -> Unit,
    val openScreenLockSettings: () -> Unit
)
