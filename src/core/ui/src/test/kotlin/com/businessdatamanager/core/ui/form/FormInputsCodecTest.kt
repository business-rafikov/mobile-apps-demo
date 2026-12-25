package com.businessdatamanager.core.ui.form

import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.field.FieldDefinition
import com.businessdatamanager.core.model.field.FieldId
import com.businessdatamanager.core.model.field.FieldType
import com.businessdatamanager.core.model.text.TextRes
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FormInputsCodecTest {
    private val phones = LibPhoneNumbers.create(ApplicationProvider.getApplicationContext())
    private val slack = FieldId("slack")
    private val phone = FieldId("phone")
    private val reader = FormReader(
        listOf(
            FieldDefinition(slack, TextRes(R.string.home_action_new_item), FieldType.MSG_SLACK),
            FieldDefinition(phone, TextRes(R.string.home_action_new_item), FieldType.PHONE_E164)
        ),
        phones
    )

    /** A messenger input has a "kind" of its own, which must not clash with the encoding's class discriminator. */
    @Test
    fun messengerInputsSurviveTheRoundTrip() {
        val inputs = mapOf(
            slack to FieldInput.Messenger(text = "U012AB345CD", kind = "USERNAME", workspace = "example"),
            phone to FieldInput.Phone("030 123456", chosenRegion = "DE")
        )

        assertEquals(inputs, FormInputsCodec.decode(FormInputsCodec.encode(inputs), reader))
    }
}
