package com.businessdatamanager.core.ui.component

/**
 * One entry of a [SearchableListDialog].
 *
 * @property matches whether the entry matches a non-blank search text
 */
class SelectionEntry(val key: String, val label: String, val matches: (String) -> Boolean)

/**
 * An action of a selection list besides choosing (`claude/features/capture.md`, *Selecting related records*), e.g.
 * creating a contact: [onClick] gets the search text, and the list closes keeping what is chosen.
 */
class SelectionAction(val text: String, val onClick: (searchText: String) -> Unit)
