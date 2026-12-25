package com.businessdatamanager.buildlogic.compliance

import com.businessdatamanager.buildlogic.decimals.DecimalSafety
import java.io.File
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.TimeUnit

/**
 * Repository checks of `checkSourceCompliance` (claude/main/privacy-legal.md, *Repository gates*). Each returns one
 * message per problem; messages never contain the value that was found.
 */
object SourceCompliance {
    /**
     * Keys of `domain.defaults.properties` whose real values must never appear in a committed file
     * (claude/dev/local-environment.md).
     */
    val PUBLISHER_KEYS = listOf(
        "supportEmail",
        "legalCompanyName",
        "legalCompanyAddress",
        "developerWhatsapp",
        "developerTelegram"
    )

    /** Values shorter than this are too unspecific to search for. */
    private const val MIN_VALUE_LENGTH = 5

    /** SHA-256 of `gradle/wrapper/gradle-wrapper.jar`, checked against Gradle's published checksum on every upgrade. */
    const val WRAPPER_JAR_SHA256 = "238e777fcddd7e34f9708186085def2abd6e08e658505b38718d79d74c21abd5"
    const val WRAPPER_JAR = "gradle/wrapper/gradle-wrapper.jar"

    /** The checks' own sources and tests contain the patterns they look for. */
    private val SELF = Regex("build-logic/settings-plugin/src/(main|test)/kotlin/.*/compliance/[A-Za-z]+\\.kt")

    private val SECRET_FILES = Regex(".*\\.(jks|keystore|p12|pfx)$", RegexOption.IGNORE_CASE)
    private val SECRET_PATTERNS = listOf(
        Regex("-----BEGIN [A-Z ]*PRIVATE KEY") to "private key",
        Regex("-----BEGIN PGP PRIVATE KEY BLOCK") to "PGP private key",
        Regex("(storePassword|keyPassword)\\s*[=:]\\s*\\S") to "signing password",
        Regex("AKIA[0-9A-Z]{16}") to "AWS access key",
        Regex("AIza[0-9A-Za-z_-]{35}") to "Google API key",
        Regex("gh[pousr]_[A-Za-z0-9]{36}") to "GitHub token",
        Regex("xox[abprs]-[A-Za-z0-9-]{10,}") to "Slack token",
        Regex("(api|secret|access)[_-]?(key|token)\\s*[=:]\\s*[\"']?[A-Za-z0-9_\\-]{20,}", RegexOption.IGNORE_CASE) to
            "API key or token"
    )

    const val LOG_MARKER = "log-safe:"
    private val LOGGING = listOf(
        Regex("^\\s*import\\s+android\\.util\\.Log\\b"),
        Regex("\\bLog\\.(v|d|i|w|e|wtf)\\("),
        Regex("(?<![\\w.])print(ln)?\\("),
        Regex("\\.printStackTrace\\("),
        Regex("\\bSystem\\.(out|err)\\b")
    )
    private val PRODUCTION_SOURCES = Regex("(app|core/[^/]+|feature/[^/]+|domain/[^/]+)/src/main/.*\\.kt")

    /** The files git would commit: tracked plus new files that are not ignored. */
    fun committableFiles(root: File): List<String> {
        val process = ProcessBuilder("git", "ls-files", "-z", "--cached", "--others", "--exclude-standard")
            .directory(root).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor(GIT_TIMEOUT_SECONDS, TimeUnit.SECONDS) && process.exitValue() == 0) {
            "git ls-files failed: the repository checks need git"
        }
        return output.split('\u0000').filter { it.isNotEmpty() && root.resolve(it).isFile }.sorted()
    }

    /** Real publisher details (values that differ from the template) found in committable files. */
    fun publisherLeaks(root: File, files: List<String>): List<String> {
        val defaults = root.resolve("domain.defaults.properties").takeIf { it.isFile } ?: return emptyList()
        val template = properties(root.resolve("domain.defaults.properties.example"))
        val local = properties(defaults)
        val secrets = PUBLISHER_KEYS.mapNotNull { key ->
            local[key]?.takeIf { it.length >= MIN_VALUE_LENGTH && it != template[key] && it != "TODO" }?.let { key to it }
        }
        if (secrets.isEmpty()) return emptyList()
        return files.filterNot { SELF.matches(it) }.flatMap { path ->
            val text = textOrNull(root.resolve(path)) ?: return@flatMap emptyList()
            secrets.filter { (_, value) -> text.contains(value, ignoreCase = true) }.map { (key, _) ->
                "$path: contains the real value of '$key' from domain.defaults.properties (never committed, claude/dev/local-environment.md)"
            }
        }
    }

    /** Keystores, private keys, passwords and tokens in committable files. */
    fun secrets(root: File, files: List<String>): List<String> = files.filterNot { SELF.matches(it) }.flatMap { path ->
        if (SECRET_FILES.matches(path)) return@flatMap listOf("$path: keystore or key file")
        val lines = textOrNull(root.resolve(path))?.lines() ?: return@flatMap emptyList()
        lines.flatMapIndexed { index, line ->
            SECRET_PATTERNS.filter { (regex, _) -> regex.containsMatchIn(line) }
                .map { (_, what) -> "$path:${index + 1}: looks like a $what" }
        }
    }

    /** Logging calls in production Kotlin code; diagnostics go through `:core:diagnostics` only. */
    fun logging(root: File, files: List<String>): List<String> = files.filter { PRODUCTION_SOURCES.matches(it) }
        .flatMap { path ->
            val source = root.resolve(path).readText()
            val original = source.lines()
            DecimalSafety.stripCommentsAndStrings(source).lines().flatMapIndexed { index, line ->
                if (original[index].contains(LOG_MARKER) || LOGGING.none { it.containsMatchIn(line) }) {
                    emptyList()
                } else {
                    listOf(
                        "$path:${index + 1}: logging outside the diagnostics log (claude/main/privacy-legal.md, " +
                            "*Logging*); mark a justified line with `// $LOG_MARKER <reason>`"
                    )
                }
            }
        }

    fun wrapperJar(root: File): List<String> {
        val jar = root.resolve(WRAPPER_JAR)
        if (!jar.isFile) return listOf("$WRAPPER_JAR is missing")
        val sha256 = MessageDigest.getInstance("SHA-256").digest(jar.readBytes()).joinToString("") { "%02x".format(it) }
        return if (sha256 == WRAPPER_JAR_SHA256) {
            emptyList()
        } else {
            listOf(
                "$WRAPPER_JAR does not match the pinned checksum: compare it with Gradle's published checksum, " +
                    "then update WRAPPER_JAR_SHA256 (claude/main/architecture.md, *Dependency policy*)"
            )
        }
    }

    /** Every table of the latest committed Room schemas appears in the data inventory. */
    fun dataInventory(root: File): List<String> {
        val inventory = inventory(root) ?: return listOf(NO_INVENTORY)
        val schemaDirs = root.walkTopDown().onEnter { it.name !in SKIPPED_DIRS }
            .filter { it.isDirectory && it.parentFile?.name == "schemas" }.toList()
        return schemaDirs.sortedBy { it.path }.flatMap { dir ->
            val latest = dir.listFiles().orEmpty().filter { it.extension == "json" }
                .maxByOrNull { it.nameWithoutExtension.toIntOrNull() ?: -1 } ?: return@flatMap emptyList()
            TABLE.findAll(latest.readText()).map { it.groupValues[1] }.distinct()
                .filterNot { inventory.contains("`$it`") }
                .map { "Table '$it' (${latest.relativeTo(root).invariantSeparatorsPath}) is missing from the data " +
                    "inventory in claude/main/privacy-legal.md" }
                .toList()
        }
    }

    /**
     * No two documents in `claude/` (legal texts excepted) share a prose passage of [SHARED_WORDS] or more words: every
     * detail has one home, and other documents link to it (CLAUDE.md §1, *Single source of truth*). Tables, code blocks,
     * headings and link text (inline code and emphasised section names) are ignored, because links repeat by design.
     */
    fun docDuplication(root: File): List<String> {
        val docs = root.resolve("claude").walkTopDown()
            .filter { it.isFile && it.extension == "md" && "/legal/" !in it.invariantSeparatorsPath }
            .associate { it.relativeTo(root).invariantSeparatorsPath to proseWords(it.readText()) }
            .toSortedMap()
        val firstSeen = mutableMapOf<String, String>()
        val shared = sortedMapOf<String, String>()
        docs.forEach { (path, words) ->
            words.windowed(SHARED_WORDS).map { it.joinToString(" ") }.distinct().forEach { passage ->
                val other = firstSeen.putIfAbsent(passage, path)
                if (other != null && other != path) shared.putIfAbsent("$other and $path", passage)
            }
        }
        return shared.map { (files, passage) ->
            "$files share the passage \"$passage\": keep the detail in one document and link to it " +
                "(CLAUDE.md §1, *Single source of truth*)"
        }
    }

    private fun proseWords(markdown: String): List<String> {
        var code = false
        return markdown.lines().filter { line ->
            if (line.trimStart().startsWith("```")) code = !code
            !code && !line.trimStart().startsWith("```") && !line.trimStart().startsWith("|") &&
                !line.trimStart().startsWith("#")
        }.joinToString("\n")
            .replace("**", "")
            .replace(Regex("`[^`\n]*`|\\*[^*\n]+\\*|\\[([^\\]]*)]\\([^)]*\\)"), " ")
            .lowercase()
            .split(Regex("[^\\p{L}\\p{N}'-]+"))
            .filter { it.isNotBlank() }
    }

    private const val SHARED_WORDS = 12

    /**
     * The latest committed Room schema of each database matches its schema document: every table has a section, and
     * each column has a row with the same SQLite storage class and nullability. Tables and columns marked "not
     * implemented yet" in the document may exist only there.
     */
    fun schemaDocs(root: File): List<String> =
        root.walkTopDown().onEnter { it.name !in SKIPPED_DIRS }
            .filter { it.isDirectory && it.parentFile?.name == "schemas" }.toList()
            .sortedBy { it.path }
            .flatMap { dir ->
                val latest = dir.listFiles().orEmpty().filter { it.extension == "json" }
                    .maxByOrNull { it.nameWithoutExtension.toIntOrNull() ?: -1 } ?: return@flatMap emptyList()
                val schemaPath = latest.relativeTo(root).invariantSeparatorsPath
                val docPath = schemaDoc(dir.relativeTo(root).invariantSeparatorsPath)
                    ?: return@flatMap listOf("$schemaPath: no schema document is mapped for this database")
                val doc = root.resolve(docPath).takeIf { it.isFile }?.readText()
                    ?: return@flatMap listOf("$docPath (schema document of $schemaPath) is missing")
                compareSchema(schemaTables(latest.readText()), docTables(doc), docPath)
            }

    /** A table of a Room schema: column name to (SQLite storage class, NOT NULL). */
    private fun schemaTables(json: String): Map<String, Map<String, Pair<String, Boolean>>> =
        json.split("\"tableName\"").drop(1).associate { entity ->
            val table = Regex("^\\s*:\\s*\"([^\"]+)\"").find(entity)!!.groupValues[1]
            val fields = entity.substringAfter("\"fields\"", "").substringBefore("]")
            table to FIELD.findAll(fields).associate { field ->
                val body = field.value
                val column = Regex("\"columnName\"\\s*:\\s*\"([^\"]+)\"").find(body)!!.groupValues[1]
                val affinity = Regex("\"affinity\"\\s*:\\s*\"([^\"]+)\"").find(body)!!.groupValues[1]
                column to (affinity to Regex("\"notNull\"\\s*:\\s*true").containsMatchIn(body))
            }
        }

    /** One documented table: its columns, which of them are not implemented yet, and whether the whole table is. */
    private class DocTable(
        val columns: Map<String, Pair<String, Boolean>>,
        val pendingColumns: Set<String>,
        val pending: Boolean,
    )

    private fun docTables(doc: String): Map<String, DocTable> {
        val lines = doc.lines()
        return lines.indices.mapNotNull { start ->
            val heading = HEADING.matchEntire(lines[start]) ?: return@mapNotNull null
            val level = heading.groupValues[1].length
            val sectionEnd = Regex("^#{1,$level} ")
            val end = (start + 1 until lines.size).firstOrNull { sectionEnd.containsMatchIn(lines[it]) } ?: lines.size
            val section = lines.subList(start + 1, end)
            val columns = mutableMapOf<String, Pair<String, Boolean>>()
            val pendingColumns = mutableSetOf<String>()
            var sqlite = -1
            var nullable = -1
            for (line in section) {
                if (!line.startsWith("|")) {
                    sqlite = -1
                    continue
                }
                val cells = line.trim('|').split('|').map { it.trim().trim('`') }
                if (cells.contains("SQLite") && cells.contains("Null")) {
                    sqlite = cells.indexOf("SQLite")
                    nullable = cells.indexOf("Null")
                    continue
                }
                val name = Regex("^\\| `([a-z_][a-z0-9_]*)` \\|").find(line)?.groupValues?.get(1)
                if (sqlite < 0 || name == null || cells.size <= maxOf(sqlite, nullable)) continue
                columns[name] = cells[sqlite] to (cells[nullable] == "no")
                if (PENDING.containsMatchIn(line)) pendingColumns += name
            }
            if (columns.isEmpty()) return@mapNotNull null
            heading.groupValues[2] to DocTable(columns, pendingColumns, PENDING.containsMatchIn(lines[start]))
        }.toMap()
    }

    private fun compareSchema(
        schema: Map<String, Map<String, Pair<String, Boolean>>>,
        doc: Map<String, DocTable>,
        docPath: String,
    ): List<String> {
        val problems = mutableListOf<String>()
        doc.filter { (table, documented) -> table !in schema && !documented.pending }.keys.forEach {
            problems += "$docPath: table '$it' is documented but not in the schema (mark it \"not implemented yet\")"
        }
        schema.forEach { (table, columns) ->
            val documented = doc[table]
            if (documented == null) {
                problems += "$docPath: table '$table' of the schema has no section with a column table"
                return@forEach
            }
            columns.forEach { (column, type) ->
                val row = documented.columns[column]
                when {
                    row == null -> problems += "$docPath: column '$table.$column' of the schema is not documented"
                    row.first != type.first ->
                        problems += "$docPath: '$table.$column' is ${type.first} in the schema, ${row.first} in the document"
                    row.second != type.second ->
                        problems += "$docPath: nullability of '$table.$column' differs between schema and document"
                }
            }
            (documented.columns.keys - columns.keys - documented.pendingColumns).forEach {
                problems += "$docPath: column '$table.$it' is documented but not in the schema " +
                    "(mark it \"not implemented yet\")"
            }
        }
        return problems
    }

    /** Schema folder (relative to the Gradle root) to its schema document. */
    private fun schemaDoc(schemaDir: String): String? = when {
        schemaDir.endsWith("CommonDatabase") -> "claude/data/common-db.md"
        schemaDir.endsWith("SystemDatabase") -> "claude/data/system-db.md"
        schemaDir.startsWith("domain/") -> "claude/domain/domain-db.md"
        else -> null
    }

    private val FIELD = Regex("\\{[^{}]*\"columnName\"[^{}]*\\}")
    private val HEADING = Regex("^(#{2,3}) `([a-z_][a-z0-9_]*)`.*")
    private val PENDING = Regex("not implemented yet", RegexOption.IGNORE_CASE)

    /**
     * Every DataStore file opened by production code appears in the data inventory as "DataStore `<name>`". The name
     * passed to `preferencesDataStoreFile` must be a string literal or a `const val` (also `Type.NAME`); anything else
     * fails, so no file can slip past the check.
     */
    fun dataStoreInventory(root: File): List<String> {
        val inventory = inventory(root) ?: return listOf(NO_INVENTORY)
        val sources = root.walkTopDown().onEnter { it.name !in SKIPPED_DIRS && it.name != "build-logic" }
            .filter { it.isFile && it.extension == "kt" && "/src/main/" in it.invariantSeparatorsPath }
            .associate { it.relativeTo(root).invariantSeparatorsPath to it.readText() }
            .toSortedMap()
        return sources.flatMap { (path, text) ->
            DATASTORE_FILE.findAll(text).map { it.groupValues[1].trim() }.mapNotNull { argument ->
                when (val name = dataStoreName(argument, text, sources.values)) {
                    null -> "$path: cannot resolve the DataStore file name `$argument`; pass a string literal or a " +
                        "`const val` (claude/main/privacy-legal.md, *Data inventory*)"
                    else -> (
                        "DataStore file '$name' ($path) is missing from the data inventory in " +
                            "claude/main/privacy-legal.md"
                        ).takeUnless { inventory.contains("DataStore `$name`") }
                }
            }.toList()
        }
    }

    private fun dataStoreName(argument: String, text: String, sources: Collection<String>): String? {
        LITERAL.matchEntire(argument)?.let { return it.groupValues[1] }
        val qualifier = argument.substringBeforeLast('.', "")
        val name = argument.substringAfterLast('.')
        if (!IDENTIFIER.matches(name) || (qualifier.isNotEmpty() && !IDENTIFIER.matches(qualifier))) return null
        val declaring = if (qualifier.isEmpty()) {
            listOf(text)
        } else {
            sources.filter { Regex("\\b(class|object)\\s+$qualifier\\b").containsMatchIn(it) }
        }
        val constant = Regex("const\\s+val\\s+$name\\s*(:\\s*String\\s*)?=\\s*\"([^\"]+)\"")
        return declaring.mapNotNull { constant.find(it)?.groupValues?.get(2) }.distinct().singleOrNull()
    }

    private fun inventory(root: File): String? =
        root.resolve("claude/main/privacy-legal.md").readText()
            .substringAfter("## Data inventory", "").substringBefore("\n## ").ifEmpty { null }

    private const val NO_INVENTORY = "claude/main/privacy-legal.md has no *Data inventory* section"
    private val DATASTORE_FILE = Regex("preferencesDataStoreFile\\(([^)]*)\\)")
    private val LITERAL = Regex("\"([^\"]+)\"")
    private val IDENTIFIER = Regex("[A-Za-z_][A-Za-z0-9_]*")
    private val TABLE = Regex("\"tableName\"\\s*:\\s*\"([a-z_][a-z0-9_]*)\"")
    private val SKIPPED_DIRS = setOf("build", ".gradle", ".idea", ".git", ".kotlin")
    private const val GIT_TIMEOUT_SECONDS = 60L

    private fun properties(file: File): Map<String, String> = Properties().apply {
        if (file.isFile) file.reader().use(::load)
    }.let { p -> p.stringPropertyNames().associateWith { p.getProperty(it).trim() } }

    // Binary files (images, jars) are skipped.
    private fun textOrNull(file: File): String? {
        val bytes = file.readBytes()
        return if (bytes.any { it == 0.toByte() }) null else String(bytes, Charsets.UTF_8)
    }
}
