package com.businessdatamanager.buildlogic.config

import groovy.json.JsonSlurper

/**
 * The target languages of every domain app, read from the language catalog [CATALOG_FILE] (claude/main/localization.md
 * §2, *Target languages*), the one data file the app's language list uses too. `supportedLanguages` may list only
 * these tags.
 */
object TargetLanguages {
    /** The language catalog, relative to the Gradle root. */
    const val CATALOG_FILE = "core/ui/src/main/assets/languages.json"

    private val REGION_TAG = Regex("[a-z]{2}-[A-Z]{2}")

    /** Every language tag of the catalog, Latin variants included, in catalog order. */
    fun parse(catalogJson: String): List<String> {
        val root = JsonSlurper().parseText(catalogJson) as Map<*, *>
        return (root["languages"] as List<*>).map { (it as Map<*, *>)["tag"] as String }
    }

    /**
     * The Android resource qualifier of [tag] for `localeFilters` and resource folders: two-letter languages as they
     * are, Indonesian as Android's legacy `in`, a language with a region as `fa-rAF`, and tags with a script or a
     * three-letter language in BCP-47 form (`b+hi+Latn`, `b+fil`).
     */
    fun resourceQualifier(tag: String): String = when {
        tag == "id" -> "in"
        '-' !in tag && tag.length == 2 -> tag
        REGION_TAG.matches(tag) -> tag.replace("-", "-r")
        else -> "b+" + tag.replace('-', '+')
    }
}
