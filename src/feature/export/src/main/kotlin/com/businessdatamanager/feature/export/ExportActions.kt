package com.businessdatamanager.feature.export

/** What the export screen calls. */
internal class ExportActions(
    val onChange: (ExportChoices) -> Unit,
    val generatePassword: () -> Unit,
    val create: () -> Unit,
    val confirmNotice: (dontShowAgain: Boolean) -> Unit,
    val dismissNotice: () -> Unit,
    val cancel: () -> Unit,
    val openSecurity: () -> Unit
)

/** What the buttons of a finished file call. */
internal class ShareActions(val share: (ShareChoice) -> Unit, val save: () -> Unit)
