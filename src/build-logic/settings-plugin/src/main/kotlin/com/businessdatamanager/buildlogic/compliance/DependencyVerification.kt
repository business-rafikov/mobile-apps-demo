package com.businessdatamanager.buildlogic.compliance

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Checks that `gradle/verification-metadata.xml` keeps its reviewed settings (claude/main/architecture.md, *Dependency
 * verification*): verification on, key servers off, and no key both ignored and trusted.
 */
object DependencyVerification {
    const val METADATA = "gradle/verification-metadata.xml"

    private const val FINGERPRINT_LENGTH = 40

    fun problems(root: File): List<String> {
        val file = root.resolve(METADATA)
        if (!file.isFile) return listOf("$METADATA is missing")
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val ignored = document.all("ignored-key").map { it.getAttribute("id") }.toSet()
        val trusted = document.all("trusted-key")
        val trustedIds = trusted.map { it.getAttribute("id") } + document.all("pgp").map { it.getAttribute("value") }
        return buildList {
            listOf("verify-metadata", "verify-signatures").forEach { setting ->
                if (document.all(setting).singleOrNull()?.textContent?.trim() != "true") add("<$setting> must be true")
            }
            if (document.all("key-servers").singleOrNull()?.getAttribute("enabled") != "false") {
                add("key servers must be disabled: <key-servers enabled=\"false\"/>")
            }
            trustedIds.distinct().filter { id -> ignored.any { id.endsWith(it) } }.forEach {
                add("key $it is both ignored and trusted")
            }
            trustedIds.distinct().filter { it.length != FINGERPRINT_LENGTH }.forEach {
                add("trusted key $it is not a full fingerprint")
            }
            trusted.filter { it.getAttribute("group").isEmpty() && it.all("trusting").isEmpty() }.forEach {
                add("key ${it.getAttribute("id")} is trusted for every group")
            }
        }.map { "$METADATA: $it (claude/main/architecture.md, *Dependency verification*)" }
    }

    private fun Element.all(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }
}
