package com.businessdatamanager.core.forms

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.media.ATTACHMENT_SPACE_BYTES
import com.businessdatamanager.core.media.AttachmentKind
import com.businessdatamanager.core.media.AudioSession
import com.businessdatamanager.core.media.CameraPurpose
import com.businessdatamanager.core.media.MediaActions
import com.businessdatamanager.core.media.MediaEvent
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.ui.openSystemSettings

/** The pickers of a form's photos, clips and codes, and what its media sections call. */
class AttachmentLaunchers internal constructor(
    val pictures: PictureLaunchers,
    val actions: MediaActions,
    private val microphoneDialogs: @Composable () -> Unit
) {
    /** The microphone explanation and the way to the app settings, while one of them is open. */
    @Composable
    fun Dialogs() = microphoneDialogs()
}

/**
 * The camera, the photo and file pickers and the microphone permission of a form; recording and playback stop when the
 * form is left, keeping the clip recorded so far.
 *
 * @param scanFields the form's fields a code can be read into
 */
@Composable
fun rememberAttachmentLaunchers(
    attachments: FormAttachments,
    scanFields: List<FieldDefinition> = emptyList()
): AttachmentLaunchers {
    val photos by attachments.photos.collectAsState()
    val clips by attachments.clips.collectAsState()
    StopAudioWhenLeft(attachments.audio)
    val pictures = rememberPictureLaunchers(attachments, scanFields, photos.size)
    val microphone = rememberMicrophone(attachments.audio)
    val pickClips = rememberClipPicker(attachments, clips.size)
    return AttachmentLaunchers(
        pictures,
        mediaActions(attachments, pictures, microphone.record, pickClips),
        microphone.dialogs
    )
}

/** Shows each message about photos, clips and codes as a short message. */
@Composable
fun MediaMessages(attachments: FormAttachments, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(attachments) {
        attachments.events.collect { event ->
            val message = MEDIA_MESSAGES[event]?.let(resources::getString)
                ?: resources.getString(
                    R.string.export_storage_full,
                    Formatter.formatShortFileSize(context, ATTACHMENT_SPACE_BYTES)
                )
            snackbar.showSnackbar(message)
        }
    }
}

private fun mediaActions(
    attachments: FormAttachments,
    pictures: PictureLaunchers,
    record: () -> Unit,
    pickClips: () -> Unit
): MediaActions = MediaActions(
    takePhoto = pictures.takePhoto,
    pickPhotos = pictures.pickPhotos,
    movePhoto = { id, offset -> attachments.move(AttachmentKind.PHOTO, id, offset) },
    removePhoto = { attachments.remove(AttachmentKind.PHOTO, it) },
    record = record,
    stopRecording = attachments.audio::stopRecording,
    pickClips = pickClips,
    play = attachments.audio::play,
    stopPlayback = attachments.audio::stopPlayback,
    moveClip = { id, offset -> attachments.move(AttachmentKind.CLIP, id, offset) },
    removeClip = { attachments.remove(AttachmentKind.CLIP, it) }
)

class PictureLaunchers(
    val takePhoto: () -> Unit,
    val pickPhotos: () -> Unit,
    val takeScanPicture: (FieldId) -> Unit,
    val chooseScanPicture: (FieldId) -> Unit
)

/** The system camera and photo picker, for photos (up to the remaining count) and for reading codes. */
@Composable
private fun rememberPictureLaunchers(
    attachments: FormAttachments,
    scanFields: List<FieldDefinition>,
    photoCount: Int
): PictureLaunchers {
    var pendingScanField by rememberSaveable { mutableStateOf<String?>(null) }
    val remaining = (attachments.limits.photos.maxCount - photoCount).coerceAtLeast(1)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        attachments.pictures.onCameraResult(taken, scanFields)
    }
    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val scan = pendingScanField?.let { id -> scanFields.firstOrNull { it.id.value == id } }
        pendingScanField = null
        when {
            uri == null -> Unit
            scan != null -> attachments.pictures.readCode(scan, uri)
            else -> attachments.editor.addPhotos(listOf(uri))
        }
    }
    // The picker needs a limit of at least 2; more than the remaining count are not added.
    val pickMany = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(remaining.coerceAtLeast(2))
    ) { uris -> if (uris.isNotEmpty()) attachments.editor.addPhotos(uris.take(remaining)) }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val openCamera = { scanField: FieldId? ->
        attachments.openApp(onMissing = { attachments.pictures.onCameraResult(taken = false, scanFields) }) {
            camera.launch(attachments.pictures.cameraTarget(CameraPurpose(scanField)))
        }
    }
    return PictureLaunchers(
        takePhoto = { attachments.editor.withSpace { openCamera(null) } },
        pickPhotos = {
            attachments.openApp {
                if (remaining ==
                    1
                ) {
                    pickOne.launch(images)
                } else {
                    pickMany.launch(images)
                }
            }
        },
        takeScanPicture = openCamera,
        chooseScanPicture = { id ->
            pendingScanField = id.value
            attachments.openApp(onMissing = { pendingScanField = null }) { pickOne.launch(images) }
        }
    )
}

/** Audio files through the system file picker (SAF), one or several while more than one clip may be added. */
@Composable
private fun rememberClipPicker(attachments: FormAttachments, clipCount: Int): () -> Unit {
    val remaining = ((attachments.limits.audio?.maxCount ?: 0) - clipCount).coerceAtLeast(1)
    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { attachments.editor.addClips(listOf(it)) }
    }
    val pickMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) attachments.editor.addClips(uris.take(remaining))
    }
    return {
        attachments.openApp { if (remaining == 1) pickOne.launch(AUDIO_TYPES) else pickMany.launch(AUDIO_TYPES) }
    }
}

private class Microphone(val record: () -> Unit, val dialogs: @Composable () -> Unit)

/**
 * Record with the microphone permission (`claude/main/permissions.md`, *Runtime requests*): a short explanation, then
 * Android's question; when it was denied for good, a way to the app settings. Picking audio files keeps working.
 */
@Composable
private fun rememberMicrophone(audio: AudioSession): Microphone {
    val context = LocalContext.current
    var explaining by rememberSaveable { mutableStateOf(false) }
    var turnedOff by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val askAgain = context.findActivity()?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        if (granted) {
            audio.startRecording()
        } else if (askAgain == false) {
            turnedOff = true
        }
    }
    return Microphone(
        record = {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) audio.startRecording() else explaining = true
        },
        dialogs = {
            if (explaining) {
                MicrophoneDialog(R.string.capture_microphone_explanation, R.string.capture_microphone_continue, {
                    explaining = false
                    request.launch(Manifest.permission.RECORD_AUDIO)
                }) { explaining = false }
            }
            if (turnedOff) {
                MicrophoneDialog(R.string.capture_microphone_off, R.string.capture_microphone_settings, {
                    turnedOff = false
                    context.openSystemSettings(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }) { turnedOff = false }
            }
        }
    )
}

@Composable
private fun MicrophoneDialog(text: Int, confirm: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.capture_microphone_title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } }
    )
}

/** Recording runs only while the form is visible; leaving it keeps the clip recorded so far. */
@Composable
private fun StopAudioWhenLeft(audio: AudioSession) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) audio.release()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            audio.release()
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val AUDIO_TYPES = arrayOf("audio/*")

/** All but [MediaEvent.SPACE_LOW], whose text names the space needed. */
private val MEDIA_MESSAGES = mapOf(
    MediaEvent.PHOTO_LIMIT to R.string.capture_photo_limit,
    MediaEvent.PHOTO_UNREADABLE to R.string.capture_photo_unreadable,
    MediaEvent.CLIP_LIMIT to R.string.capture_audio_limit,
    MediaEvent.CLIP_TOO_LONG to R.string.capture_audio_too_long,
    MediaEvent.CLIP_UNREADABLE to R.string.capture_audio_unreadable,
    MediaEvent.STORAGE_FULL to R.string.errors_storage_full,
    MediaEvent.SAVE_FAILED to R.string.errors_save_failed,
    MediaEvent.RECORDING_FAILED to R.string.capture_audio_recording_failed,
    MediaEvent.PLAYBACK_FAILED to R.string.capture_audio_playback_failed,
    MediaEvent.CODE_NOT_FOUND to R.string.capture_scan_not_found,
    MediaEvent.CODE_SEVERAL to R.string.capture_scan_several,
    MediaEvent.CODE_UNREADABLE to R.string.capture_scan_unreadable,
    MediaEvent.NO_APP to R.string.about_open_failed
)
