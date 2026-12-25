package com.businessdatamanager.core.model.domain

import com.businessdatamanager.core.model.text.IconRes
import com.businessdatamanager.core.model.text.TextRes

/**
 * A section that the domain adds to the main page (`claude/main/ui.md`, *Domain sections and names*). Its screen is
 * bound separately, because `:core:model` has no UI.
 *
 * @property id a stable key, unique in the domain
 * @property isMain a large button after the common main sections; otherwise a smaller one before Settings
 */
data class DomainSection(val id: String, val name: TextRes, val icon: IconRes, val isMain: Boolean = false)
