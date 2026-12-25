package com.businessdatamanager.core.model.record

import com.businessdatamanager.core.model.field.RecordValues
import java.time.Instant

/** A saved record as common code sees it: generic values generated from the domain's field definitions. */
data class Record(val id: RecordId, val values: RecordValues, val createdAt: Instant, val updatedAt: Instant)
