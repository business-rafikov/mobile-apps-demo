package com.businessdatamanager.core.ui.legal

import android.content.res.AssetManager
import com.businessdatamanager.core.model.config.DomainProperties
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The legal documents bundled as assets `legal/<lang>/<file>.md` by build-logic (claude/main/legal-texts.md). */
enum class LegalDocument(val fileName: String) {
    TERMS("terms_of_use.md"),
    PRIVACY("privacy_policy.md"),
    ADDENDUM("domain_addendum.md")
}

/** Reads the bundled legal documents in the app language, with English as the fallback language. */
class LegalTexts(private val assets: AssetManager) {
    /** The language whose documents are shown for [appLocale]: its own if bundled, otherwise English. */
    fun language(appLocale: Locale): String {
        val bundled = assets.list(ASSET_DIR).orEmpty().toSet()
        return listOf(appLocale.toLanguageTag(), appLocale.language).firstOrNull { it in bundled } ?: FALLBACK
    }

    /** The documents of [language] in display order; the addendum only when the domain has one. */
    fun documents(language: String): List<LegalDocument> {
        val files = assets.list("$ASSET_DIR/$language").orEmpty().toSet()
        return LegalDocument.entries.filter { it.fileName in files }
    }

    /** @throws IOException when the document is not bundled */
    fun load(document: LegalDocument, language: String): String =
        assets.open("$ASSET_DIR/$language/${document.fileName}").bufferedReader(Charsets.UTF_8).use { it.readText() }

    companion object {
        const val FALLBACK = "en"
        private const val ASSET_DIR = "legal"

        /**
         * Placeholder values at display time (claude/main/legal-texts.md, *Placeholders*): the publisher's details from
         * the domain properties, the effective date in [locale]'s long date format and the app name.
         */
        fun placeholders(appName: String, locale: Locale): Map<String, String> = mapOf(
            "[APP_NAME]" to appName,
            "[COMPANY_NAME]" to DomainProperties.LEGAL_COMPANY_NAME,
            "[COMPANY_ADDRESS]" to DomainProperties.LEGAL_COMPANY_ADDRESS,
            "[CONTACT_EMAIL]" to DomainProperties.SUPPORT_EMAIL,
            "[EFFECTIVE_DATE]" to LocalDate.parse(DomainProperties.LEGAL_EFFECTIVE_DATE)
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)),
            "[GOVERNING_LAW]" to DomainProperties.LEGAL_GOVERNING_LAW,
            "[COURTS]" to DomainProperties.LEGAL_COURTS,
            "[LIABILITY_CAP_AMOUNT]" to DomainProperties.LEGAL_LIABILITY_CAP
        )
    }
}
