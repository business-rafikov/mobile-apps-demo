package com.businessdatamanager.core.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/** Builds the intents of `claude/features/sharing.md`, *Mechanics*, and finds the apps that can take them. */
internal class ShareIntents(private val packages: PackageManager, private val uriOf: (File) -> Uri) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context.packageManager,
        { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
    )

    fun apps(mimeType: String): ShareApps = ShareApps(
        hasEmail = emailApps().isNotEmpty(),
        messengers = MessengerTarget.entries.associateWith { target ->
            target.packages.mapNotNull { app(it, mimeType) }
        }
            .filterValues { it.isNotEmpty() }
    )

    /** The packages of the installed email apps. */
    fun emailApps(): List<String> =
        packages.queryIntentActivities(EMAIL_ONLY, 0).map { it.activityInfo.packageName }.distinct()

    fun toEmail(shared: SharedFile): Intent = send(shared).apply {
        selector = EMAIL_ONLY
        putExtra(Intent.EXTRA_SUBJECT, shared.message.subject)
        shared.message.body?.let { putExtra(Intent.EXTRA_TEXT, it) }
        shared.message.recipient?.let { putExtra(Intent.EXTRA_EMAIL, arrayOf(it)) }
    }

    fun toApp(shared: SharedFile, packageName: String): Intent = send(shared).setPackage(packageName)

    /** Without subject, text and recipient: the chosen app may show the file to others. */
    fun send(shared: SharedFile): Intent {
        val uri = uriOf(shared.file)
        return Intent(Intent.ACTION_SEND)
            .setType(shared.mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // The grant covers only the data and the clip data of an intent.
            .apply { clipData = ClipData(ClipData.newRawUri(null, uri)) }
    }

    private fun app(packageName: String, mimeType: String): ShareApp? =
        packages.resolveActivity(Intent(Intent.ACTION_SEND).setType(mimeType).setPackage(packageName), 0)
            ?.activityInfo?.applicationInfo
            ?.let { ShareApp(packageName, packages.getApplicationLabel(it).toString()) }

    private companion object {
        val EMAIL_ONLY = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
    }
}
