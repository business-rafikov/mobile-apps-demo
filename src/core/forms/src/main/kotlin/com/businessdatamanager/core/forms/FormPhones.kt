package com.businessdatamanager.core.forms

import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.diagnostics.attempt
import com.businessdatamanager.core.model.field.FieldValue
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.model.field.RecordValues
import com.businessdatamanager.core.model.field.messenger.ContactKind
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.ui.phone.PhoneSupport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * What the phone input controls of a form need. The country list loads libphonenumber's metadata, so it is built on
 * [background].
 */
fun phoneSupport(
    phones: PhoneNumbers,
    settings: SettingsRepository,
    background: CoroutineDispatcher
): Flow<PhoneSupport> = combine(
    flow { emit(phones.supportedRegions()) }.flowOn(background),
    settings.recentPhoneRegions,
    settings.diacriticInsensitiveSearch
) { regions, recent, fold -> PhoneSupport(regions, recent, fold) }

/**
 * Remembers the countries of the saved phone numbers, messenger numbers too, for the recent block of the phone input
 * control. The record is already saved, so a failure is only recorded.
 */
suspend fun SettingsRepository.rememberPhoneRegions(
    values: RecordValues,
    phones: PhoneNumbers,
    diagnostics: Diagnostics
) {
    diagnostics.attempt("settings.recent_regions.save_failed", "settings") {
        usedPhoneRegions(values, phones).forEach { addRecentPhoneRegion(it) }
    }
}

internal fun usedPhoneRegions(values: RecordValues, phones: PhoneNumbers): List<String> =
    values.values.mapNotNull { value ->
        when (value) {
            is FieldValue.Phone -> value.value.takeIf { it.startsWith('+') }
            is FieldValue.Messenger -> value.contact.identifier.takeIf { value.contact.kind == ContactKind.PHONE }
            else -> null
        }
    }.mapNotNull(phones::regionOf).distinct()
