package com.businessdatamanager.core.data.backup

import com.businessdatamanager.core.data.Coordinates
import com.businessdatamanager.core.data.Validation
import com.businessdatamanager.core.model.field.messenger.MessengerService
import java.math.BigDecimal

private const val MAX_KEY = 50
private val KEY = Regex("[A-Za-z_]{1,$MAX_KEY}")
private val DEGREES = Regex("-?[0-9]{1,3}\\.[0-9]{${Coordinates.FRACTION_DIGITS}}")

/**
 * A column of the dump, named like the table's column.
 *
 * @property text checks a text value and returns what is stored; `null` for a number
 * @property number checks a number; `null` for a text
 * @property isPast a time when something happened ([RestoredTimes.past])
 */
internal class BackupColumn(
    val name: String,
    val isRequired: Boolean,
    val text: ((String) -> String)? = null,
    val number: ((Long) -> Boolean)? = null,
    val isPast: Boolean = false
)

internal fun id(name: String = BackupTables.ID, isRequired: Boolean = true) =
    text(name, isRequired) { value -> value.also { Validation.requireUuid(it, name) } }

internal fun name() = text("name") { Validation.text(it, Validation.MAX_NAME, "name") }

/** A stored key; unknown ones are kept and read back with their documented fallback. */
internal fun key(name: String) = text(name) { value -> value.also { require(KEY.matches(it)) { name } } }

internal fun messenger(name: String, service: MessengerService) = text(name, isRequired = false) { value ->
    value.also {
        val isPhone = service.acceptsPhone && it.startsWith("+")
        if (isPhone) Validation.requireE164(it, name) else require(service.username.accepts(it)) { name }
    }
}

internal fun degrees(name: String, max: BigDecimal) = text(name) { value ->
    value.also { require(DEGREES.matches(it) && BigDecimal(it).abs() <= max) { name } }
}

internal fun flag(name: String) = number(name) { it in 0..1 }

internal fun number(name: String, check: (Long) -> Boolean) = BackupColumn(name, isRequired = true, number = check)

internal fun text(name: String, isRequired: Boolean = true, check: (String) -> String) =
    BackupColumn(name, isRequired, text = check)

internal fun String.limited(max: Int) = also { Validation.requireLength(it, max, "value") }
