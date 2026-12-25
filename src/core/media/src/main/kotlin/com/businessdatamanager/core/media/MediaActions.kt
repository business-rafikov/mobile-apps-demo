package com.businessdatamanager.core.media

/** What the photo and audio sections need from the screen. */
class MediaActions(
    val takePhoto: () -> Unit,
    val pickPhotos: () -> Unit,
    val movePhoto: (String, Int) -> Unit,
    val removePhoto: (String) -> Unit,
    val record: () -> Unit,
    val stopRecording: () -> Unit,
    val pickClips: () -> Unit,
    val play: (String) -> Unit,
    val stopPlayback: () -> Unit,
    val moveClip: (String, Int) -> Unit,
    val removeClip: (String) -> Unit
)
