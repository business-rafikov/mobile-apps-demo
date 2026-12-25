package com.businessdatamanager.feature.export

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.share.MessengerTarget
import com.businessdatamanager.core.share.ShareApp
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration
import java.io.File

/** Many email services reject larger attachments (`claude/features/sharing.md`, *Targets*). */
private const val LARGE_BYTES = 20_000_000L

/** The targets of the finished file; one whose app is not installed is left out. */
@Composable
internal fun ShareSection(size: Long, state: ShareUiState, actions: ShareActions) {
    var picking by rememberSaveable { mutableStateOf<MessengerTarget?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (size > LARGE_BYTES) {
            Text(
                stringResource(R.string.sharing_large_file, fileSize(size)),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (state.apps.hasEmail) {
            TargetButton(stringResource(R.string.sharing_target_email), Illustration.EMAIL) {
                actions.share(ShareChoice.Email)
            }
        }
        state.apps.messengers.forEach { (target, apps) ->
            TargetButton(stringResource(target.label), Illustration.CHAT) {
                val only = apps.singleOrNull()
                if (only == null) picking = target else actions.share(ShareChoice.App(only.packageName))
            }
        }
        TargetButton(stringResource(R.string.sharing_target_more), Illustration.SHARE) {
            actions.share(ShareChoice.More)
        }
        TargetButton(
            text = stringResource(R.string.sharing_target_save),
            icon = Illustration.SAVE,
            busy = state.saving,
            onClick = actions.save
        )
    }
    picking?.let { target ->
        AppDialog(
            title = stringResource(target.label),
            apps = state.apps.messengers[target].orEmpty(),
            onPick = {
                picking = null
                actions.share(ShareChoice.App(it.packageName))
            },
            onDismiss = { picking = null }
        )
    }
}

private val MessengerTarget.label: Int
    get() = when (this) {
        MessengerTarget.WHATSAPP -> R.string.contacts_messenger_whatsapp
        MessengerTarget.TELEGRAM -> R.string.contacts_messenger_telegram
    }

@Composable
private fun TargetButton(text: String, icon: Illustration, busy: Boolean = false, onClick: () -> Unit) {
    val busyText = stringResource(R.string.common_busy)
    FilledTonalButton(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().semantics { if (busy) stateDescription = busyText }
    ) {
        IllustratedIcon(icon, contentDescription = null, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}

/** Two apps of the same service are installed, e.g. the private and the business one. */
@Composable
private fun AppDialog(title: String, apps: List<ShareApp>, onPick: (ShareApp) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                apps.forEach { app ->
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { onPick(app) }
                    ) { Text(app.label) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        }
    )
}

/** Lets the user choose a folder and a name for [file]. */
@Composable
internal fun rememberSave(file: File?, mimeType: String, viewModel: SharingViewModel): () -> Unit {
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        uri?.let(viewModel::save)
    }
    return {
        try {
            file?.let { create.launch(it.name) }
        } catch (_: ActivityNotFoundException) {
            viewModel.cannotSave()
        }
    }
}

@Composable
internal fun ShareEvents(sharing: SharingViewModel, snackbar: SnackbarHostState) {
    val resources = LocalResources.current
    LaunchedEffect(sharing) {
        sharing.events.collect { snackbar.showSnackbar(resources.getString(it.text)) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { sharing.onResume() }
}
