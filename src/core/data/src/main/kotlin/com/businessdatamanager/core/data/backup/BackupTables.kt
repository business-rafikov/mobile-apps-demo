package com.businessdatamanager.core.data.backup

import com.businessdatamanager.core.data.AudioService
import com.businessdatamanager.core.data.Coordinates
import com.businessdatamanager.core.data.PhotoMimeType
import com.businessdatamanager.core.data.Validation
import com.businessdatamanager.core.data.storage.AttachmentKind
import com.businessdatamanager.core.model.field.messenger.MessengerService

/** One row of the dump: column to [String] or [Long]; `null` values are left out. */
internal typealias BackupRow = Map<String, Any>

/** @property order the SQL order of the rows, where the import depends on it */
internal class BackupTable(
    val name: String,
    val columns: List<BackupColumn>,
    val order: String? = null,
    val check: (BackupRow) -> Unit = {}
) {
    val byName = columns.associateBy { it.name }
}

/**
 * The common part of a backup (`claude/data/data-lifecycle.md`, *Backup & restore*): the tables marked "included" in
 * the *Lifecycle* tables of `claude/data/common-db.md` and `claude/data/system-db.md`, in the order of the dump: a row
 * comes after the rows it refers to. Values are checked like the services check them.
 */
internal object BackupTables {
    const val GROUPS = "groups"
    const val CONTACTS = "contacts"
    const val CATEGORIES = "categories"
    const val LOCATIONS = "locations"
    const val TASKS = "tasks"
    const val CONTACT_GROUPS = "contact_groups"
    const val PHOTOS = "photos"
    const val AUDIO = "audio"

    const val ID = "id"
    const val UPDATED_AT = "updated_at"
    const val DEVICE_CONTACT_KEY = "device_contact_key"
    const val PARENT_ID = "parent_id"
    const val GROUP_ID = "group_id"
    const val OWNER_TABLE = "owner_table"
    const val OWNER_ID = "owner_id"
    const val MIME_TYPE = "mime_type"
    const val POSITION = "position"

    private val DECIMAL = Regex("[0-9]+(\\.[0-9]+)?")

    val common: List<BackupTable> = listOf(
        BackupTable(GROUPS, listOf(id(), name(), key("type"))),
        contacts(),
        // Main categories first: a subcategory needs its parent.
        BackupTable(CATEGORIES, listOf(id(), id(PARENT_ID, isRequired = false), name()), "$PARENT_ID IS NOT NULL"),
        BackupTable(LOCATIONS, listOf(id(), name(), time("created_at"), time(UPDATED_AT))),
        BackupTable(
            "location_coordinates",
            listOf(
                id(),
                id("location_id"),
                degrees("latitude", Coordinates.MAX_LATITUDE),
                degrees("longitude", Coordinates.MAX_LONGITUDE),
                number("accuracy_meters") { it in 1..Int.MAX_VALUE },
                time("taken_at")
            )
        ),
        tasks(),
        links(CONTACT_GROUPS, "contact_id", GROUP_ID),
        links("item_contacts", "item_id", "contact_id"),
        links("item_categories", "item_id", "category_id"),
        links("item_locations", "item_id", "location_id"),
        links("task_contacts", "task_id", "contact_id"),
        links("task_items", "task_id", "item_id"),
        links("task_locations", "task_id", "location_id"),
        links("location_contacts", "location_id", "contact_id"),
        links("location_categories", "location_id", "category_id"),
        attachments(
            PHOTOS,
            text(MIME_TYPE) { type -> type.also { require(PhotoMimeType.entries.any { it.key == type }) { "type" } } }
        ),
        attachments(AUDIO, number("duration_ms") { it > 0 })
    )

    val system: List<BackupTable> = listOf(
        BackupTable(
            "export_log",
            listOf(
                id(),
                time("exported_at"),
                key("format"),
                number("record_count") { it in 1..Int.MAX_VALUE },
                key("target"),
                flag("is_encrypted")
            )
        ),
        BackupTable(
            "sharing_log",
            listOf(
                id(),
                time("shared_at"),
                key("item_kind"),
                key("target"),
                flag("is_via_chooser"),
                text("target_package", isRequired = false) { it.also(Validation::requirePackage) },
                text(MIME_TYPE) { it.limited(Validation.MAX_MIME_TYPE) },
                number("size_bytes") { it >= 0 },
                flag("is_encrypted"),
                id("export_id", isRequired = false)
            )
        )
    )

    val all = common + system

    /** The stored file of a `photos` or `audio` row; always named after its ID, never by the backup. */
    fun fileName(kind: AttachmentKind, row: BackupRow): String = when (kind) {
        AttachmentKind.PHOTO -> PhotoMimeType.entries.first { it.key == row[MIME_TYPE] }.extension
        AttachmentKind.AUDIO -> AudioService.EXTENSION
    }.let { "${row.getValue(ID)}.$it" }

    private fun contacts() = BackupTable(
        CONTACTS,
        listOf(
            id(),
            name(),
            text("phone", isRequired = false) { value -> value.also { Validation.requireE164(it, "phone") } },
            messenger("whatsapp", MessengerService.WHATSAPP),
            messenger("telegram", MessengerService.TELEGRAM),
            messenger("wechat", MessengerService.WECHAT),
            messenger("facebook", MessengerService.FACEBOOK),
            messenger("snapchat", MessengerService.SNAPCHAT),
            messenger("zalo", MessengerService.ZALO),
            messenger("line", MessengerService.LINE),
            messenger("kakaotalk", MessengerService.KAKAOTALK),
            messenger("viber", MessengerService.VIBER),
            messenger("discord", MessengerService.DISCORD),
            text("slack_workspace", isRequired = false) { value ->
                value.also { require(MessengerService.SLACK_WORKSPACE.accepts(it)) { "slack_workspace" } }
            },
            messenger("slack_member_id", MessengerService.SLACK),
            text("general_messenger", isRequired = false) { it.limited(MessengerService.GENERAL_NAME_MAX_LENGTH) },
            messenger("general_id", MessengerService.GENERAL),
            text(DEVICE_CONTACT_KEY, isRequired = false) { it.limited(Validation.MAX_DEVICE_CONTACT_KEY) },
            time("created_at"),
            time(UPDATED_AT)
        )
    ) { row ->
        require(("slack_workspace" in row) == ("slack_member_id" in row)) { "incomplete Slack contact" }
        require(("general_messenger" in row) == ("general_id" in row)) { "incomplete messenger contact" }
    }

    private fun tasks() = BackupTable(
        TASKS,
        listOf(
            id(),
            text("description") { value ->
                require(value.none { it == '\n' || it == '\r' }) { "description" }
                Validation.text(value, Validation.MAX_TASK_DESCRIPTION, "description")
            },
            text("details", isRequired = false) { Validation.text(it, Validation.MAX_LONG_TEXT, "details") },
            key("severity"),
            key("type"),
            id("assignee_id", isRequired = false),
            time("created_at"),
            chosenTime("deadline_at"),
            text("cost", isRequired = false) { value ->
                require(DECIMAL.matches(value)) { "cost" }
                value.limited(Validation.MAX_DECIMAL)
            },
            flag("is_done"),
            time(UPDATED_AT)
        )
    )

    private fun attachments(name: String, own: BackupColumn) = BackupTable(
        name,
        listOf(
            id(),
            key(OWNER_TABLE),
            id(OWNER_ID),
            own,
            number(POSITION) { it in 0..Int.MAX_VALUE },
            time("created_at")
        ),
        "$OWNER_TABLE, $OWNER_ID, $POSITION"
    )

    private fun links(name: String, first: String, second: String) = BackupTable(name, listOf(id(first), id(second)))
}
