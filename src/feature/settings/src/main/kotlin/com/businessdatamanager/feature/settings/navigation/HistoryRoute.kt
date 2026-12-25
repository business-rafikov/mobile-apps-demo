package com.businessdatamanager.feature.settings.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.settings.history.HistoryScreen
import com.businessdatamanager.feature.settings.history.HistoryViewModel
import kotlinx.serialization.Serializable

/** Settings → Data → Exported and shared files. */
@Serializable
data object HistoryRoute

fun NavGraphBuilder.historyScreen(navigation: SectionNavigation) {
    composable<HistoryRoute> { History(hiltViewModel(), navigation) }
}

@Composable
private fun History(viewModel: HistoryViewModel, navigation: SectionNavigation) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    HistoryScreen(entries, navigation)
}
