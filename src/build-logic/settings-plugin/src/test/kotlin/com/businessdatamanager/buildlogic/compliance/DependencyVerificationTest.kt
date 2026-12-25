package com.businessdatamanager.buildlogic.compliance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DependencyVerificationTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val trusted = "A".repeat(40)
    private val ignored = "B".repeat(40)

    private fun problems(
        keyServers: String = "<key-servers enabled=\"false\"/>",
        signatures: String = "true",
        trust: String = "<trusted-key id=\"$trusted\" group=\"a.b\"/>",
        fileKey: String = trusted
    ): List<String> {
        folder.root.resolve(DependencyVerification.METADATA).apply { parentFile.mkdirs() }.writeText(
            """
            <verification-metadata>
               <configuration>
                  <verify-metadata>true</verify-metadata>
                  <verify-signatures>$signatures</verify-signatures>
                  $keyServers
                  <ignored-keys><ignored-key id="$ignored" reason="r"/></ignored-keys>
                  <trusted-keys>$trust</trusted-keys>
               </configuration>
               <components><component group="a" name="b" version="1">
                  <artifact name="b.pom"><pgp value="$fileKey"/></artifact>
               </component></components>
            </verification-metadata>
            """.trimIndent()
        )
        return DependencyVerification.problems(folder.root)
    }

    private fun assertProblem(part: String, problems: List<String>) {
        assertEquals(problems.toString(), 1, problems.size)
        assertTrue(problems.single(), part in problems.single())
    }

    @Test
    fun `reviewed settings pass`() = assertEquals(emptyList<String>(), problems())

    @Test
    fun `key servers must be disabled explicitly`() {
        assertProblem("key servers", problems(keyServers = ""))
        assertProblem("key servers", problems(keyServers = "<key-servers enabled=\"true\"/>"))
    }

    @Test
    fun `signature verification must stay on`() = assertProblem("verify-signatures", problems(signatures = "false"))

    @Test
    fun `an ignored key must not be trusted, also not for one file`() {
        assertProblem("both ignored", problems(trust = "<trusted-key id=\"$ignored\" group=\"a\"/>"))
        assertProblem("both ignored", problems(fileKey = ignored))
    }

    @Test
    fun `trusted keys need a full fingerprint and a group`() {
        assertProblem("full fingerprint", problems(trust = "<trusted-key id=\"${"C".repeat(16)}\" group=\"a\"/>"))
        assertProblem("every group", problems(trust = "<trusted-key id=\"$trusted\"/>"))
    }

    @Test
    fun `a missing file is reported`() = assertProblem("missing", DependencyVerification.problems(folder.root))
}
