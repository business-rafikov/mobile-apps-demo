package com.businessdatamanager.buildlogic.branding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BrandingLayersTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun layer(name: String, vararg files: Pair<String, String>): File {
        val root = temp.newFolder(name, "res")
        files.forEach { (path, content) -> root.resolve(path).apply { parentFile.mkdirs() }.writeText(content) }
        return root
    }

    private fun strings(vararg entries: Pair<String, String>) =
        """<?xml version="1.0" encoding="utf-8"?><resources>""" +
            entries.joinToString("") { (name, value) -> """<string name="$name">$value</string>""" } +
            "</resources>"

    private fun merged(output: File, folder: String = "values") =
        output.resolve(folder).resolve(BrandingLayers.MERGED_VALUES_FILE).readText()

    @Test
    fun laterLayersOverrideSingleValues() {
        val app = layer(
            "app",
            "values/strings_branding.xml" to strings("branding_app_name" to "App", "branding_slogan" to "Slogan"),
        )
        val master = layer("master", "values/strings_branding.xml" to strings("branding_app_name" to "Master"))
        val acme = layer(
            "acme",
            "values/strings_branding.xml" to strings("branding_slogan" to "Acme slogan"),
        )
        val output = temp.root.resolve("out")

        BrandingLayers.merge(listOf(app, master, acme), output)

        val text = merged(output)
        assertTrue(text.contains(">Master<"))
        assertTrue(text.contains(">Acme slogan<"))
        assertFalse(text.contains(">App<"))
        assertFalse(text.contains(">Slogan<"))
    }

    @Test
    fun theSuffixIsAddedToTheAppNameOnlyInEveryLanguage() {
        val app = layer(
            "app",
            "values/strings_branding.xml" to strings("branding_app_name" to "App", "branding_slogan" to "Slogan"),
            "values-de/strings_branding.xml" to strings("branding_app_name" to "Programm"),
        )
        val output = temp.root.resolve("out")

        BrandingLayers.merge(listOf(app), output, appNameSuffix = " (debug)")

        assertTrue(merged(output).contains(">App (debug)<"))
        assertTrue(merged(output).contains(">Slogan<"))
        assertTrue(merged(output, "values-de").contains(">Programm (debug)<"))
    }

    @Test
    fun qualifiersAreMergedSeparately() {
        val master = layer(
            "master",
            "values/strings_branding.xml" to strings("branding_app_name" to "Master"),
            "values-de/strings_branding.xml" to strings("branding_app_name" to "Meister"),
        )
        val acme = layer("acme", "values/strings_branding.xml" to strings("branding_app_name" to "Acme"))
        val output = temp.root.resolve("out")

        BrandingLayers.merge(listOf(master, acme), output)

        assertTrue(merged(output).contains(">Acme<"))
        assertTrue(merged(output, "values-de").contains(">Meister<"))
    }

    @Test
    fun fileResourcesAreOverriddenByNameAcrossExtensions() {
        val master = layer(
            "master",
            "mipmap-hdpi/ic_launcher.webp" to "master-webp",
            "drawable/ic_launcher_background.xml" to "<vector/>",
        )
        val acme = layer("acme", "mipmap-hdpi/ic_launcher.png" to "acme-png")
        val output = temp.root.resolve("out")

        BrandingLayers.merge(listOf(master, acme), output)

        assertEquals(listOf("ic_launcher.png"), output.resolve("mipmap-hdpi").list()!!.toList())
        assertEquals("acme-png", output.resolve("mipmap-hdpi/ic_launcher.png").readText())
        assertTrue(output.resolve("drawable/ic_launcher_background.xml").isFile)
    }

    @Test
    fun missingAndEmptyLayersAreSkippedAndOutputIsRebuilt() {
        val output = temp.root.resolve("out")
        output.resolve("stale/old.xml").apply { parentFile.mkdirs() }.writeText("x")
        val master = layer("master", "values/strings_branding.xml" to strings("branding_app_name" to "Master"))

        BrandingLayers.merge(listOf(temp.root.resolve("missing"), temp.newFolder("empty"), master), output)

        assertFalse(output.resolve("stale").exists())
        assertTrue(merged(output).contains(">Master<"))
    }

    @Test
    fun itemAndTypedTagAreTheSameResource() {
        val a = layer("a", "values/colors.xml" to """<resources><color name="brand">#000000</color></resources>""")
        val b = layer(
            "b",
            "values/colors.xml" to """<resources><item type="color" name="brand">#FFFFFF</item></resources>""",
        )
        val output = temp.root.resolve("out")

        BrandingLayers.merge(listOf(a, b), output)

        val text = merged(output)
        assertTrue(text.contains("#FFFFFF"))
        assertFalse(text.contains("#000000"))
    }
}
