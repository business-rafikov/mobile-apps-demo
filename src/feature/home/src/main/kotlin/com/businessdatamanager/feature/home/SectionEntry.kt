package com.businessdatamanager.feature.home

import com.businessdatamanager.core.model.text.IconRes

/** A section button of the main page. @property isMain one of the large buttons */
internal class SectionEntry(val name: String, val icon: IconRes, val isMain: Boolean, val onOpen: () -> Unit)
