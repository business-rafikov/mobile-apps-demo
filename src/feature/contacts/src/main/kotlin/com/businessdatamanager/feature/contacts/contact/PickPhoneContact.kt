package com.businessdatamanager.feature.contacts.contact

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.result.contract.ActivityResultContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The system contacts picker for a phone-number entry (`claude/data/common-db.md`, *Copy from phone contacts*): it
 * grants read access to the picked entry only, once, so the app needs no contacts permission.
 */
internal class PickPhoneContact : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) = Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}

/** Reads the display name, the number and the lookup key of the picked entry; `null` when it cannot be read. */
internal suspend fun readPickedContact(resolver: ContentResolver, uri: Uri): PickedContact? =
    withContext(Dispatchers.IO) {
        try {
            resolver.query(uri, PROJECTION, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val name = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: return@use null
                PickedContact(name = name, phone = cursor.getString(1), key = cursor.getString(2))
            }
        } catch (_: RuntimeException) {
            // Any error of the contacts app, such as an access that has ended.
            null
        }
    }

private val PROJECTION = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.LOOKUP_KEY)
