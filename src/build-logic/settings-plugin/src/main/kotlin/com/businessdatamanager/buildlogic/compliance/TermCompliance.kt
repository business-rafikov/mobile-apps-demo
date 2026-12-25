package com.businessdatamanager.buildlogic.compliance

import java.io.File

/**
 * Checks that the term "QR code" is never used (claude/features/scanned-codes.md, *Naming and trademark*), in any
 * capitalization and with a space, hyphen or underscore, or none, between the words. Allowed are only lines that
 * contain the Denso Wave attribution, lines that state the rule (they contain "never"), ZXing's own API names in the
 * decoder that maps them to `ScanFormat` (claude/main/field-types.md), and this check's own source and tests.
 *
 * Translated files (`values-<lang>/`, `legal/<lang>/`, `store/<lang>/`) are also checked for the ways their language
 * writes the term ([LANGUAGES]). Every language in `supportedLanguages` needs an entry, so no language ships unchecked.
 */
object TermCompliance {
    private val TERM = Regex("QR[\\s_-]?code", RegexOption.IGNORE_CASE)
    private val ALLOWED_LINE = Regex("DENSO WAVE|\\bnever\\b", RegexOption.IGNORE_CASE)

    /** ZXing's API names (`BarcodeFormat.QR_CODE`, `QRCodeReader`) are used only in the decoder and its test. */
    val ALLOWED_FILES = listOf(
        Regex("core/media/src/[a-zA-Z]+/kotlin/.*/scan/ScanDecoder(Test)?\\.kt"),
        Regex("build-logic/settings-plugin/src/main/kotlin/.*/compliance/TermCompliance\\.kt"),
        Regex("build-logic/settings-plugin/src/test/kotlin/.*/compliance/ComplianceTest\\.kt")
    )

    private val TEXT_EXTENSIONS = setOf("kt", "kts", "xml", "md", "txt", "properties", "toml", "yml", "yaml", "json")
    private val SKIPPED_DIRS = setOf("build", ".gradle", ".idea", ".git", ".kotlin", "schemas")

    /** How a language writes the term, and the approved wording with "QR" only. */
    class LanguageTerms(val approved: String, vararg terms: String) {
        // A space in a term stands for any separator (none, space, hyphen or underscore).
        val forbidden: List<Regex> = terms.map { term ->
            Regex("(?iu)" + term.split(' ').joinToString("[\\s_-]?") { Regex.escape(it) })
        }
    }

    /**
     * Forbidden forms per language (primary language subtag; Indonesian also under its legacy folder name `in`). Every
     * target language (claude/main/localization.md §2) has an entry, including the Latin forms of its transcription;
     * add one together with a new language.
     */
    val LANGUAGES: Map<String, LanguageTerms> = mapOf(
        "en" to LanguageTerms("QR", "QR code"),
        "fr" to LanguageTerms("QR", "code QR"),
        "es" to LanguageTerms("QR", "código QR", "codigo QR"),
        "pt" to LanguageTerms("QR", "código QR", "codigo QR"),
        "ar" to LanguageTerms("QR", "رمز QR", "كود QR", "QR كود"),
        "am" to LanguageTerms("QR", "QR ኮድ", "የQR ኮድ"),
        "om" to LanguageTerms("QR", "koodii QR", "QR koodii"),
        "so" to LanguageTerms("QR", "koodhka QR", "koodh QR", "QR koodh"),
        "mg" to LanguageTerms("QR", "kaody QR", "QR kaody"),
        "sw" to LanguageTerms("QR", "msimbo wa QR", "msimbo QR", "QR msimbo"),
        "ln" to LanguageTerms("QR", "kode QR", "kodi QR"),
        "tr" to LanguageTerms("QR", "QR kod"),
        "pa" to LanguageTerms("QR", "QR ਕੋਡ", "QR kod"),
        "ur" to LanguageTerms("QR", "QR کوڈ", "کیو آر کوڈ", "QR kod"),
        "hi" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "mr" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "te" to LanguageTerms("QR", "QR కోడ్", "QR kod"),
        "ta" to LanguageTerms("QR", "QR குறியீடு", "QR கோட்", "QR kuriyeedu", "QR kod"),
        "bn" to LanguageTerms("QR", "QR কোড", "QR kod"),
        "gu" to LanguageTerms("QR", "QR કોડ", "QR kod"),
        "kn" to LanguageTerms("QR", "QR ಕೋಡ್", "QR kod"),
        "or" to LanguageTerms("QR", "QR କୋଡ୍", "QR kod"),
        "ml" to LanguageTerms("QR", "QR കോഡ്", "QR kod"),
        "si" to LanguageTerms("QR", "QR කේතය", "QR කෝඩ්", "QR kethaya", "QR kod"),
        "zh" to LanguageTerms("QR", "QR 码", "QR 碼"),
        "ja" to LanguageTerms("QR", "QR コード"),
        "ko" to LanguageTerms("QR", "QR 코드"),
        "id" to LanguageTerms("QR", "kode QR"),
        "in" to LanguageTerms("QR", "kode QR"),
        "vi" to LanguageTerms("QR", "mã QR"),
        "lo" to LanguageTerms("QR", "ລະຫັດ QR", "QR ໂຄດ"),
        "km" to LanguageTerms("QR", "កូដ QR", "QR កូដ"),
        "th" to LanguageTerms("QR", "คิวอาร์โค้ด", "QR โค้ด", "รหัส QR"),
        "fil" to LanguageTerms("QR", "QR code", "kodigo QR"),
        "mn" to LanguageTerms("QR", "QR код"),
        "kk" to LanguageTerms("QR", "QR код"),
        "ky" to LanguageTerms("QR", "QR код"),
        "uz" to LanguageTerms("QR", "QR kod"),
        "tg" to LanguageTerms("QR", "QR код", "рамзи QR"),
        "fa" to LanguageTerms("QR", "کد QR", "کیوآر کد", "QR کد"),
        "ps" to LanguageTerms("QR", "QR کوډ", "کیو آر کوډ", "QR kod"),
        "sd" to LanguageTerms("QR", "QR ڪوڊ", "ڪوڊ QR", "QR kod"),
        "ha" to LanguageTerms("QR", "lambar QR", "QR lamba"),
        "yo" to LanguageTerms("QR", "koodu QR", "kóòdù QR"),
        "ig" to LanguageTerms("QR", "koodu QR", "koodu nke QR"),
        "zu" to LanguageTerms("QR", "ikhodi ye-QR", "ikhodi QR"),
        "ff" to LanguageTerms("QR", "koode QR", "QR koode"),
        "ak" to LanguageTerms("QR", "QR kood", "QR kode"),
        "bm" to LanguageTerms("QR", "QR kode", "kode QR"),
        "wo" to LanguageTerms("QR", "kood QR", "QR kood"),
        "ti" to LanguageTerms("QR", "QR ኮድ", "ናይ QR ኮድ"),
        "lg" to LanguageTerms("QR", "koodi ya QR", "QR koodi"),
        "ktu" to LanguageTerms("QR", "kode ya QR", "kodi ya QR"),
        "xh" to LanguageTerms("QR", "ikhowudi ye-QR", "ikhodi ye-QR"),
        "sn" to LanguageTerms("QR", "kodhi yeQR", "kodhi ye QR"),
        "ny" to LanguageTerms("QR", "khodi ya QR", "kodi ya QR"),
        "umb" to LanguageTerms("QR", "kodi ya QR", "kodi QR"),
        "din" to LanguageTerms("QR", "kood QR", "QR kood"),
        "ee" to LanguageTerms("QR", "QR kɔd", "kɔd QR"),
        "fon" to LanguageTerms("QR", "kɔdu QR", "QR kɔdu"),
        "ki" to LanguageTerms("QR", "kodi ya QR", "kodi QR"),
        "aa" to LanguageTerms("QR", "QR koodu", "koodu QR"),
        "st" to LanguageTerms("QR", "khoutu ya QR", "khoute ya QR"),
        "tn" to LanguageTerms("QR", "khoutu ya QR", "khoute ya QR"),
        "bem" to LanguageTerms("QR", "kodi ya QR", "kodi QR"),
        "dje" to LanguageTerms("QR", "QR kodo", "kodo QR"),
        "ts" to LanguageTerms("QR", "khodi ya QR", "khodi QR"),
        "mai" to LanguageTerms("QR", "QR कोड", "QR kod"),
        "ne" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "as" to LanguageTerms("QR", "QR ক'ড", "QR কোড", "QR kod"),
        "ks" to LanguageTerms("QR", "QR کوڈ", "QR kod"),
        "bal" to LanguageTerms("QR", "QR کوڈ", "QR kod"),
        "ht" to LanguageTerms("QR", "kòd QR", "kod QR"),
        "qu" to LanguageTerms("QR", "QR kodigo", "kodigo QR"),
        "gn" to LanguageTerms("QR", "QR código", "código QR"),
        "ay" to LanguageTerms("QR", "QR kodigo", "kodigo QR"),
        "nah" to LanguageTerms("QR", "QR código", "código QR"),
        "zgh" to LanguageTerms("QR", "ⴰⴽⵓⴷ QR", "akud QR", "tangalt QR"),
        "rw" to LanguageTerms("QR", "kode ya QR", "QR kode"),
        "rn" to LanguageTerms("QR", "kode ya QR", "QR kode"),
        "af" to LanguageTerms("QR", "QR kode", "QR-kode"),
        "nso" to LanguageTerms("QR", "khoutu ya QR", "khoute ya QR"),
        "lua" to LanguageTerms("QR", "kode ka QR", "kode QR"),
        "sg" to LanguageTerms("QR", "kode ti QR", "kode QR"),
        "kri" to LanguageTerms("QR", "QR kod", "kod QR"),
        "ms" to LanguageTerms("QR", "kod QR", "QR kod"),
        "jv" to LanguageTerms("QR", "kode QR"),
        "su" to LanguageTerms("QR", "kode QR"),
        "ceb" to LanguageTerms("QR", "QR code", "kodigo QR", "code sa QR"),
        "hy" to LanguageTerms("QR", "QR կոդ", "կոդ QR"),
        "ka" to LanguageTerms("QR", "QR კოდ", "კოდი QR"),
        "nd" to LanguageTerms("QR", "ikhodi ye-QR", "ikhodi QR"),
        "ss" to LanguageTerms("QR", "ikhodi ye-QR", "ikhodi QR"),
        "mad" to LanguageTerms("QR", "kode QR"),
        "ilo" to LanguageTerms("QR", "kodigo QR", "kodigo ti QR"),
        "hil" to LanguageTerms("QR", "kodigo QR", "kodigo sang QR"),
        "min" to LanguageTerms("QR", "kode QR"),
        "tet" to LanguageTerms("QR", "kódigu QR", "kodigu QR"),
        "ace" to LanguageTerms("QR", "kode QR"),
        "ban" to LanguageTerms("QR", "kode QR"),
        "pag" to LanguageTerms("QR", "kodigo QR"),
        "bjn" to LanguageTerms("QR", "kode QR"),
        "war" to LanguageTerms("QR", "kodigo QR"),
        "bcl" to LanguageTerms("QR", "kodigo QR"),
        "pam" to LanguageTerms("QR", "kodigo QR"),
        "mww" to LanguageTerms("QR", "QR kod", "kod QR"),
        "nr" to LanguageTerms("QR", "ikhodi ye-QR", "ikhodi QR"),
        "ve" to LanguageTerms("QR", "khoudu ya QR", "khoudu QR"),
        "luo" to LanguageTerms("QR", "kod mar QR", "QR kod"),
        "kab" to LanguageTerms("QR", "tangalt QR", "akud QR", "code QR"),
        "kg" to LanguageTerms("QR", "kode ya QR", "kodi ya QR"),
        "gaa" to LanguageTerms("QR", "QR kood", "QR kod"),
        "tum" to LanguageTerms("QR", "khodi ya QR", "kodi ya QR"),
        "kea" to LanguageTerms("QR", "kódigu QR", "kodigu QR"),
        "crs" to LanguageTerms("QR", "kod QR", "QR kod"),
        "wes" to LanguageTerms("QR", "QR kod", "kod QR"),
        "awa" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "mwr" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "doi" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "gom" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "hne" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "mag" to LanguageTerms("QR", "QR कोड", "क्यूआर कोड", "QR kod"),
        "skr" to LanguageTerms("QR", "QR کوڈ", "کیو آر کوڈ", "QR kod"),
        "dv" to LanguageTerms("QR", "QR ކޯޑް", "ކިއުއާރ ކޯޑް"),
        "lus" to LanguageTerms("QR", "QR kod"),
        "bo" to LanguageTerms("QR", "QR ཀོཌ་", "QR ཨང་རྟགས"),
        "yue" to LanguageTerms("QR", "QR 碼", "QR 码"),
        // Not target languages (claude/main/localization.md §2); kept so their files stay checked.
        "de" to LanguageTerms("QR", "QR Code"),
        "it" to LanguageTerms("QR", "codice QR"),
        "nl" to LanguageTerms("QR", "QR code"),
        "pl" to LanguageTerms("QR", "kod QR"),
        "ru" to LanguageTerms("QR", "QR код", "код QR"),
        "uk" to LanguageTerms("QR", "QR код", "код QR"),
    )

    fun check(root: File, languages: List<String> = listOf("en")): List<String> {
        val missing = languages.map { it.substringBefore('-') }.distinct().filterNot { it in LANGUAGES }.map {
            "language '$it' in supportedLanguages has no entry in TermCompliance.LANGUAGES " +
                "(claude/features/scanned-codes.md, *Naming and trademark*)"
        }
        return missing + root.walkTopDown()
            .onEnter { it == root || it.name !in SKIPPED_DIRS }
            .filter { it.isFile && it.extension in TEXT_EXTENSIONS }
            .map { it to it.relativeTo(root).invariantSeparatorsPath }
            .filterNot { (_, path) -> ALLOWED_FILES.any { it.matches(path) } }
            .sortedBy { it.second }
            .flatMap { (file, path) ->
                val text = file.readText()
                val translated = languageOf(path)?.let(LANGUAGES::get)?.let { checkText(text, it) }.orEmpty()
                (checkText(text) + translated).distinct().map { "$path:$it" }
            }
            .toList()
    }

    /** `"<line>: …"` per line that uses the term. */
    fun checkText(text: String): List<String> = text.lines().mapIndexedNotNull { index, line ->
        if (TERM.containsMatchIn(line) && !ALLOWED_LINE.containsMatchIn(line)) {
            "${index + 1}: uses the term \"QR code\"; write \"QR\" only (claude/features/scanned-codes.md)"
        } else {
            null
        }
    }

    /** `"<line>: …"` per line that uses one of the language's forms of the term. */
    fun checkText(text: String, terms: LanguageTerms): List<String> = text.lines().mapIndexedNotNull { index, line ->
        if (terms.forbidden.any { it.containsMatchIn(line) } && !ALLOWED_LINE.containsMatchIn(line)) {
            "${index + 1}: uses a translation of the term \"QR code\"; write \"${terms.approved}\" only " +
                "(claude/features/scanned-codes.md)"
        } else {
            null
        }
    }

    /** The primary language of a translated file, or `null` for files that are not tied to one language. */
    fun languageOf(path: String): String? =
        TRANSLATED_PATHS.firstNotNullOfOrNull { it.find(path)?.groupValues?.get(1) }

    private val TRANSLATED_PATHS = listOf(
        Regex("(?:^|/)values-([a-z]{2,3})(?:-r[A-Z]{2})?(?:-[^/]*)?/"),
        Regex("(?:^|/)values-b\\+([a-z]{2,3})(?:\\+[^/]*)?/"),
        Regex("(?:^|/)(?:legal|store)/([a-z]{2,3})(?:[-_][A-Za-z0-9]+)*/"),
    )
}
