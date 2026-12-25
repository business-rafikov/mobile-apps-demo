package com.businessdatamanager.core.ui.section

import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.export.ExportFormat
import com.businessdatamanager.core.model.export.ExportProfile
import com.businessdatamanager.core.model.text.TextRes
import org.junit.Assert.assertEquals
import org.junit.Test

class SectionNamesTest {
    @Test
    fun sectionsKeepTheirCommonNamesWithoutRenames() {
        val domain = Domain()

        assertEquals(R.string.home_section_items, domain.sectionName(CommonSection.ITEMS))
        assertEquals(R.string.home_section_settings, domain.sectionName(CommonSection.SETTINGS))
        assertEquals(R.string.home_action_new_item, domain.newItemName())
    }

    @Test
    fun aDomainRenamesOnlyTheSectionsItNames() {
        val domain = Domain(renames = mapOf(CommonSection.ITEMS to TextRes(VEHICLES)), newItem = TextRes(NEW_VEHICLE))

        assertEquals(VEHICLES, domain.sectionName(CommonSection.ITEMS))
        assertEquals(R.string.home_section_contacts, domain.sectionName(CommonSection.CONTACTS))
        assertEquals(NEW_VEHICLE, domain.newItemName())
    }

    @Test
    fun everySectionHasItsOwnNameAndIcon() {
        val domain = Domain()

        assertEquals(CommonSection.entries.size, CommonSection.entries.map { domain.sectionName(it) }.toSet().size)
        assertEquals(CommonSection.entries.size, CommonSection.entries.map { it.illustration }.toSet().size)
    }

    @Test
    fun itemsTasksAndContactsAreTheMainSections() {
        assertEquals(
            listOf(CommonSection.ITEMS, CommonSection.TASKS, CommonSection.CONTACTS),
            CommonSection.entries.filter { it.isMain }
        )
    }

    private class Domain(
        private val renames: Map<CommonSection, TextRes> = emptyMap(),
        private val newItem: TextRes? = null
    ) : DomainConfig {
        override val domainId = "test"
        override val fields = emptyList<Nothing>()
        override val calculations = emptyList<Nothing>()
        override val exportProfiles = emptyMap<ExportFormat, ExportProfile>()
        override val retentionDateField = null
        override val photoPolicy = PhotoPolicy.NONE
        override val audioPolicy = null
        override val listFields = emptyList<Nothing>()
        override val sortOptions = emptyList<Nothing>()
        override val filters = emptyList<Nothing>()
        override val searchFields = emptyList<Nothing>()
        override val sectionNames get() = renames
        override val newItemName get() = newItem
    }

    private companion object {
        const val VEHICLES = 1
        const val NEW_VEHICLE = 2
    }
}
