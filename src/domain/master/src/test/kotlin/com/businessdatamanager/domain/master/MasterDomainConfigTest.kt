package com.businessdatamanager.domain.master

import com.businessdatamanager.core.model.domain.DomainConfigChecker
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.field.FieldType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterDomainConfigTest {
    private val config = MasterDomainConfig()

    @Test
    fun configIsConsistent() {
        assertEquals(emptyList<Any>(), DomainConfigChecker.check(config))
    }

    @Test
    fun fieldsMatchTheSpecification() {
        assertEquals(
            listOf(
                "title", "description", "rate", "enabled", "phone", "photos", "voice_notes", "reference_qr", "barcode"
            ),
            config.fields.map { it.id.value }
        )
        val sensitive = config.fields.filter { it.sensitive }.map { it.id.value }
        assertEquals(listOf("description", "phone", "voice_notes", "reference_qr"), sensitive)
        assertEquals(FieldType.PHONE_E164, config.fields.single { it.id == MasterFields.PHONE }.type)
    }

    @Test
    fun everyFormatExportsEveryFieldAndOnlyTheRecordCount() {
        ExportFormat.entries.forEach { format ->
            val profile = config.exportProfiles.getValue(format)
            assertEquals(config.fields.size, profile.items.size)
            assertEquals(listOf("record_count"), profile.summary.map { it.id })
        }
        assertTrue(config.calculations.isEmpty())
    }

    @Test
    fun retentionByCreationTime() {
        assertNull(config.retentionDateField)
    }

    @Test
    fun photoAndAudioLimits() {
        assertEquals(10, config.photoPolicy.maxCount)
        assertEquals(3, config.audioPolicy.maxCount)
        assertEquals(120L, config.audioPolicy.maxClipDuration.inWholeSeconds)
    }
}
