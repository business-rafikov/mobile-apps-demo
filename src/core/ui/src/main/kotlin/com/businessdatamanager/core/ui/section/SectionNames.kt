package com.businessdatamanager.core.ui.section

import androidx.annotation.StringRes
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.ui.icon.Illustration

/** The displayed name of [section]: the domain's own name, otherwise the common one (`claude/main/ui.md`). */
@StringRes
fun DomainConfig.sectionName(section: CommonSection): Int = sectionNames[section]?.resId ?: section.commonName

/** The name of the New item button and of a new item's form. */
@StringRes
fun DomainConfig.newItemName(): Int = newItemName?.resId ?: R.string.home_action_new_item

/** The icon of the section's button and of its list. */
val CommonSection.illustration: Illustration
    get() = when (this) {
        CommonSection.ITEMS -> Illustration.ITEMS
        CommonSection.TASKS -> Illustration.TASKS
        CommonSection.CONTACTS -> Illustration.CONTACTS
        CommonSection.GROUPS -> Illustration.GROUPS
        CommonSection.CATEGORIES -> Illustration.CATEGORIES
        CommonSection.LOCATIONS -> Illustration.LOCATIONS
        CommonSection.SETTINGS -> Illustration.SETTINGS
    }

private val CommonSection.commonName: Int
    get() = when (this) {
        CommonSection.ITEMS -> R.string.home_section_items
        CommonSection.TASKS -> R.string.home_section_tasks
        CommonSection.CONTACTS -> R.string.home_section_contacts
        CommonSection.GROUPS -> R.string.home_section_groups
        CommonSection.CATEGORIES -> R.string.home_section_categories
        CommonSection.LOCATIONS -> R.string.home_section_locations
        CommonSection.SETTINGS -> R.string.home_section_settings
    }
