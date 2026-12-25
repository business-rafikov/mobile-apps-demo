package com.businessdatamanager.core.export

import android.content.Context
import android.content.res.Configuration
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.calc.CalcErrorCode
import com.businessdatamanager.core.model.text.TextRes
import java.util.Locale

/**
 * [ExportTexts] from the string resources of the export language, whatever the app language is
 * (`claude/main/localization.md` §7).
 *
 * @param title the displayed name of the exported section
 */
class ResourceExportTexts(context: Context, override val locale: Locale, title: Int) : ExportTexts {
    private val resources = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(this@ResourceExportTexts.locale) }
    ).resources

    override val yes = text(R.string.form_boolean_yes)
    override val no = text(R.string.form_boolean_no)
    override val notSet = text(R.string.form_value_not_set)
    override val messenger = text(R.string.form_messenger_name_label)
    override val format = text(R.string.export_format_label)
    override val currency = text(R.string.form_currency_title)
    override val records = text(title)
    override val summary = text(R.string.export_file_summary)
    override val created = text(R.string.export_file_created)
    override val verifyResults = text(R.string.calculation_verify_results)

    override fun label(text: TextRes): String = text(text.resId)

    override fun error(code: CalcErrorCode): String = text(
        when (code) {
            CalcErrorCode.DIVISION_BY_ZERO -> R.string.calculation_error_division_by_zero
            CalcErrorCode.OVERFLOW -> R.string.calculation_error_overflow
            CalcErrorCode.INVALID_INPUT -> R.string.calculation_error_invalid_input
        }
    )

    private fun text(id: Int) = resources.getString(id)
}

/** Creates the [ExportTexts] of an export language and a section title. */
fun interface ExportTextsFactory {
    fun create(locale: Locale, title: Int): ExportTexts
}
