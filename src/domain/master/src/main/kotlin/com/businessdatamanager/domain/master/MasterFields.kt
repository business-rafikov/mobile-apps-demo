package com.businessdatamanager.domain.master

import com.businessdatamanager.core.model.field.FieldId

/**
 * Field IDs of the master domain, the columns of its `items` table (`claude/domain/domain-db.md`). Stable: stored and
 * exported.
 */
internal object MasterFields {
    val TITLE = FieldId("title")
    val DESCRIPTION = FieldId("description")
    val RATE = FieldId("rate")
    val ENABLED = FieldId("enabled")
    val PHONE = FieldId("phone")
    val PHOTOS = FieldId("photos")
    val VOICE_NOTES = FieldId("voice_notes")
    val REFERENCE_QR = FieldId("reference_qr")
    val BARCODE = FieldId("barcode")
}
