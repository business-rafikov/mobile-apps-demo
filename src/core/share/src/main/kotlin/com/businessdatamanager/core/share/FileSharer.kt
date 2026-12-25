package com.businessdatamanager.core.share

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.core.app.PendingIntentCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Hands files to other apps and logs it (`claude/features/sharing.md`). Call it on the main thread. */
interface FileSharer {
    /** The installed apps that can receive a file of this type. */
    suspend fun apps(mimeType: String): ShareApps

    /** @param activity opens the other app */
    fun email(activity: Context, shared: SharedFile): ShareResult

    /** @param packageName one of the apps of [apps] */
    fun app(activity: Context, shared: SharedFile, packageName: String): ShareResult

    /** The system chooser. */
    fun more(activity: Context, shared: SharedFile): ShareResult

    /** The app is visible again: a chooser that has not reported a pick by now was closed without one. */
    fun onReturned()

    /**
     * Copies the file to the document [uri] the user just created, which is deleted when that fails.
     *
     * @param shared `null` when the file is gone, e.g. after the app was restarted
     */
    suspend fun save(shared: SharedFile?, uri: Uri): SaveResult
}

/** One entry of the sharing log. */
data class HandOver(
    val kind: SharedItemKind,
    val target: ShareTarget,
    val isViaChooser: Boolean,
    val packageName: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val isEncrypted: Boolean,
    val exportId: String?
)

internal fun interface HandOverLog {
    suspend fun add(entry: HandOver)
}

/**
 * Writes the logs and opens the apps. Lives as long as the process, because
 * the system chooser reports the picked app after the screen that opened it may be gone.
 */
internal class SystemFileSharer(
    private val context: Context,
    private val intents: ShareIntents,
    private val log: HandOverLog,
    private val documents: SavedDocuments,
    private val diagnostics: Diagnostics,
    private val scope: CoroutineScope,
    private val pickReportTime: Duration = 1.seconds
) : FileSharer {
    /** A file given to the system chooser, whose pick is not reported yet. */
    private class Pending(val file: SharedFile, val target: ShareTarget?)

    private var pending: Pending? = null
    private var isListening = false
    private val writing = Mutex()

    override suspend fun apps(mimeType: String): ShareApps = withContext(Dispatchers.IO) { intents.apps(mimeType) }

    override fun email(activity: Context, shared: SharedFile): ShareResult = share(shared, activity) {
        val intent = intents.toEmail(shared)
        val app = intents.emailApps().singleOrNull()
        if (app == null) {
            choose(activity, intent, Pending(shared, ShareTarget.EMAIL))
        } else {
            activity.startActivity(intent)
            write(shared, ShareTarget.EMAIL, app, isViaChooser = false)
        }
    }

    override fun app(activity: Context, shared: SharedFile, packageName: String): ShareResult =
        share(shared, activity) {
            activity.startActivity(intents.toApp(shared, packageName))
            write(shared, ShareTarget.forChooserPick(packageName), packageName, isViaChooser = false)
        }

    override fun more(activity: Context, shared: SharedFile): ShareResult = share(shared, activity) {
        choose(activity, intents.send(shared), Pending(shared, target = null))
    }

    override fun onReturned() {
        val waiting = pending ?: return
        scope.launch {
            delay(pickReportTime)
            if (pending === waiting) picked(null)
        }
    }

    override suspend fun save(shared: SharedFile?, uri: Uri): SaveResult {
        val result = withContext(Dispatchers.IO) {
            when {
                shared == null || !shared.file.exists() -> SaveResult.EXPIRED
                documents.copy(shared.file, uri) -> SaveResult.SAVED
                else -> SaveResult.FAILED
            }.also { if (it != SaveResult.SAVED) documents.discard(uri) }
        }
        if (shared != null && result == SaveResult.SAVED) {
            write(shared, ShareTarget.SAF, packageName = null, isViaChooser = false)
        }
        return result
    }

    private inline fun share(shared: SharedFile, activity: Context, open: () -> Unit): ShareResult {
        // An earlier chooser can no longer report a pick.
        if (pending != null) picked(null)
        if (!shared.file.exists()) return ShareResult.EXPIRED
        val isOpened = try {
            open()
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            // The app does not let others open it.
            false
        }
        if (!isOpened) choose(activity, intents.send(shared), Pending(shared, target = null))
        return if (isOpened) ShareResult.OPENED else ShareResult.CHOOSER_INSTEAD
    }

    private fun choose(activity: Context, intent: Intent, waiting: Pending) {
        listen()
        val report = PendingIntentCompat.getBroadcast(
            context,
            0,
            Intent(ACTION_PICKED).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT,
            // The system adds the picked app.
            true
        )
        activity.startActivity(Intent.createChooser(intent, null, report?.intentSender))
        pending = waiting
    }

    private fun listen() {
        if (isListening) return
        isListening = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = picked(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_CHOSEN_COMPONENT, ComponentName::class.java)
            )
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ACTION_PICKED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun picked(component: ComponentName?) {
        val waiting = pending ?: return
        pending = null
        val packageName = component?.packageName
        write(waiting.file, waiting.target ?: ShareTarget.forChooserPick(packageName), packageName, isViaChooser = true)
    }

    private fun write(shared: SharedFile, target: ShareTarget, packageName: String?, isViaChooser: Boolean) {
        val size = shared.file.length()
        scope.launch {
            writing.withLock {
                // The file is with the other app already; a full storage must not close this one.
                diagnostics.attempt(ERROR_LOG, CONTEXT) {
                    log.add(
                        HandOver(
                            kind = shared.kind,
                            target = target,
                            isViaChooser = isViaChooser,
                            packageName = packageName,
                            mimeType = shared.mimeType,
                            sizeBytes = size,
                            isEncrypted = shared.isEncrypted,
                            exportId = shared.exportId?.invoke(target)
                        )
                    )
                }
            }
        }
    }

    private companion object {
        const val ACTION_PICKED = "com.businessdatamanager.core.share.PICKED"
        const val ERROR_LOG = "share.log_failed"
        const val CONTEXT = "share.log"
    }
}
