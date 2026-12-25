package com.businessdatamanager.feature.locations.form

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.forms.FormPhotos
import com.businessdatamanager.core.forms.RecordFormActions
import com.businessdatamanager.core.forms.RecordFormFieldsSection
import com.businessdatamanager.core.forms.RecordFormScreen
import com.businessdatamanager.core.forms.RecordFormState
import com.businessdatamanager.core.forms.RelatedField
import com.businessdatamanager.core.forms.contactActions
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.feature.locations.CoordinatesCodec
import com.businessdatamanager.feature.locations.LocationFields

/** The location form (`claude/features/locations.md`, *Location form*). */
@Composable
internal fun LocationFormScreen(
    title: String,
    navigation: SectionNavigation,
    state: RecordFormState,
    actions: RecordFormActions,
    content: LocationFormContent,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null
) = RecordFormScreen(title, navigation, state, actions, content.media.state, modifier, snackbar) { enabled ->
    RecordFormFieldsSection(LocationFields.form.all, content.reader, state, currency = null, enabled, actions)
    CoordinatesSection(
        coordinates = state.list(LocationFields.COORDINATES).mapNotNull(CoordinatesCodec::decode),
        control = content.coordinates,
        enabled = enabled
    )
    FormPhotos(stringResource(R.string.form_photos_label), content.media, enabled)
    content.items(enabled)
    RelatedField(content.tasks, state.ids(LocationFields.TASKS), enabled) {
        actions.onListChange(LocationFields.TASKS, it)
    }
    RelatedField(
        choice = content.contacts,
        selected = state.ids(LocationFields.CONTACTS),
        enabled = enabled,
        actions = contactActions(content.createContact),
        onChange = { actions.onListChange(LocationFields.CONTACTS, it) }
    )
    RelatedField(content.categories, state.ids(LocationFields.CATEGORIES), enabled) {
        actions.onListChange(LocationFields.CATEGORIES, it)
    }
}
