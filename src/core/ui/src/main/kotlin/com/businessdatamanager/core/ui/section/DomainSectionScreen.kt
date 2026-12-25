package com.businessdatamanager.core.ui.section

import androidx.compose.runtime.Composable
import com.businessdatamanager.core.model.domain.DomainSection

/**
 * The screen of a section that the domain declares (`DomainConfig.sections`). The domain module binds one into the Hilt
 * set of these for every section (`claude/decisions/0007-domain-sections-and-settings.md`).
 *
 * @property sectionId the [DomainSection.id]
 * @property content usually a [SectionScaffold], which offers the given Back and Home
 */
class DomainSectionScreen(val sectionId: String, val content: @Composable (SectionNavigation) -> Unit)
