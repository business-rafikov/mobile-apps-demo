package com.businessdatamanager.feature.home.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.ui.section.DomainSectionScreen
import com.businessdatamanager.core.ui.section.SectionNavigation
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.serialization.Serializable

/** A section of the domain (`claude/main/ui.md`, *Domain sections and names*). */
@Serializable
data class DomainSectionRoute(val sectionId: String)

/** The set is empty for a domain without sections of its own. */
@Module
@InstallIn(SingletonComponent::class)
internal interface DomainSectionsModule {
    @Multibinds
    fun domainSectionScreens(): Set<DomainSectionScreen>
}

/** The screen of each declared section. A section without exactly one screen is a mistake of the domain module. */
fun DomainConfig.sectionScreens(screens: Set<DomainSectionScreen>): Map<String, DomainSectionScreen> {
    val declared = sections.map { it.id }.sorted()
    check(declared == screens.map { it.sectionId }.sorted()) { "Every domain section needs exactly one screen" }
    return screens.associateBy { it.sectionId }
}

/** One destination for all sections of the domain, opened with a [DomainSectionRoute]. */
fun NavGraphBuilder.domainSections(screens: Map<String, DomainSectionScreen>, navigation: SectionNavigation) {
    composable<DomainSectionRoute> { entry ->
        screens.getValue(entry.toRoute<DomainSectionRoute>().sectionId).content(navigation)
    }
}
