package com.businessdatamanager.core.share

import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import java.io.File

/**
 * A file in the share cache that can be handed to other apps.
 *
 * @property message the text of an email
 * @property exportId writes the export-log entry with the first target and returns its ID; `null` = not an export
 */
class SharedFile(
    val file: File,
    val mimeType: String,
    val kind: SharedItemKind,
    val isEncrypted: Boolean,
    val message: ShareMessage,
    val exportId: (suspend (ShareTarget) -> String)? = null
)

/**
 * @property recipient the default email recipient of the settings
 * @property body `null` for a protected file, whose email says nothing about its content
 */
class ShareMessage(val subject: String, val body: String?, val recipient: String?)

enum class ShareResult {
    /** Another app or the system chooser is open. */
    OPENED,

    /** The chosen app did not open; the system chooser is open instead. */
    CHOOSER_INSTEAD,

    /** The temporary file was already deleted. */
    EXPIRED
}

enum class SaveResult { SAVED, FAILED, EXPIRED }
