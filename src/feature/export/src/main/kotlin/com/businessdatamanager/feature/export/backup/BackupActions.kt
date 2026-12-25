package com.businessdatamanager.feature.export.backup

import com.businessdatamanager.core.model.record.RestoreMode

internal class BackupActions(
    val setPassword: (String) -> Unit,
    val generatePassword: () -> Unit,
    val create: () -> Unit,
    val cancel: () -> Unit,
    val openSecurity: () -> Unit
)

internal class RestoreActions(
    val choose: () -> Unit,
    val setPassword: (String) -> Unit,
    val unlock: () -> Unit,
    val restore: (RestoreMode) -> Unit,
    val cancel: () -> Unit
)
