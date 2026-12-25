package com.businessdatamanager.feature.settings.about

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.businessdatamanager.core.l10n.R
import kotlinx.coroutines.launch

/**
 * Opens another app. When none can take the link, a message offers to copy its text, which is always developer or
 * licence data, never the user's.
 */
@Composable
internal fun rememberOutsideLink(snackbar: SnackbarHostState): (link: Intent, text: String) -> Unit {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    return { link, text ->
        val isOpened = try {
            context.startActivity(link)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            // The only app for it does not let others open it.
            false
        }
        if (!isOpened) {
            scope.launch {
                val answer = snackbar.showSnackbar(
                    message = resources.getString(R.string.about_open_failed),
                    actionLabel = resources.getString(R.string.about_copy),
                    duration = SnackbarDuration.Long
                )
                if (answer == SnackbarResult.ActionPerformed) {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, text)))
                }
            }
        }
    }
}
