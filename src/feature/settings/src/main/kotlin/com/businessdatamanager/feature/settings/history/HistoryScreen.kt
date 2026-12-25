package com.businessdatamanager.feature.settings.history

import android.content.pm.PackageManager
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.locale.formattingLocale
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Settings → Data → Exported and shared files, read-only (`claude/features/sharing.md`, *History page*).
 *
 * @param entries `null` while they load
 */
@Composable
internal fun HistoryScreen(
    entries: List<HistoryEntry>?,
    navigation: SectionNavigation,
    zone: ZoneId = ZoneId.systemDefault()
) = SectionScaffold(stringResource(R.string.sharing_history_title), navigation) { padding ->
    when {
        entries == null -> LoadingState(Modifier.padding(padding))

        entries.isEmpty() ->
            Text(stringResource(R.string.sharing_history_empty), Modifier.padding(padding).padding(16.dp))

        else -> {
            val locale = formattingLocale()
            val time = remember(locale, zone) {
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                    .withLocale(locale)
                    .withZone(zone)
            }
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                item {
                    Text(
                        stringResource(R.string.sharing_history_note),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                items(entries, key = { it.id }) { entry -> Entry(entry, time.format(entry.at)) }
            }
        }
    }
}

@Composable
private fun Entry(entry: HistoryEntry, time: String) = ListItem(
    overlineContent = { Text(time) },
    headlineContent = { Text(stringResource(entry.label)) },
    supportingContent = {
        Column {
            Text(targetName(entry))
            entry.records?.let { Text(stringResource(R.string.export_count, it)) }
            entry.sizeBytes?.let { Text(Formatter.formatShortFileSize(LocalContext.current, it)) }
            val encrypted = if (entry.isEncrypted) R.string.form_boolean_yes else R.string.form_boolean_no
            Text(
                stringResource(
                    R.string.records_list_field,
                    stringResource(R.string.sharing_history_encrypted),
                    stringResource(encrypted)
                )
            )
        }
    }
)

/** What the user did, named like the button or format they chose. */
private val HistoryEntry.label: Int
    get() = when (kind) {
        SharedItemKind.BACKUP -> R.string.data_backup_create

        SharedItemKind.DIAGNOSTICS -> R.string.about_diagnostics_send

        SharedItemKind.EXPORT, SharedItemKind.OTHER -> when (format) {
            ExportFormat.XLSX -> R.string.export_format_xlsx
            ExportFormat.CSV -> R.string.export_format_csv
            ExportFormat.TXT -> R.string.export_format_txt
            null -> R.string.common_action_export
        }
    }

/** The service, else the name of the receiving app on this device, else "Another app". */
@Composable
private fun targetName(entry: HistoryEntry): String {
    entry.target.serviceName?.let { return it }
    return when (entry.target) {
        ShareTarget.SAF -> stringResource(R.string.sharing_target_save)
        ShareTarget.EMAIL -> stringResource(R.string.sharing_target_email)
        else -> entry.targetPackage?.let { appName(it) } ?: stringResource(R.string.sharing_history_other_app)
    }
}

/** `null` when the app is not installed any more or not visible to this app. */
@Composable
private fun appName(packageName: String): String? {
    val packages = LocalContext.current.packageManager
    return remember(packageName) {
        try {
            packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}

/** Brand names, the same in every language; `null` = no service of its own. */
private val ShareTarget.serviceName: String?
    get() = when (this) {
        ShareTarget.WHATSAPP -> "WhatsApp"
        ShareTarget.WHATSAPP_BUSINESS -> "WhatsApp Business"
        ShareTarget.TELEGRAM -> "Telegram"
        ShareTarget.WECHAT -> "WeChat"
        ShareTarget.FACEBOOK_MESSENGER -> "Facebook Messenger"
        ShareTarget.SNAPCHAT -> "Snapchat"
        ShareTarget.ZALO -> "Zalo"
        ShareTarget.LINE -> "LINE"
        ShareTarget.KAKAOTALK -> "KakaoTalk"
        ShareTarget.VIBER -> "Viber"
        ShareTarget.DISCORD -> "Discord"
        ShareTarget.SLACK -> "Slack"
        ShareTarget.EMAIL, ShareTarget.CHOOSER, ShareTarget.SAF, ShareTarget.OTHER -> null
    }
