package com.businessdatamanager.core.model.domain

/**
 * The common sections of the main page (`claude/main/ui.md`, *Main page*). Their internal names stay the same in code
 * and databases; a domain changes only the names shown ([DomainConfig.sectionNames]).
 */
enum class CommonSection {
    ITEMS,
    TASKS,
    CONTACTS,
    GROUPS,
    CATEGORIES,
    LOCATIONS,
    SETTINGS;

    /** Items, Tasks and Contacts are the emphasised main sections; the others are additional sections. */
    val isMain: Boolean get() = this == ITEMS || this == TASKS || this == CONTACTS
}
