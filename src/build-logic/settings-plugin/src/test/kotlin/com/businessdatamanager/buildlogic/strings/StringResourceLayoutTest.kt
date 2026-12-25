package com.businessdatamanager.buildlogic.strings

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StringResourceLayoutTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun write(path: String, body: String) {
        folder.root.resolve(path).apply { parentFile.mkdirs() }
            .writeText("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n$body\n</resources>\n")
    }

    private fun check() = StringResourceLayout.check(folder.root)

    @Test
    fun `accepts the documented layout`() {
        write("core/l10n/src/main/res/values/strings_records.xml", """<string name="records_nav_label">Records</string>""")
        write("core/l10n/src/main/res/values-de/strings_records.xml", """<string name="records_nav_label">Datensätze</string>""")
        write("domain/acme/src/main/res/values/strings_domain_fields.xml", """<string name="domain_fields_price_label">Price</string>""")
        write("branding/res/values/strings_branding.xml", """<string name="branding_app_name">Acme</string>""")
        write("domain/master/branding/res/values/strings_branding.xml", """<string name="branding_app_name">M</string>""")
        // A branding layer may override a single language only.
        write("domain/acme/branding/res/values-de/strings_branding.xml", """<string name="branding_app_name">A</string>""")
        write("app/src/main/res/values/colors.xml", """<color name="black">#000000</color>""")
        write("app/build/intermediates/res/values/strings.xml", """<string name="generated">x</string>""")

        assertEquals(emptyList<String>(), check())
    }

    @Test
    fun `rejects strings outside the allowed folders`() {
        write("feature/export/src/main/res/values/strings_export.xml", """<string name="export_title">Export</string>""")

        assertEquals(1, check().size)
    }

    @Test
    fun `rejects unknown topics and files without topic`() {
        write("core/l10n/src/main/res/values/strings.xml", """<string name="app_name">App</string>""")
        write("core/l10n/src/main/res/values/strings_misc.xml", """<string name="misc_ok">OK</string>""")
        write("domain/acme/src/main/res/values/strings_fields.xml", """<string name="domain_fields_a">A</string>""")
        write("branding/res/values/strings_brand.xml", """<string name="branding_app_name">A</string>""")

        assertEquals(4, check().size)
    }

    @Test
    fun `rejects keys without the topic prefix`() {
        write(
            "core/l10n/src/main/res/values/strings_export.xml",
            """<string name="export_ok">OK</string><plurals name="records_count"><item quantity="other">%d</item></plurals>""",
        )
        write("branding/res/values/strings_branding.xml", """<string name="app_name">Acme</string>""")

        assertEquals(2, check().size)
    }

    @Test
    fun `rejects language folders with different files`() {
        write("core/l10n/src/main/res/values/strings_common.xml", """<string name="common_ok">OK</string>""")
        write("core/l10n/src/main/res/values/strings_errors.xml", """<string name="errors_io">I/O</string>""")
        write("core/l10n/src/main/res/values-de/strings_common.xml", """<string name="common_ok">OK</string>""")
        write("core/l10n/src/main/res/values-fr/strings_common.xml", """<string name="common_ok">OK</string>""")
        write("core/l10n/src/main/res/values-fr/strings_errors.xml", """<string name="errors_io">E/S</string>""")
        write("core/l10n/src/main/res/values-fr/strings_data.xml", """<string name="data_x">X</string>""")

        val problems = check()

        assertEquals(problems.toString(), 2, problems.size)
    }

    @Test
    fun `rejects placeholder mismatches and unknown keys in translations`() {
        write(
            "core/l10n/src/main/res/values/strings_export.xml",
            """<string name="export_done">Exported %1${'$'}d records to %2${'$'}s (100%%)</string>
              |<plurals name="export_count"><item quantity="one">%d record</item><item quantity="other">%d records</item></plurals>
            """.trimMargin(),
        )
        write(
            "core/l10n/src/main/res/values-de/strings_export.xml",
            """<string name="export_done">%2${'$'}s: %1${'$'}s Datensätze exportiert</string>
              |<plurals name="export_count"><item quantity="one">ein Datensatz</item><item quantity="other">%d Datensätze</item></plurals>
              |<string name="export_extra">Extra</string>
            """.trimMargin(),
        )

        val problems = check()

        assertEquals(problems.toString(), 2, problems.size)
    }

    @Test
    fun `branding layers use the branding file and prefix`() {
        write("domain/acme/branding/res/values/strings_brand.xml", """<string name="branding_app_name">A</string>""")
        write("domain/acme/branding/res/values/strings_branding.xml", """<string name="app_name">A</string>""")

        assertEquals(2, check().size)
    }
}
