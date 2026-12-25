package com.businessdatamanager.core.ui.legal

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.businessdatamanager.core.l10n.R

@get:StringRes
val LegalDocument.title: Int
    get() = when (this) {
        LegalDocument.TERMS -> R.string.about_legal_terms
        LegalDocument.PRIVACY -> R.string.about_legal_privacy
        LegalDocument.ADDENDUM -> R.string.about_legal_addendum
    }

/** The bundled [document] in the app language, or in English when it has none, with its placeholders filled. */
@Composable
fun rememberLegalDocument(document: LegalDocument): List<LegalBlock> {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(document, context, locale) {
        val legal = LegalTexts(context.assets)
        val appName = context.applicationInfo.loadLabel(context.packageManager).toString()
        LegalMarkdown.parse(
            legal.load(document, legal.language(locale)),
            LegalTexts.placeholders(appName, locale)
        )
    }
}
