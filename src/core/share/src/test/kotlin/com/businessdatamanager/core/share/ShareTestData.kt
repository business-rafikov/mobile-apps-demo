package com.businessdatamanager.core.share

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.net.Uri
import com.businessdatamanager.core.data.SharedItemKind
import java.io.File
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

internal const val CSV = "text/csv"

internal fun sharedFile(file: File, isEncrypted: Boolean = false, recipient: String? = null) = SharedFile(
    file = file,
    mimeType = CSV,
    kind = SharedItemKind.EXPORT,
    isEncrypted = isEncrypted,
    message = ShareMessage("Subject", "Body".takeUnless { isEncrypted }, recipient),
    exportId = { "id" }
)

internal fun testIntents() = ShareIntents(RuntimeEnvironment.getApplication().packageManager) {
    Uri.parse("content://sample/${it.name}")
}

internal fun installEmailApp(packageName: String) {
    val filter = IntentFilter(Intent.ACTION_SENDTO).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addDataScheme("mailto")
    }
    install(packageName, filter)
}

internal fun installMessenger(packageName: String) {
    val filter = IntentFilter(Intent.ACTION_SEND).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addDataType("*/*")
    }
    install(packageName, filter)
}

/** The system chooser, which every device has. */
internal fun installChooser() = install(
    "com.example.system",
    IntentFilter(Intent.ACTION_CHOOSER).apply { addCategory(Intent.CATEGORY_DEFAULT) }
)

private fun install(packageName: String, filter: IntentFilter) {
    val component = ComponentName(packageName, "$packageName.Main")
    shadowOf(RuntimeEnvironment.getApplication().packageManager).apply {
        addOrUpdateActivity(
            ActivityInfo().apply {
                this.packageName = packageName
                name = component.className
                applicationInfo = ApplicationInfo().apply {
                    this.packageName = packageName
                    nonLocalizedLabel = "App of $packageName"
                }
            }
        )
        addIntentFilterForActivity(component, filter)
    }
}
