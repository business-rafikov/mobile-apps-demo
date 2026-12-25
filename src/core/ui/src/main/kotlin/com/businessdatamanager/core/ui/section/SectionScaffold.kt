package com.businessdatamanager.core.ui.section

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.R as UiR
import com.businessdatamanager.core.ui.icon.IllustratedIcon
import com.businessdatamanager.core.ui.icon.Illustration

/**
 * The frame of every screen below the main page: a top bar with Back, the [title] and Home, then the [content] over the
 * full screen height (`claude/main/ui.md`, *Navigation*).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionScaffold(
    title: String,
    navigation: SectionNavigation,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = navigation.onBack) {
                        Icon(painterResource(UiR.drawable.ic_action_back), stringResource(R.string.common_back))
                    }
                },
                actions = {
                    actions()
                    IconButton(onClick = navigation.onHome) {
                        IllustratedIcon(Illustration.HOME, stringResource(R.string.common_action_home))
                    }
                }
            )
        },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
        content = content
    )
}
