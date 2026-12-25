package com.businessdatamanager.core.export

import com.businessdatamanager.core.model.calc.CalcErrorCode
import com.businessdatamanager.core.model.text.TextRes
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** How numbers and dates of an export are written (`claude/main/localization.md` §7, *Export format region*). */
sealed interface ExportRegion {
    data class Localized(val locale: Locale) : ExportRegion

    /** Machine (ISO). */
    data object Machine : ExportRegion
}

/**
 * The user's choices for one export (`claude/features/settings.md`, *Export*).
 *
 * @property delimiter the CSV delimiter; `null` = the default of [region]
 * @property createdAt the generation time shown in the file
 */
data class ExportOptions(
    val texts: ExportTexts,
    val region: ExportRegion,
    val zone: ZoneId,
    val createdAt: Instant,
    val delimiter: Char? = null,
    val includeValueKeys: Boolean = false
)

/** The words of an export in the export language (`claude/main/localization.md` §7). */
interface ExportTexts {
    /** The export language. */
    val locale: Locale
    val yes: String
    val no: String
    val notSet: String

    /** Header parts of `MSG_GENERAL` and `BARCODE` columns. */
    val messenger: String
    val format: String

    /** Header part of the currency columns of a CSV file. */
    val currency: String

    /** The names of the two sheets; the second is also the title of the TXT summary. */
    val records: String
    val summary: String

    /** Label of the generation time. */
    val created: String

    /** The "verify results" note. */
    val verifyResults: String

    fun label(text: TextRes): String

    fun error(code: CalcErrorCode): String
}
