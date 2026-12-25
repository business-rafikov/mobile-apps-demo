package com.businessdatamanager.buildlogic.compliance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SqlCipherEditionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun file(name: String, content: ByteArray = ByteArray(0)): File =
        folder.newFile(name).apply { writeBytes(content) }

    @Test
    fun `only the Community Edition artifact passes`() {
        assertEquals(
            emptyList<String>(),
            SqlCipherEdition.checkModules(listOf("net.zetetic:sqlcipher-android", "androidx.sqlite:sqlite"))
        )
        val rejected = listOf(
            "net.zetetic:android-database-sqlcipher",
            "net.zetetic:sqlcipher-android-fips",
            "net.zetetic.enterprise:cipher",
            "com.example:sqlcipher",
            ":local-SQLCipher"
        )
        val problems = SqlCipherEdition.checkModules(rejected)
        assertEquals(rejected.size, problems.size)
        rejected.forEach { artifact -> assertTrue(artifact, problems.any { " $artifact:" in it }) }
        assertTrue(problems.all { "SQLCipher edition gate" in it })
    }

    @Test
    fun `files that provide SQLCipher fail`() {
        val classes = zip("net/zetetic/database/sqlcipher/SQLiteDatabase.class" to ByteArray(1))
        val rejected = listOf(
            file("libsqlcipher.so"),
            file("renamed.jar", classes),
            file("native.aar", zip("AndroidManifest.xml" to ByteArray(1), "jni/arm64-v8a/libsqlcipher.so" to ByteArray(1))),
            file("nested.aar", zip("res/values.xml" to ByteArray(1), "classes.jar" to classes))
        )
        val problems = SqlCipherEdition.checkFiles(rejected)
        assertEquals(rejected.size, problems.size)
        rejected.forEach { artifact -> assertTrue(artifact.name, problems.any { " ${artifact.name} " in it }) }
    }

    @Test
    fun `other files pass`() {
        val files = listOf(
            file("other.jar", zip("com/example/A.class" to ByteArray(1))),
            file("other.aar", zip("classes.jar" to zip("com/example/B.class" to ByteArray(1)), "jni/x86/liba.so" to ByteArray(1))),
            file("broken.jar", "no archive".toByteArray()),
            folder.newFolder("classes")
        )
        assertEquals(emptyList<String>(), SqlCipherEdition.checkFiles(files))
    }
}
