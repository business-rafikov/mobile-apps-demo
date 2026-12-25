package com.businessdatamanager.feature.settings.about

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.share.DeveloperChannel
import com.businessdatamanager.core.share.DeveloperContact
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.section.SectionScaffold

/** Settings → About → Developer contacts (`claude/features/developer-contacts.md`). */
@Composable
internal fun DeveloperContactsScreen(
    contacts: List<DeveloperContact>,
    navigation: SectionNavigation,
    snackbar: SnackbarHostState,
    onOpen: (DeveloperContact) -> Unit
) = SectionScaffold(stringResource(R.string.about_contacts), navigation, snackbar = snackbar) { padding ->
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
        contacts.forEach { ContactItem(it, onClick = { onOpen(it) }) }
        Text(
            stringResource(R.string.about_contacts_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun ContactItem(contact: DeveloperContact, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(stringResource(contact.channel.label)) },
    // User names and addresses are left-to-right in every language.
    supportingContent = {
        Text(BidiFormatter.getInstance().unicodeWrap(contact.label, TextDirectionHeuristicsCompat.LTR))
    },
    // Never the logo of the service (claude/main/architecture.md, *Third-party names and logos*).
    leadingContent = { IllustratedIcon(contact.channel.icon, contentDescription = null) },
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick)
)

private val DeveloperChannel.label: Int
    get() = when (this) {
        DeveloperChannel.WHATSAPP -> R.string.contacts_messenger_whatsapp
        DeveloperChannel.TELEGRAM -> R.string.contacts_messenger_telegram
        DeveloperChannel.EMAIL -> R.string.sharing_target_email
    }

private val DeveloperChannel.icon: Illustration
    get() = if (this == DeveloperChannel.EMAIL) Illustration.EMAIL else Illustration.CHAT
