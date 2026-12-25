package com.businessdatamanager.core.data

import com.businessdatamanager.core.data.MediaSamples.SECRET
import com.businessdatamanager.core.data.MediaSamples.box
import com.businessdatamanager.core.data.backup.RestoredMedia
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Photos and clips of a backup that did not come from the app (claude/data/data-lifecycle.md, *Backup & restore*). */
class RestoredMediaTest {
    private fun restored(name: String, content: ByteArray) =
        RestoredMedia.checked(name, content.inputStream()).use { it.readBytes() }

    private fun assertRefused(name: String, content: ByteArray) {
        assertThrows(IllegalArgumentException::class.java) { restored(name, content) }
    }

    private fun ByteArray.text() = toString(Charsets.ISO_8859_1)

    @Test
    fun photosLoseTheirMetadataAndNothingElse() {
        assertArrayEquals(MediaSamples.jpeg(1), restored("a.jpg", MediaSamples.jpeg(1)))
        assertArrayEquals(MediaSamples.jpeg(1), restored("a.jpg", MediaSamples.jpeg(1, metadata = true)))
        assertArrayEquals(MediaSamples.webp(1), restored("a.webp", MediaSamples.webp(1)))
        assertArrayEquals(MediaSamples.webp(1), restored("a.webp", MediaSamples.webp(1, metadata = true)))
    }

    @Test
    fun clipsKeepOnlyArtistAndCopyright() {
        fun tags(comment: String) = box(
            "udta",
            box("\u00A9xyz", SECRET.toByteArray()) + box(
                "meta",
                ByteArray(4) + box("hdlr", ByteArray(4)) + box(
                    "ilst",
                    box("\u00A9ART", "Artist".toByteArray()) + box("cprt", "Label".toByteArray()) +
                        box("\u00A9cmt", comment.toByteArray())
                )
            )
        )
        val clip = MediaSamples.mp4(1, tags(SECRET) + box("uuid", SECRET.toByteArray()))

        val clean = restored("a.m4a", clip)

        assertEquals("positions stay right", clip.size, clean.size)
        assertFalse(clean.text().contains(SECRET))
        assertTrue(clean.text().contains("Artist"))
        assertTrue(clean.text().contains("Label"))
        assertArrayEquals(MediaSamples.mp4(1), restored("a.m4a", MediaSamples.mp4(1)))
        assertArrayEquals(MediaSamples.mp4(1), restored("a.m4a", MediaSamples.mp4(1, madeAt = 7)))
        assertArrayEquals("cleaning again changes nothing", clean, restored("a.m4a", clean))
    }

    @Test
    fun otherAndDamagedFilesAreRefused() {
        val samples = mapOf(
            "a.jpg" to MediaSamples.jpeg(1),
            "a.webp" to MediaSamples.webp(1),
            "a.m4a" to MediaSamples.mp4(1)
        )
        samples.forEach { (name, content) ->
            assertRefused(name, ByteArray(0))
            assertRefused(name, "<html><body>".toByteArray())
            samples.filterKeys { it != name }.values.forEach { assertRefused(name, it) }
        }
        assertRefused("a.jpg", MediaSamples.jpeg(1).copyOf(20))
        assertRefused("a.webp", MediaSamples.webp(1).copyOf(40))
        assertRefused("a.m4a", MediaSamples.mp4(1).copyOf(30))
        assertRefused("a.m4a", box("ftyp", ByteArray(4)) + byteArrayOf(0x7F, 0, 0, 0) + "moov".toByteArray())
    }
}
