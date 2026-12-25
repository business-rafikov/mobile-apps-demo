package com.businessdatamanager.feature.home.navigation

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.model.domain.CommonSection
import com.businessdatamanager.core.model.domain.DomainSection
import com.businessdatamanager.core.ui.section.illustration
import com.businessdatamanager.feature.home.HomeScreen
import com.businessdatamanager.feature.home.SectionEntry
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

/**
 * The main page, the start destination after onboarding (`claude/main/ui.md`, *Main page*).
 *
 * @param title the app name
 * @param sectionName the displayed name of each section, after the domain's renames
 * @param domainSections the domain's own sections, after the common main ones or before Settings
 * @param notice a closable message above the buttons; usually nothing
 */
fun NavGraphBuilder.homeScreen(
    @StringRes title: Int,
    @StringRes newItemName: Int,
    sectionName: (CommonSection) -> Int,
    onNewItem: () -> Unit,
    onOpen: (CommonSection) -> Unit,
    domainSections: List<DomainSection>,
    onOpenDomainSection: (DomainSection) -> Unit,
    notice: @Composable () -> Unit
) {
    composable<HomeRoute> {
        HomeScreen(
            title = stringResource(title),
            newItemName = stringResource(newItemName),
            sections = sectionEntries(
                common = CommonSection.entries.map { section ->
                    SectionEntry(stringResource(sectionName(section)), section.illustration.icon, section.isMain) {
                        onOpen(section)
                    }
                },
                domain = domainSections.map { section ->
                    SectionEntry(stringResource(section.name.resId), section.icon, section.isMain) {
                        onOpenDomainSection(section)
                    }
                }
            ),
            onNewItem = onNewItem,
            notice = notice
        )
    }
}

/** The [domain] sections come before Settings, the last common one. */
internal fun sectionEntries(common: List<SectionEntry>, domain: List<SectionEntry>) =
    common.dropLast(1) + domain + common.takeLast(1)
