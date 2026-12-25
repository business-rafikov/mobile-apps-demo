package com.businessdatamanager.buildlogic.compliance

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Checks the merged release manifest against the approved permissions and components (claude/main/privacy-legal.md,
 * *Manifest gate*). A library can add permissions or components through manifest merging; every one must be approved
 * by the user and listed here and in the docs before it ships.
 */
object ManifestCompliance {
    /** Permissions that are never allowed, with the rule that forbids them. */
    val FORBIDDEN_PERMISSIONS = mapOf(
        "android.permission.INTERNET" to "no network access (claude/main/permissions.md)",
        "android.permission.ACCESS_NETWORK_STATE" to "no network access (claude/main/permissions.md)",
        "android.permission.READ_EXTERNAL_STORAGE" to "no storage permissions (claude/main/permissions.md)",
        "android.permission.WRITE_EXTERNAL_STORAGE" to "no storage permissions (claude/main/permissions.md)",
        "android.permission.MANAGE_EXTERNAL_STORAGE" to "no storage permissions (claude/main/permissions.md)",
        "android.permission.READ_MEDIA_IMAGES" to "no media permissions (claude/main/permissions.md)",
        "android.permission.READ_MEDIA_VIDEO" to "no media permissions (claude/main/permissions.md)",
        "android.permission.READ_MEDIA_AUDIO" to "no media permissions (claude/main/permissions.md)",
        "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" to "no media permissions (claude/main/permissions.md)",
        "android.permission.ACCESS_BACKGROUND_LOCATION" to "location only while the app is used (claude/main/permissions.md)",
        "android.permission.READ_CONTACTS" to "phone contacts only through the system contacts picker (claude/main/permissions.md)",
        "com.google.android.gms.permission.AD_ID" to "no advertising ID (claude/main/permissions.md)"
    )

    /** Approved `uses-permission` entries; `${applicationId}` is replaced by the variant's application ID. */
    val ALLOWED_PERMISSIONS = setOf(
        // In-app audio recording, requested when the user taps Record (claude/main/permissions.md).
        "android.permission.RECORD_AUDIO",
        // Coordinates of a location, requested when the user takes them (claude/main/permissions.md); approved 2026-10-07.
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_FINE_LOCATION",
        // The system's unlock window for App lock and device authentication, no prompt (claude/main/permissions.md);
        // approved 2026-12-24.
        "android.permission.USE_BIOMETRIC",
        "android.permission.USE_FINGERPRINT",
        // Declared and used by AndroidX Core for its own non-exported dynamic receivers.
        "\${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    )

    /** Approved components (`activity`, `service`, `receiver`, `provider`) as `<element> <class name>`. */
    val ALLOWED_COMPONENTS = setOf(
        "activity com.businessdatamanager.MainActivity",
        "provider androidx.startup.InitializationProvider",
        "service androidx.room.MultiInstanceInvalidationService",
        "receiver androidx.profileinstaller.ProfileInstallReceiver",
        // Per-app language on Android 8–12 (claude/main/localization.md §3); approved 2026-10-06.
        "service androidx.appcompat.app.AppLocalesMetadataHolderService",
        // System camera output and shared files; not exported, paths limited to cacheDir/tmp and cacheDir/export
        // (approved 2026-10-06, the second folder 2026-12-24).
        "provider androidx.core.content.FileProvider",
        // Deletes expired records while the app is closed; not exported (claude/data/data-lifecycle.md, *Retention*);
        // approved 2026-12-24.
        "service com.businessdatamanager.CleanupJobService",
        // The window of Google Play's review card; not exported (claude/features/app-review.md); approved 2026-12-24.
        "activity com.google.android.play.core.common.PlayCoreDialogWrapperActivity"
    )

    /**
     * Approved exported components, with the permission a caller needs (`null` = none, only for the launcher activity).
     * Every other component must have `android:exported="false"`.
     */
    val ALLOWED_EXPORTED = mapOf(
        "activity com.businessdatamanager.MainActivity" to null,
        // Only the system (adb, Play Store) holds DUMP.
        "receiver androidx.profileinstaller.ProfileInstallReceiver" to "android.permission.DUMP"
    )

    /** `<application>` attributes that must have these values (claude/features/storage-encryption.md, *Leak prevention*). */
    val REQUIRED_APPLICATION_ATTRIBUTES = mapOf("allowBackup" to "false", "fullBackupContent" to "false")

    private val COMPONENTS = setOf("activity", "activity-alias", "service", "receiver", "provider")

    fun check(manifest: File, applicationId: String): List<String> {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(manifest)
        val elements = document.getElementsByTagName("*").let { list -> (0 until list.length).map { list.item(it) as Element } }
        val allowedPermissions = ALLOWED_PERMISSIONS.map { it.replace("\${applicationId}", applicationId) }.toSet()
        val permissions = elements.filter { it.tagName == "uses-permission" || it.tagName == "uses-permission-sdk-23" }
            .map { it.androidName() }
        val components = elements.filter { it.tagName in COMPONENTS }.map { "${it.tagName} ${it.androidName()}" }
        return permissions.distinct().sorted().mapNotNull { permission ->
            when {
                permission in FORBIDDEN_PERMISSIONS ->
                    "Forbidden permission $permission: ${FORBIDDEN_PERMISSIONS.getValue(permission)}"

                permission !in allowedPermissions ->
                    "Permission $permission is not approved: find the dependency that adds it and ask the user"

                else -> null
            }
        } + components.distinct().sorted().filterNot { it in ALLOWED_COMPONENTS }.map {
            "Component '$it' is not approved: find the dependency that adds it and ask the user"
        } + applicationProblems(elements) + exportProblems(elements)
    }

    private fun applicationProblems(elements: List<Element>): List<String> {
        val application = elements.firstOrNull { it.tagName == "application" }
            ?: return listOf("The merged manifest has no <application>")
        return REQUIRED_APPLICATION_ATTRIBUTES.mapNotNull { (name, value) ->
            "<application android:$name> must be \"$value\"".takeIf { application.androidAttribute(name) != value }
        } + listOfNotNull(
            "<application> needs android:dataExtractionRules (no cloud backup or device transfer)"
                .takeIf { application.androidAttribute("dataExtractionRules").isEmpty() },
            "The release build must not be debuggable".takeIf { application.androidAttribute("debuggable") == "true" }
        )
    }

    // An exported component without a protecting permission can be started by any app.
    private fun exportProblems(elements: List<Element>): List<String> = elements
        .filter { it.tagName in COMPONENTS && it.androidAttribute("exported") == "true" }
        .mapNotNull { element ->
            val component = "${element.tagName} ${element.androidName()}"
            when {
                component !in ALLOWED_EXPORTED -> "Component '$component' is exported but not approved as exported"
                element.androidAttribute("permission") != (ALLOWED_EXPORTED.getValue(component) ?: "") ->
                    "Exported component '$component' must be protected by ${ALLOWED_EXPORTED.getValue(component)}"
                else -> null
            }
        }

    private fun Element.androidAttribute(name: String): String = getAttributeNS(ANDROID_NS, name)

    private fun Element.androidName(): String = getAttributeNS(ANDROID_NS, "name")

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
}
