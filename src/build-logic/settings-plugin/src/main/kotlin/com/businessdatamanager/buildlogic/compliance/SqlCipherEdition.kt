package com.businessdatamanager.buildlogic.compliance

import java.io.File
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * Only the SQLCipher Community Edition from Maven Central may be on a runtime classpath of the app
 * (claude/main/privacy-legal.md, *SQLCipher edition gate*).
 */
object SqlCipherEdition {
    const val APPROVED = "net.zetetic:sqlcipher-android"
    private const val RULE = "claude/main/privacy-legal.md, *SQLCipher edition gate*"
    private const val NAME = "sqlcipher"
    private val ARCHIVES = setOf("aar", "jar", "zip")
    private val CONTENT = Regex("""net/(sqlcipher|zetetic)/.*|(.*/)?lib[^/]*sqlcipher[^/]*\.so""", RegexOption.IGNORE_CASE)

    /** @param modules `group:module` of every external module on the classpath */
    fun checkModules(modules: Collection<String>): List<String> = modules.distinct().sorted().filter { coordinates ->
        val group = coordinates.substringBefore(':')
        val isZetetic = group == "net.zetetic" || group.startsWith("net.zetetic.")
        coordinates != APPROVED && (isZetetic || NAME in coordinates.lowercase())
    }.map { "SQLCipher artifact $it: only $APPROVED (Community Edition) is allowed ($RULE)" }

    /** @param files every other file on the classpath: renamed modules, local AARs, JARs and native libraries */
    fun checkFiles(files: Collection<File>): List<String> = files.filter { it.isFile }.sortedBy { it.name }
        .filter { providesSqlCipher(it) }
        .map { "File ${it.name} provides SQLCipher: only $APPROVED from Maven Central is allowed ($RULE)" }

    private fun providesSqlCipher(file: File): Boolean = NAME in file.name.lowercase() ||
        (file.extension.lowercase() in ARCHIVES && file.inputStream().buffered().use(::containsSqlCipher))

    /** Also looks into the JARs inside an AAR. */
    private fun containsSqlCipher(stream: InputStream): Boolean = try {
        val zip = ZipInputStream(stream)
        generateSequence { zip.nextEntry }.any { entry ->
            CONTENT.matches(entry.name) || (entry.name.endsWith(".jar") && containsSqlCipher(zip))
        }
    } catch (_: ZipException) {
        // Not an archive; its name was checked.
        false
    }
}
