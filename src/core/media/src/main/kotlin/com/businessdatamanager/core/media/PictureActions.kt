package com.businessdatamanager.core.media

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.businessdatamanager.core.media.scan.ScanDecodeResult
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.ScanJson
import com.businessdatamanager.core.ui.form.FieldInput
import java.io.File

/** What the camera was opened for: a photo, or reading the code of [scanField]. */
data class CameraPurpose(val scanField: FieldId?)

/**
 * Pictures taken with the system camera or picked with the photo picker: new photos of the record, or codes read for a
 * `QR` or `BARCODE` field (`claude/features/scanned-codes.md`). The camera's temp file survives process death
 * ([SavedStateHandle]), since the camera app may push this app out of memory, and is always deleted afterwards.
 */
class PictureActions(
    private val jobs: MediaJobs,
    private val input: PictureInput,
    private val editor: AttachmentEditor,
    private val saved: SavedStateHandle,
    private val onScanRead: (FieldId, FieldInput) -> Unit,
    private val onEvent: (MediaEvent) -> Unit
) {
    /** A temp file for the camera; [purpose] says what the picture is for. */
    fun cameraTarget(purpose: CameraPurpose): Uri {
        saved.get<String>(KEY_CAMERA_PATH)?.let(input::deleteTemp)
        val target = input.cameraTarget()
        saved[KEY_CAMERA_PATH] = target.path
        saved[KEY_CAMERA_SCAN_FIELD] = purpose.scanField?.value
        return target.uri
    }

    /** The camera returned; [taken] is false when the user cancelled. */
    fun onCameraResult(taken: Boolean, fields: List<FieldDefinition>) {
        val path = saved.get<String>(KEY_CAMERA_PATH) ?: return
        val scanField = saved.get<String>(KEY_CAMERA_SCAN_FIELD)?.let { id -> fields.firstOrNull { it.id.value == id } }
        saved[KEY_CAMERA_PATH] = null
        saved[KEY_CAMERA_SCAN_FIELD] = null
        val uri = Uri.fromFile(File(path))
        val deleteTemp = { input.deleteTemp(path) }
        when {
            !taken -> deleteTemp()
            scanField != null -> jobs.run(deleteTemp) { read(scanField, uri) }
            else -> editor.addPhotos(listOf(uri), cleanup = deleteTemp)
        }
    }

    /** Reads the code of [field] from a picture chosen with the photo picker. */
    fun readCode(field: FieldDefinition, source: Uri) = jobs.run { read(field, source) }

    private suspend fun read(field: FieldDefinition, source: Uri) {
        when (val result = input.readCode(field, source)) {
            is ScanDecodeResult.Found -> onScanRead(field.id, FieldInput.Scan(ScanJson.encode(result.value)))
            ScanDecodeResult.NotFound -> onEvent(MediaEvent.CODE_NOT_FOUND)
            ScanDecodeResult.MultipleFound -> onEvent(MediaEvent.CODE_SEVERAL)
            ScanDecodeResult.Unreadable -> onEvent(MediaEvent.CODE_UNREADABLE)
        }
    }

    private companion object {
        const val KEY_CAMERA_PATH = "capture.camera_path"
        const val KEY_CAMERA_SCAN_FIELD = "capture.camera_scan_field"
    }
}
