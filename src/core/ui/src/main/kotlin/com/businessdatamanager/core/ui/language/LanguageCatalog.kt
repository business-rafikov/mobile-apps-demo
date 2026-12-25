package com.businessdatamanager.core.ui.language

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * One language of the catalog. A Latin variant ([latinOf] set) has no countries of its own and is in no group by
 * itself: it takes the countries and groups of its language.
 *
 * @property englishName the English name, searchable in every app language
 * @property script the ISO 15924 script code of its texts
 */
data class CatalogLanguage(
    val tag: String,
    val englishName: String,
    val script: String,
    val countries: Set<String>,
    val latinOf: String?
)

/**
 * The language catalog (claude/main/localization.md §2, §3): every target language with its script and the countries
 * where it is used natively (`assets/languages.json`, also read by the build logic), and the members of each
 * language-list group by group id (`assets/language_groups.json`).
 */
class LanguageCatalog(val languages: List<CatalogLanguage>, val groupMembers: Map<String, Set<String>>) {
    private val byTag = languages.associateBy { it.tag }

    fun englishName(tag: String): String? = byTag[tag]?.englishName

    /** The groups that hold any of [shipped], each with its shipped languages, in no particular order. */
    fun groups(shipped: List<String>): List<Pair<LanguageGroup, List<String>>> = LanguageGroup.entries
        .map { group -> group to shipped.filter { base(it)?.tag in groupMembers[group.id].orEmpty() } }
        .filter { it.second.isNotEmpty() }

    /** The [shipped] languages used natively in [country], each Latin variant right after its language. */
    fun languagesOf(country: String, shipped: List<String>): List<String> =
        AppLanguages.ordered(shipped.filter { country in base(it)?.countries.orEmpty() })

    /**
     * The section above the groups: English first whatever the country, then the other [shipped] languages of
     * [country]; only English when the country is unknown.
     */
    fun countrySection(country: String?, shipped: List<String>): List<String> =
        (listOf(ENGLISH).filter { it in shipped } + country?.let { languagesOf(it, shipped) }.orEmpty()).distinct()

    private fun base(tag: String): CatalogLanguage? = byTag[tag]?.let { language ->
        language.latinOf?.let(byTag::get) ?: language
    }

    companion object {
        const val ASSET = "languages.json"
        const val GROUPS_ASSET = "language_groups.json"
        private const val ENGLISH = "en"

        @Volatile
        private var cached: LanguageCatalog? = null

        /** The catalog of the app's assets, parsed once. */
        fun load(context: Context): LanguageCatalog = cached ?: run {
            fun read(name: String) = context.assets.open(name).use { it.readBytes().toString(Charsets.UTF_8) }
            parse(read(ASSET), read(GROUPS_ASSET)).also { cached = it }
        }

        fun parse(languagesJson: String, groupsJson: String): LanguageCatalog {
            val languages = Json.parseToJsonElement(languagesJson).jsonObject.getValue("languages").jsonArray
            val groups = Json.parseToJsonElement(groupsJson).jsonObject.getValue("groups").jsonArray
            return LanguageCatalog(
                languages.map { it.jsonObject.toLanguage() },
                groups.associate { it.jsonObject.text("id") to it.jsonObject.list("languages") }
            )
        }

        private fun JsonObject.toLanguage() = CatalogLanguage(
            tag = text("tag"),
            englishName = text("englishName"),
            script = text("script"),
            countries = list("countries"),
            latinOf = this["latinOf"]?.jsonPrimitive?.content
        )

        private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

        private fun JsonObject.list(key: String): Set<String> =
            this[key]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet().orEmpty()
    }
}
