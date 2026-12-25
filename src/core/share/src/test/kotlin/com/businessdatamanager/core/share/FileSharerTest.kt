package com.businessdatamanager.core.share

import android.app.Activity
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.os.Looper
import com.businessdatamanager.core.data.ShareTarget
import com.businessdatamanager.core.data.SharedItemKind
import com.businessdatamanager.core.diagnostics.Diagnostics
import java.io.ByteArrayOutputStream
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class FileSharerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }
    private val shared by lazy { sharedFile(folder.newFile("data.csv").apply { writeText("data") }) }
    private val entries = mutableListOf<HandOver>()
    private val codes = mutableListOf<String>()
    private var isFull = false
    private val diagnostics = object : Diagnostics {
        override fun event(code: String) = Unit

        override fun report(error: Throwable, code: String, contextTag: String) {
            codes += code
        }
    }
    private val sharer = SystemFileSharer(
        context = context,
        intents = testIntents(),
        log = { entry ->
            if (isFull) throw SQLiteFullException()
            entries += entry
        },
        documents = SavedDocuments(context.contentResolver, diagnostics),
        diagnostics = diagnostics,
        scope = CoroutineScope(Dispatchers.Main),
        pickReportTime = Duration.ZERO
    )

    @Before
    fun setUp() {
        shadowOf(context).checkActivities(true)
        installChooser()
        // AndroidX Core adds it to the app's manifest, which a library test does not have.
        shadowOf(context).grantPermissions("${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun logged(): List<HandOver> {
        idle()
        return entries.toList()
    }

    private fun entry(target: ShareTarget, packageName: String? = null, isViaChooser: Boolean = false) =
        HandOver(SharedItemKind.EXPORT, target, isViaChooser, packageName, CSV, 4, isEncrypted = false, exportId = "id")

    /** The system tells the chooser's sender which app the user picked. */
    private fun pick(packageName: String) = context.sendBroadcast(
        Intent("com.businessdatamanager.core.share.PICKED")
            .setPackage(context.packageName)
            .putExtra(Intent.EXTRA_CHOSEN_COMPONENT, ComponentName(packageName, "Main"))
    )

    @Test
    fun aMessengerOpensDirectlyAndIsLogged() {
        installMessenger("com.whatsapp.w4b")
        assertEquals(ShareResult.OPENED, sharer.app(activity, shared, "com.whatsapp.w4b"))
        assertEquals("com.whatsapp.w4b", shadowOf(activity).nextStartedActivity.`package`)
        assertEquals(listOf(entry(ShareTarget.WHATSAPP_BUSINESS, "com.whatsapp.w4b")), logged())
    }

    @Test
    fun severalEmailAppsOpenTheChooser() {
        installEmailApp("com.example.mail")
        installEmailApp("com.example.post")
        sharer.email(activity, shared)
        assertEquals(Intent.ACTION_CHOOSER, shadowOf(activity).nextStartedActivity.action)
        assertTrue(logged().isEmpty())
        pick("com.example.post")
        assertEquals(listOf(entry(ShareTarget.EMAIL, "com.example.post", isViaChooser = true)), logged())
    }

    @Test
    fun aChooserPickIsLoggedOnce() {
        sharer.more(activity, shared)
        pick("com.viber.voip")
        idle()
        sharer.onReturned()
        assertEquals(listOf(entry(ShareTarget.VIBER, "com.viber.voip", isViaChooser = true)), logged())
    }

    @Test
    fun aChooserClosedWithoutAPickIsLoggedAsItself() {
        sharer.more(activity, shared)
        sharer.onReturned()
        assertEquals(listOf(entry(ShareTarget.CHOOSER, isViaChooser = true)), logged())
    }

    @Test
    fun aMissingAppFallsBackToTheChooser() {
        assertEquals(ShareResult.CHOOSER_INSTEAD, sharer.app(activity, shared, "org.telegram.messenger"))
        assertEquals(Intent.ACTION_CHOOSER, shadowOf(activity).nextStartedActivity.action)
        assertTrue(logged().isEmpty())
    }

    @Test
    fun anAppThatRefusesToBeOpenedFallsBackToTheChooser() {
        val opened = mutableListOf<String?>()
        val refusing = object : ContextWrapper(activity) {
            override fun startActivity(intent: Intent) {
                opened += intent.action
                if (intent.action != Intent.ACTION_CHOOSER) throw SecurityException()
            }
        }
        assertEquals(ShareResult.CHOOSER_INSTEAD, sharer.app(refusing, shared, "org.telegram.messenger"))
        assertEquals(listOf(Intent.ACTION_SEND, Intent.ACTION_CHOOSER), opened)
    }

    @Test
    fun aDeletedFileIsNotShared() = runBlocking {
        shared.file.delete()
        assertEquals(ShareResult.EXPIRED, sharer.more(activity, shared))
        assertEquals(SaveResult.EXPIRED, sharer.save(shared, Uri.parse("content://sample/1")))
        assertEquals(SaveResult.EXPIRED, sharer.save(null, Uri.parse("content://sample/1")))
        assertTrue(logged().isEmpty())
    }

    @Test
    fun savingCopiesTheFile() = runBlocking {
        val uri = Uri.parse("content://sample/1")
        val out = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, out)
        assertEquals(SaveResult.SAVED, sharer.save(shared, uri))
        assertEquals("data", out.toString())
        assertEquals(listOf(entry(ShareTarget.SAF)), logged())
    }

    @Test
    fun aFullStorageLosesOnlyTheLogEntry() {
        isFull = true
        installMessenger("com.whatsapp.w4b")
        assertEquals(ShareResult.OPENED, sharer.app(activity, shared, "com.whatsapp.w4b"))
        assertTrue(logged().isEmpty())
        assertEquals(listOf("share.log_failed"), codes)

        isFull = false
        sharer.app(activity, shared, "com.whatsapp.w4b")
        assertEquals(1, logged().size)
    }
}
