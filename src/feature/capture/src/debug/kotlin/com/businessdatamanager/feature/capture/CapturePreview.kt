package com.businessdatamanager.feature.capture

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.businessdatamanager.core.forms.FormMedia
import com.businessdatamanager.core.forms.FormMediaState
import com.businessdatamanager.core.forms.RelatedChoice
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.media.MediaActions
import com.businessdatamanager.core.model.domain.PhotoPolicy
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.ui.form.FormReader
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import com.businessdatamanager.core.ui.phone.PhoneSupport
import com.businessdatamanager.core.ui.preview.ScreenPreviews
import com.businessdatamanager.core.ui.section.SectionNavigation
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme

@ScreenPreviews
@Composable
internal fun CapturePreview() = BusinessDataManagerTheme {
    val fields = listOf(
        FieldDefinition(FieldId("title"), TextRes(R.string.home_section_items), FieldType.TEXT, required = true),
        FieldDefinition(FieldId("flag"), TextRes(R.string.form_boolean_yes), FieldType.BOOLEAN)
    )
    val context = LocalContext.current
    val reader = remember { FormReader(fields, LibPhoneNumbers.create(context)) }
    CaptureScreen(
        title = stringResource(R.string.home_action_new_item),
        navigation = SectionNavigation(onBack = {}, onHome = {}),
        fields = fields,
        calculations = {},
        reader = reader,
        state = CaptureUiState(reader.emptyInputs()),
        currency = null,
        phoneSupport = PhoneSupport(),
        snackbar = SnackbarHostState(),
        onInputChange = { _, _ -> },
        onBlur = {},
        onSave = {},
        onResume = {},
        onDismissResumable = {},
        onDiscard = {},
        media = FormMedia(
            FormMediaState(photoPolicy = PhotoPolicy(minCount = 0, maxCount = 1)),
            MediaActions({}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, { _, _ -> }, {})
        ) { null },
        onReadScan = {},
        onDelete = null,
        related = RelatedChoices(
            categories = choice(R.string.home_section_categories, R.string.categories_item_choose),
            contacts = choice(R.string.home_section_contacts, R.string.contacts_item_choose)
        ),
        onRelatedChange = { _, _ -> },
        createContact = { _, _ -> }
    )
}

@Composable
private fun choice(label: Int, choose: Int) =
    RelatedChoice(stringResource(label), emptyList(), noneText = R.string.form_value_not_set, chooseText = choose)
