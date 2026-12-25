package com.businessdatamanager.core.share

import com.businessdatamanager.core.data.ShareTarget

/**
 * The targets the app offers by name (`claude/features/sharing.md`, *Targets*). The one place with their packages, next
 * to the packages of the log keys in [ShareTarget]; the manifest's `<queries>` must list each of them.
 */
enum class MessengerTarget(val packages: List<String>) {
    WHATSAPP((ShareTarget.WHATSAPP.packages + ShareTarget.WHATSAPP_BUSINESS.packages).toList()),
    TELEGRAM(ShareTarget.TELEGRAM.packages.toList())
}

/**
 * An installed app that can receive the file.
 *
 * @property label the app's own name on this device
 */
data class ShareApp(val packageName: String, val label: String)

/** Which targets this device can offer; the system chooser and saving always work. */
data class ShareApps(val hasEmail: Boolean = false, val messengers: Map<MessengerTarget, List<ShareApp>> = emptyMap())
