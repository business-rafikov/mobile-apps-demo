package com.businessdatamanager.core.data

import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.record.RecordId
import java.time.Instant
import kotlin.time.Duration

/** Stored image formats (`claude/data/common-db.md`, `photos.mime_type`). */
enum class PhotoMimeType(val key: String, val extension: String) {
    JPEG("image/jpeg", "jpg"),
    WEBP("image/webp", "webp")
}

/** Where an export or shared file went (`claude/data/common-db.md`, *Target keys*). */
enum class ShareTarget(val key: String, val packages: Set<String> = emptySet()) {
    EMAIL("email"),
    WHATSAPP("whatsapp", setOf("com.whatsapp")),
    WHATSAPP_BUSINESS("whatsapp_business", setOf("com.whatsapp.w4b")),
    TELEGRAM("telegram", setOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")),
    WECHAT("wechat", setOf("com.tencent.mm")),
    FACEBOOK_MESSENGER("facebook_messenger", setOf("com.facebook.orca")),
    SNAPCHAT("snapchat", setOf("com.snapchat.android")),
    ZALO("zalo", setOf("com.zing.zalo")),
    LINE("line", setOf("jp.naver.line.android")),
    KAKAOTALK("kakaotalk", setOf("com.kakao.talk")),
    VIBER("viber", setOf("com.viber.voip")),
    DISCORD("discord", setOf("com.discord")),
    SLACK("slack", setOf("com.Slack")),
    CHOOSER("chooser"),
    SAF("saf"),

    /** Read-back fallback for unknown keys; never written. */
    OTHER("other");

    companion object {
        fun fromKey(key: String): ShareTarget = entries.firstOrNull { it.key == key } ?: OTHER

        /** The target of an app picked in the system chooser: its own key when recognized, otherwise [CHOOSER]. */
        fun forChooserPick(packageName: String?): ShareTarget =
            entries.firstOrNull { packageName != null && packageName in it.packages } ?: CHOOSER
    }
}

/** What was shared (`claude/features/sharing.md`). */
enum class SharedItemKind(val key: String) {
    EXPORT("export"),
    BACKUP("backup"),
    DIAGNOSTICS("diagnostics"),

    /** Read-back fallback for unknown keys; never written. */
    OTHER("other");

    companion object {
        fun fromKey(key: String): SharedItemKind = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/**
 * The table of the row that photos, audio clips or a draft belong to (`claude/data/common-db.md`, *Owners*). Stable
 * keys: stored in `owner_table`.
 */
enum class OwnerTable(val key: String) {
    /** A domain item in the domain database (`claude/domain/domain-db.md`). */
    ITEMS("items"),
    TASKS("tasks"),

    /** Drafts only: contacts have no attachments. */
    CONTACTS("contacts"),

    /** Photos and drafts: locations have no audio clips. */
    LOCATIONS("locations");

    companion object {
        /** Unknown stored keys read back as [ITEMS], whose rows the orphan sweep checks against the domain. */
        fun fromKey(key: String): OwnerTable = entries.firstOrNull { it.key == key } ?: ITEMS
    }
}

/** The row an attachment or draft belongs to: its table and UUID. */
data class Owner(val table: OwnerTable, val id: String) {
    init {
        Validation.requireUuid(id, "owner id")
    }

    companion object {
        fun item(id: RecordId) = Owner(OwnerTable.ITEMS, id.value)

        fun task(id: String) = Owner(OwnerTable.TASKS, id)

        fun contact(id: String) = Owner(OwnerTable.CONTACTS, id)

        fun location(id: String) = Owner(OwnerTable.LOCATIONS, id)
    }
}

data class StoredPhoto(
    val id: String,
    val owner: Owner,
    val mimeType: PhotoMimeType,
    val position: Int,
    val createdAt: Instant
)

data class StoredAudioClip(
    val id: String,
    val owner: Owner,
    val position: Int,
    val duration: Duration,
    val createdAt: Instant
)

data class TermsAcceptance(
    val acceptedAt: Instant,
    val docsVersion: String,
    val language: String,
    val isAdultConfirmed: Boolean
)

data class ExportLogEntry(
    val id: String,
    val exportedAt: Instant,
    val format: ExportFormat,
    val recordCount: Int,
    val target: ShareTarget,
    val isEncrypted: Boolean
)

data class SharingLogEntry(
    val id: String,
    val sharedAt: Instant,
    val itemKind: SharedItemKind,
    val target: ShareTarget,
    val isViaChooser: Boolean,
    val targetPackage: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val isEncrypted: Boolean,
    val exportId: String?
)

/** Adding a photo or clip would exceed the maximum count of its owner (`PhotoPolicy`, `AudioPolicy`). */
class AttachmentLimitException : IllegalStateException()

/** A clip is longer than the owner's maximum duration, or the owner has no audio (domain without audio, contacts). */
class AudioNotAllowedException : IllegalStateException()
