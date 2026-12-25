package com.businessdatamanager.feature.settings.about

import android.content.Context
import com.businessdatamanager.core.l10n.R
import com.businessdatamanager.core.model.config.DomainProperties
import com.businessdatamanager.core.model.config.LegalDocs
import com.businessdatamanager.core.ui.legal.LegalDocument
import com.businessdatamanager.core.ui.legal.LegalTexts
import com.businessdatamanager.core.ui.legal.title
import com.businessdatamanager.feature.settings.SettingEntry
import com.businessdatamanager.feature.settings.SettingGroup

/** What the About entries open. */
internal class AboutActions(
    val openLegal: (LegalDocument) -> Unit,
    val openContacts: () -> Unit,
    val openLicences: () -> Unit,
    val openDiagnostics: () -> Unit,
    val clearDiagnostics: () -> Unit
)

/**
 * What the About section shows about this build.
 *
 * @property documents the bundled legal documents, the addendum only when the domain has one
 * @property year the year of the build
 */
internal class AboutFacts(val documents: List<LegalDocument>, val version: String, val year: Int, val company: String) {
    companion object {
        fun of(context: Context): AboutFacts {
            val legal = LegalTexts(context.assets)
            return AboutFacts(
                documents = legal.documents(legal.language(context.resources.configuration.locales[0])),
                version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
                year = LegalDocs.COPYRIGHT_YEAR,
                company = DomainProperties.LEGAL_COMPANY_NAME
            )
        }
    }
}

/** The About section (`claude/features/settings.md`). */
internal class AboutEntries(
    private val context: Context,
    private val facts: AboutFacts,
    private val actions: AboutActions
) {
    fun group() = SettingGroup(
        text(R.string.about_title),
        facts.documents.map { SettingEntry.Action(text(it.title)) { actions.openLegal(it) } } +
            listOf(
                SettingEntry.Action(text(R.string.about_contacts), actions.openContacts),
                SettingEntry.Action(text(R.string.about_licences), actions.openLicences),
                SettingEntry.Action(text(R.string.about_diagnostics_send), actions.openDiagnostics),
                SettingEntry.Action(text(R.string.about_diagnostics_clear), actions.clearDiagnostics),
                SettingEntry.Info(text(R.string.about_version), facts.version),
                SettingEntry.Info(
                    context.getString(R.string.about_copyright, facts.year.toString(), facts.company),
                    value = null
                )
            )
    )

    private fun text(id: Int) = context.getString(id)
}
