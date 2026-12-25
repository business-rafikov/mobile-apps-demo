package com.businessdatamanager.buildlogic.branding

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * Merges the branding layers into one resource folder (claude/main/branches.md, *Branding layers*):
 * 1. `branding/res` (main app branding), 2. `domain/master/branding/res` (master domain), 3. the active domain's
 * `branding/res` (domain branch). A later layer overrides an earlier one:
 * - `values*` XML per resource (qualifier folder + type + name), so a layer may override a single string;
 * - other files per resource (qualifier folder + name without extension), so `ic_launcher.xml` can replace
 *   `ic_launcher.webp`.
 * Missing layers are skipped. The output is written from scratch. The app name gets the build type's suffix, if any.
 */
object BrandingLayers {
    /** Name of the generated values file in each `values*` folder. */
    const val MERGED_VALUES_FILE = "branding_merged.xml"

    private const val VALUES = "values"
    private const val APP_NAME_KEY = "string/branding_app_name"

    fun merge(layers: List<File>, output: File, appNameSuffix: String = "") {
        output.deleteRecursively()
        output.mkdirs()
        val values = linkedMapOf<String, ValuesFolder>()
        val files = linkedMapOf<Pair<String, String>, File>()
        layers.filter { it.isDirectory }.forEach { layer ->
            layer.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }.forEach { folder ->
                folder.listFiles().orEmpty().filter { it.isFile }.sortedBy { it.name }.forEach { file ->
                    if (folder.name == VALUES || folder.name.startsWith("$VALUES-")) {
                        if (file.extension == "xml") values.getOrPut(folder.name) { ValuesFolder() }.add(file)
                    } else {
                        files[folder.name to resourceName(file)] = file
                    }
                }
            }
        }
        files.forEach { (key, file) -> file.copyTo(output.resolve(key.first).resolve(file.name)) }
        values.forEach { (folder, merged) ->
            merged.write(output.resolve(folder).resolve(MERGED_VALUES_FILE), appNameSuffix)
        }
    }

    /** `ic_launcher.webp` → `ic_launcher`; nine-patches keep their base name too. */
    internal fun resourceName(file: File): String = file.name.substringBefore('.')

    /** The resources of one `values*` folder across all layers; a later definition replaces an earlier one. */
    private class ValuesFolder {
        private val resources = linkedMapOf<String, Element>()
        private val namespaces = linkedMapOf<String, String>()

        fun add(file: File) {
            val root = parse(file).documentElement
            for (i in 0 until root.attributes.length) {
                val attribute = root.attributes.item(i)
                if (attribute.nodeName.startsWith("xmlns")) namespaces[attribute.nodeName] = attribute.nodeValue
            }
            val children = root.childNodes
            for (i in 0 until children.length) {
                val element = children.item(i) as? Element ?: continue
                resources[key(element)] = element
            }
        }

        fun write(target: File, appNameSuffix: String) {
            resources[APP_NAME_KEY]?.let { it.textContent += appNameSuffix }
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument()
            val root = document.createElement("resources")
            namespaces.forEach { (name, value) -> root.setAttribute(name, value) }
            document.appendChild(root)
            resources.values.forEach { root.appendChild(document.importNode(it, true)) }
            target.parentFile.mkdirs()
            TransformerFactory.newInstance().newTransformer().apply {
                setOutputProperty(OutputKeys.INDENT, "yes")
                setOutputProperty(OutputKeys.ENCODING, "utf-8")
            }.transform(DOMSource(document), StreamResult(target))
        }

        // `<item type="string" name="x">` and `<string name="x">` are the same resource.
        private fun key(element: Element): String {
            val type = if (element.tagName == "item") element.getAttribute("type") else element.tagName
            return "$type/${element.getAttribute("name")}"
        }

        private fun parse(file: File) = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = false }
            .newDocumentBuilder()
            .parse(file)
    }
}
