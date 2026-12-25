package com.businessdatamanager.buildlogic.compliance

import com.businessdatamanager.buildlogic.config.TargetLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ComplianceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun manifest(body: String) = folder.newFile("AndroidManifest.xml").apply {
        writeText(
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="x">
            $body
            </manifest>
            """.trimIndent()
        )
    }

    @Test
    fun `manifest with approved entries passes`() {
        val file = manifest(
            """
            <uses-permission android:name="android.permission.RECORD_AUDIO"/>
            <uses-permission android:name="com.acme.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"/>
            <application android:allowBackup="false" android:fullBackupContent="false"
                android:dataExtractionRules="@xml/rules">
                <activity android:name="com.businessdatamanager.MainActivity" android:exported="true"/>
                <receiver android:name="androidx.profileinstaller.ProfileInstallReceiver" android:exported="true"
                    android:permission="android.permission.DUMP"/>
                <provider android:name="androidx.startup.InitializationProvider"/>
            </application>
            """
        )

        assertEquals(emptyList<String>(), ManifestCompliance.check(file, "com.acme.app"))
    }

    @Test
    fun `forbidden and unknown manifest entries fail`() {
        val file = manifest(
            """
            <uses-permission android:name="android.permission.INTERNET"/>
            <uses-permission android:name="android.permission.WAKE_LOCK"/>
            <uses-permission android:name="other.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"/>
            <application android:allowBackup="false" android:fullBackupContent="false"
                android:dataExtractionRules="@xml/rules">
                <service android:name="com.vendor.TrackingService"/>
            </application>
            """
        )

        val problems = ManifestCompliance.check(file, "com.acme.app")

        assertEquals(4, problems.size)
        assertTrue(problems[0].startsWith("Forbidden permission android.permission.INTERNET"))
        assertTrue(problems.last().contains("service com.vendor.TrackingService"))
    }

    @Test
    fun `banned dependencies fail and others pass`() {
        val problems = DependencyCompliance.check(
            listOf(
                "androidx.room:room-runtime",
                "com.google.crypto.tink:tink-android",
                "com.google.firebase:firebase-analytics",
                "com.google.android.gms:play-services-base",
                "com.squareup.okhttp3:okhttp",
                "com.arthenica:ffmpeg-kit-full",
                "org.example:libopus-android",
                "org.example:lame",
                "androidx.media3:media3-decoder-ffmpeg"
            )
        )

        assertEquals(7, problems.size)
        assertTrue(problems.none { it.contains("room") || it.contains("tink") })
    }

    @Test
    fun `approved Play services modules pass only together with the review library`() {
        val withReview = listOf(
            "com.google.android.play:review",
            "com.google.android.play:core-common",
            "com.google.android.gms:play-services-basement",
            "com.google.android.gms:play-services-tasks"
        )
        assertEquals(emptyList<String>(), DependencyCompliance.check(withReview))
        assertEquals(2, DependencyCompliance.check(withReview - "com.google.android.play:review").size)
        assertEquals(
            1,
            DependencyCompliance.check(withReview + "com.google.android.gms:play-services-base").size
        )
    }

    @Test
    fun `codec names match whole words only`() {
        assertEquals(
            emptyList<String>(),
            DependencyCompliance.check(listOf("org.example:flame-graph", "org.example:propus", "org.example:blame"))
        )
    }

    @Test
    fun `the term check allows the attribution, rule statements and the decoder`() {
        assertEquals(
            listOf(1, 2, 3),
            TermCompliance.checkText("Scan the QR code\nqr-code reader\nval QR_CODE = 1")
                .map { it.substringBefore(':').toInt() }
        )
        assertEquals(
            emptyList<String>(),
            TermCompliance.checkText(
                "QR Code is a registered trademark of DENSO WAVE INCORPORATED.\nNEVER write \"QR code\".\nRead a QR."
            )
        )
        assertTrue(TermCompliance.ALLOWED_FILES.any { it.matches("core/media/src/main/kotlin/a/scan/ScanDecoder.kt") })
    }

    @Test
    fun `the term check walks text files and skips build output`() {
        folder.root.resolve("core/a.md").apply { parentFile.mkdirs() }.writeText("A QR code\n")
        folder.root.resolve("core/build/b.md").apply { parentFile.mkdirs() }.writeText("A QR code\n")
        folder.root.resolve("core/c.png").writeText("QR code")

        assertEquals(listOf("core/a.md:1"), TermCompliance.check(folder.root).map { it.substringBeforeLast(':') })
    }

    @Test
    fun `backup, debuggable and exported components are checked`() {
        val file = manifest(
            """
            <application android:allowBackup="true" android:debuggable="true">
                <provider android:name="androidx.startup.InitializationProvider" android:exported="true"/>
                <receiver android:name="androidx.profileinstaller.ProfileInstallReceiver" android:exported="true"/>
            </application>
            """
        )

        val problems = ManifestCompliance.check(file, "com.acme.app")

        assertTrue(problems.any { it.contains("allowBackup") })
        assertTrue(problems.any { it.contains("fullBackupContent") })
        assertTrue(problems.any { it.contains("dataExtractionRules") })
        assertTrue(problems.any { it.contains("debuggable") })
        assertTrue(problems.any { it.contains("InitializationProvider' is exported") })
        assertTrue(problems.any { it.contains("must be protected by android.permission.DUMP") })
    }

    private fun write(path: String, text: String) =
        folder.root.resolve(path).apply { parentFile.mkdirs() }.writeText(text)

    @Test
    fun `publisher details are found without printing them`() {
        write("domain.defaults.properties.example", "supportEmail=support@acme.example\nlegalCompanyName=ACME Ltd.\n")
        write("domain.defaults.properties", "supportEmail=help@real-shop.test\nlegalCompanyName=ACME Ltd.\n")
        write("claude/a.md", "Write to HELP@real-shop.test\n")
        write("claude/b.md", "Sample: ACME Ltd.\n")

        val problems = SourceCompliance.publisherLeaks(folder.root, listOf("claude/a.md", "claude/b.md"))

        assertEquals(1, problems.size)
        assertTrue(problems.single().startsWith("claude/a.md: contains the real value of 'supportEmail'"))
        assertTrue(problems.none { it.contains("real-shop") })
    }

    @Test
    fun `secrets and keystores are found`() {
        write("a.properties", "storePassword=hunter2\n")
        write("b.kt", "val key = \"AIza" + "a".repeat(35) + "\"\n")
        write("c.md", "Set the store password in keystore.properties.\n")
        write("release.jks", "x")

        val problems = SourceCompliance.secrets(folder.root, listOf("a.properties", "b.kt", "c.md", "release.jks"))

        assertEquals(listOf("a.properties:1", "b.kt:1", "release.jks"), problems.map { it.substringBefore(": ") })
    }

    @Test
    fun `logging is found only in production code and outside comments`() {
        write("core/data/src/main/kotlin/A.kt", "import android.util.Log\nfun a() { Log.d(\"t\", \"x\") }\n// println(x)\n")
        write("core/data/src/main/kotlin/B.kt", "fun b() { println(1) } // log-safe: test\n")
        write("core/data/src/test/kotlin/C.kt", "fun c() { println(1) }\n")

        val files = listOf(
            "core/data/src/main/kotlin/A.kt",
            "core/data/src/main/kotlin/B.kt",
            "core/data/src/test/kotlin/C.kt"
        )
        val problems = SourceCompliance.logging(folder.root, files)

        assertEquals(listOf("core/data/src/main/kotlin/A.kt:1", "core/data/src/main/kotlin/A.kt:2"),
            problems.map { it.substringBefore(": ") })
    }

    @Test
    fun `every schema table must be in the data inventory`() {
        write("claude/main/privacy-legal.md", "# P\n## Data inventory\n| `photos` |\n## Next\n| `tasks` |\n")
        write("core/data/schemas/Db/1.json", "{\"tableName\": \"old\"}")
        write("core/data/schemas/Db/2.json", "{\"tableName\": \"photos\"}, {\"tableName\": \"tasks\"}")

        val problems = SourceCompliance.dataInventory(folder.root)

        assertEquals(1, problems.size)
        assertTrue(problems.single().startsWith("Table 'tasks'"))
    }

    @Test
    fun `every DataStore file must be in the data inventory`() {
        write("claude/main/privacy-legal.md", "# P\n## Data inventory\n| DataStore `settings` |\n## Next\n")
        write(
            "core/a/src/main/kotlin/A.kt",
            "val a = context.preferencesDataStoreFile(\"settings\")\n" +
                "val b = context.preferencesDataStoreFile(Vault.FILE)\nval c = context.preferencesDataStoreFile(name())"
        )
        write("core/b/src/main/kotlin/Vault.kt", "class Vault {\n    companion object {\n        const val FILE = \"vault\"\n    }\n}")
        write("core/a/src/test/kotlin/T.kt", "val t = context.preferencesDataStoreFile(\"test_only\")")

        val problems = SourceCompliance.dataStoreInventory(folder.root)

        assertEquals(2, problems.size)
        assertTrue(problems[0].startsWith("DataStore file 'vault'"))
        assertTrue(problems[1].contains("cannot resolve the DataStore file name"))
    }

    @Test
    fun `translated files are checked in their language`() {
        folder.root.resolve("core/l10n/src/main/res/values-fr/strings_a.xml").apply { parentFile.mkdirs() }
            .writeText("<string>Lire le code QR</string>\n<string>Lire le QR</string>\n")
        folder.root.resolve("store/hi/listing.txt").apply { parentFile.mkdirs() }.writeText("QR-कोड स्कैन करें\n")
        folder.root.resolve("core/l10n/src/main/res/values-b+hi+Latn/strings_a.xml").apply { parentFile.mkdirs() }
            .writeText("<string>QR kod padhen</string>\n")
        folder.root.resolve("core/l10n/src/main/res/values-in/strings_a.xml").apply { parentFile.mkdirs() }
            .writeText("<string>Pindai kode QR</string>\n")
        folder.root.resolve("claude/legal/ja/terms.md").apply { parentFile.mkdirs() }
            .writeText("QRコード is a registered trademark of DENSO WAVE INCORPORATED.\n")
        folder.root.resolve("docs.md").writeText("code QR in an untranslated file\n")

        assertEquals(
            listOf(
                "core/l10n/src/main/res/values-b+hi+Latn/strings_a.xml:1",
                "core/l10n/src/main/res/values-fr/strings_a.xml:1",
                "core/l10n/src/main/res/values-in/strings_a.xml:1",
                "store/hi/listing.txt:1"
            ),
            TermCompliance.check(folder.root, listOf("en", "fr", "hi", "hi-Latn", "id", "ja"))
                .map { it.substringBeforeLast(':') }
        )
    }

    @Test
    fun `every target language has an entry`() {
        val catalog = TargetLanguages.parse(java.io.File("../../" + TargetLanguages.CATALOG_FILE).readText())
        assertEquals(emptyList<String>(), TermCompliance.check(folder.root, catalog))
    }

    @Test
    fun `a supported language without an entry fails`() {
        val problems = TermCompliance.check(folder.root, listOf("en", "xx-YY"))
        assertEquals(1, problems.size)
        assertTrue(problems.single().startsWith("language 'xx'"))
    }

    @Test
    fun `translated paths map to their primary language`() {
        assertEquals("pt", TermCompliance.languageOf("core/l10n/src/main/res/values-pt-rBR/strings_a.xml"))
        assertEquals("zh", TermCompliance.languageOf("core/l10n/src/main/res/values-b+zh+Hans/strings_a.xml"))
        assertEquals("sw", TermCompliance.languageOf("claude/legal/sw/privacy_policy.md"))
        assertEquals(null, TermCompliance.languageOf("core/l10n/src/main/res/values/strings_a.xml"))
        assertEquals(null, TermCompliance.languageOf("core/l10n/src/main/res/values-night/colors.xml"))
    }

    private val schema = """
        {"database": {"entities": [
          {"tableName": "notes", "fields": [
            {"fieldPath": "id", "columnName": "id", "affinity": "TEXT", "notNull": true},
            {"fieldPath": "body", "columnName": "body", "affinity": "TEXT", "notNull": false}
          ], "primaryKey": {"columnNames": ["id"]}}
        ]}}
    """.trimIndent()

    private fun schemaDoc(rows: String, extra: String = "") =
        "# S\n## Tables\n### `notes`\n| Column | Kotlin type | SQLite | Null | Description |\n|---|---|---|---|---|\n" +
            rows + "\n- **Indexes:** none.\n" + extra + "\n## Lifecycle\n"

    @Test
    fun `schema and document must match`() {
        write("core/data/schemas/x.CommonDatabase/1.json", schema)
        write(
            "claude/data/common-db.md",
            schemaDoc(
                "| `id` | UUID | `TEXT` | no | Key |\n| `body` | `String` | `TEXT` | yes | Text |\n" +
                    "| `tag` | `String` | `TEXT` | yes | Later. *Specified, not implemented yet* |",
                "### `links` (specified, not implemented yet)\n| Column | Kotlin type | SQLite | Null | Description |\n" +
                    "|---|---|---|---|---|\n| `a` | UUID | `TEXT` | no | A |\n"
            )
        )
        assertEquals(emptyList<String>(), SourceCompliance.schemaDocs(folder.root))
    }

    @Test
    fun `schema drift is reported`() {
        write("core/data/schemas/x.CommonDatabase/1.json", schema)
        write(
            "claude/data/common-db.md",
            schemaDoc("| `id` | UUID | `INTEGER` | no | Key |\n| `extra` | `String` | `TEXT` | yes | Gone |")
        )
        val problems = SourceCompliance.schemaDocs(folder.root)
        assertEquals(3, problems.size)
        assertTrue(problems.any { it.contains("'notes.id' is TEXT in the schema, INTEGER") })
        assertTrue(problems.any { it.contains("'notes.body' of the schema is not documented") })
        assertTrue(problems.any { it.contains("'notes.extra' is documented but not in the schema") })
    }

    @Test
    fun `a database without a mapped document fails`() {
        write("core/other/schemas/x.OtherDatabase/1.json", schema)
        assertTrue(SourceCompliance.schemaDocs(folder.root).single().contains("no schema document is mapped"))
    }

    @Test
    fun `a detail written in two documents is reported`() {
        val rule = "Every export file is encrypted with the password the user chose for this export before it is shared."
        write("claude/features/a.md", "# A\n$rule\n")
        write("claude/main/b.md", "# B\nIntro.\n- $rule\n")
        write("claude/legal/en/c.md", "$rule\n")
        val problems = SourceCompliance.docDuplication(folder.root)
        assertEquals(1, problems.size)
        assertTrue(problems.single().startsWith("claude/features/a.md and claude/main/b.md share the passage"))
    }

    @Test
    fun `links, tables and code are not counted as duplicated prose`() {
        val link = "(`features/settings.md`; available only while \"Allow encryption\" is on, `features/storage-encryption.md`, *Security page*)"
        val row = "| one | two | three | four | five | six | seven | eight | nine | ten | eleven | twelve | thirteen |"
        write("claude/features/a.md", "Export uses the setting $link today.\n$row\n```\n$row\n```\n")
        write("claude/main/b.md", "Backups use the setting $link too.\n$row\n")
        assertEquals(emptyList<String>(), SourceCompliance.docDuplication(folder.root))
    }
}
