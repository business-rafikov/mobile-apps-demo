package com.businessdatamanager.feature.export

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.l10n.R

/** Nobody knows whether the file must be protected, so none is created (`claude/features/settings.md`). */
@Composable
internal fun SettingsUnreadable() = Failure(missing = null, text = stringResource(R.string.errors_settings_unreadable))
