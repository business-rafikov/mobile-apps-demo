package com.businessdatamanager.core.export

import com.businessdatamanager.core.data.AudioService
import com.businessdatamanager.core.data.Owner
import com.businessdatamanager.core.data.OwnerTable
import com.businessdatamanager.core.data.PhotoService
import com.businessdatamanager.core.model.record.RecordId
import java.io.InputStream
import java.nio.channels.Channels

/**
 * @property size the size of the stored file in bytes, for the progress and the free-space check
 * @property open decrypts while it is read; the caller closes it
 */
class ExportAttachment(
    val folder: String,
    val extension: String,
    val size: Long = 0,
    val open: suspend () -> InputStream
)

/** The photos and clips to pack with the exported records. */
fun interface ExportAttachments {
    suspend fun of(id: RecordId): List<ExportAttachment>
}

/**
 * "Include photos" and "Include audio" (`claude/features/export.md`, *Photos and audio*) from the common services.
 *
 * @param table whose photos and clips the exported records own
 */
class LinkedAttachments(
    private val photos: PhotoService,
    private val audio: AudioService,
    private val table: OwnerTable,
    private val includePhotos: Boolean,
    private val includeAudio: Boolean
) : ExportAttachments {
    override suspend fun of(id: RecordId): List<ExportAttachment> {
        val owner = Owner(table, id.value)
        val pictures = if (includePhotos) photos.list(owner) else emptyList()
        val clips = if (includeAudio) audio.list(owner) else emptyList()
        return pictures.map { photo ->
            ExportAttachment("photos", photo.mimeType.extension, photos.size(photo.id)) { photos.open(photo.id) }
        } + clips.map { clip ->
            ExportAttachment("audio", "m4a", audio.size(clip.id)) { Channels.newInputStream(audio.open(clip.id)) }
        }
    }
}
