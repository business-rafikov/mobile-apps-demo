package com.businessdatamanager.feature.records.list

import com.businessdatamanager.core.forms.RelatedChoice

/** The records each kind of the filter form offers. */
internal class FilterFormChoices(
    val contacts: RelatedChoice,
    val categories: RelatedChoice,
    val locations: RelatedChoice
)
