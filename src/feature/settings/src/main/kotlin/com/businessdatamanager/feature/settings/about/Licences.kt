package com.businessdatamanager.feature.settings.about

import android.content.Context
import androidx.annotation.RawRes
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.entity.Library

/** @property text the full text when the app has it; otherwise the page links to [url] */
internal data class LicenceText(val name: String, val text: String?, val url: String?)

/** One library or asset of the app. */
internal data class LicensedItem(
    val id: String,
    val name: String,
    val version: String?,
    val website: String?,
    val licences: List<LicenceText>
) {
    /** A licence without a name of its own is only a link. */
    val licenceNames: String get() = licences.map { it.name }.filter { it.isNotBlank() }.distinct().joinToString()
}

/** The licence data that the build generates (`claude/main/architecture.md`, *Open-source licenses screen*). */
internal object Licences {
    fun load(context: Context, @RawRes data: Int): List<LicensedItem> =
        parse(context.resources.openRawResource(data).bufferedReader(Charsets.UTF_8).use { it.readText() })

    fun parse(json: String): List<LicensedItem> =
        Libs.Builder().withJson(json).build().libraries.map(::item).sortedBy { it.name.lowercase() }

    private fun item(library: Library) = LicensedItem(
        id = library.uniqueId,
        name = library.name,
        version = library.artifactVersion?.takeIf { it.isNotBlank() },
        website = library.website?.takeIf { it.startsWith(HTTPS) },
        licences = library.licenses.map { licence ->
            LicenceText(
                name = licence.name,
                text = licence.licenseContent?.takeIf { it.isNotBlank() },
                url = licence.url?.takeIf { it.startsWith(HTTPS) }
            )
        }
    )

    private const val HTTPS = "https://"
}
