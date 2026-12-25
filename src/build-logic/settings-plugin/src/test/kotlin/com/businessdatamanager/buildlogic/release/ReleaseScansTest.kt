package com.businessdatamanager.buildlogic.release

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseScansTest {
    private val osv = """
        {"results": [{"source": {"path": "gradle/verification-metadata.xml"}, "packages": [{
          "package": {"name": "org.sample:parser", "version": "1.0", "ecosystem": "Maven"},
          "vulnerabilities": [{"id": "GHSA-1", "summary": "Reads too much", "affected": [
            {"package": {"name": "org.sample:parser"}, "ranges": [{"events": [{"introduced": "0"}, {"fixed": "1.1"}]}]},
            {"package": {"name": "org.other:parser"}, "ranges": [{"events": [{"fixed": "9.9"}]}]}]}],
          "groups": [{"ids": ["GHSA-1"], "max_severity": "7.5"}]}]}]}
    """.trimIndent()

    private val scancode = """
        {"files": [
          {"path": "a", "type": "directory", "detected_license_expression": null, "copyrights": [], "scan_errors": []},
          {"path": "a/B.kt", "type": "file", "detected_license_expression": "mit",
           "copyrights": [{"copyright": "Copyright (c)\n Sample | Author"}], "scan_errors": []}]}
    """.trimIndent()

    @Test
    fun `a missing tool is reported with its installation page`() {
        ScanTool.entries.forEach { tool ->
            assertTrue(tool.problem(null).orEmpty().contains(tool.installation))
        }
    }

    @Test
    fun `the tool version is checked`() {
        assertNull(ScanTool.OSV_SCANNER.problem("osv-scanner version: 2.3.1\ncommit: n/a"))
        assertNotNull(ScanTool.OSV_SCANNER.problem("osv-scanner version: 3.0.0"))
        assertNotNull(ScanTool.SCANCODE.problem("no version"))
        assertNull(ScanTool.SCANCODE.problem("ScanCode version: 32.4.0"))
    }

    @Test
    fun `a vulnerability names severity, fixed version and whether it ships`() {
        val finding = ScanResults.vulnerabilities(osv, shipped = setOf("org.sample:parser")).single()
        assertEquals("vulnerability:org.sample:parser:1.0:GHSA-1", finding.id)
        assertEquals("severity 7.5; fixed in 1.1; ships in the app; Reads too much", finding.details)
        assertTrue("build only" in ScanResults.vulnerabilities(osv, emptySet()).single().details)
        assertEquals(emptyList<ScanFinding>(), ScanResults.vulnerabilities("""{"results": []}""", emptySet()))
    }

    @Test
    fun `every licence and copyright notice of a file is a finding`() {
        assertEquals(
            listOf("a/B.kt:Copyright (c) Sample Author", "a/B.kt:licence mit"),
            ScanResults.licences(scancode).map { it.id },
        )
    }

    @Test
    fun `an unexpected result never looks like nothing found`() {
        assertThrows(IllegalStateException::class.java) { ScanResults.vulnerabilities("{}", emptySet()) }
        assertThrows(IllegalStateException::class.java) { ScanResults.licences("""{"files": null}""") }
        assertThrows(IllegalStateException::class.java) {
            ScanResults.licences("""{"files": [{"path": "x", "scan_errors": ["timeout"]}]}""")
        }
    }

    @Test
    fun `a decision counts for its release only and needs a fitting choice and a reason`() {
        val finding = ScanResults.licences(scancode).last()
        fun decided(text: String) = ScanDecisions.parse(text, "1.0 (1)").of(finding)

        assertEquals(
            ScanDecision("false-positive", "a | b"),
            decided("release | 1.0 (1)\n# note\n\n${finding.id} | false-positive | a | b"),
        )
        assertNull(decided("release | 0.9 (0)\n${finding.id} | false-positive | sample"))
        assertNull(decided("${finding.id} | false-positive | sample"))
        assertNull(decided("release | 1.0 (1)\n${finding.id} | accept | sample"))
        assertNull(decided("release | 1.0 (1)\n${finding.id} | source | "))
        assertNull(decided(""))
    }

    @Test
    fun `the template lists the findings without deciding them`() {
        val findings = ScanResults.licences(scancode) + ScanResults.SNIPPETS_NOT_RUN
        val template = ScanDecisions.template("1.0 (1)", findings)
        assertTrue(findings.all { it.id in template })
        assertTrue(findings.all { ScanDecisions.parse(template, "1.0 (1)").of(it) == null })
    }

    @Test
    fun `the record names every finding with its decision`() {
        val findings = ScanResults.vulnerabilities(osv, emptySet()) + ScanResults.SNIPPETS_NOT_RUN
        val release = ScannedRelease("2026-01-02T03:04Z", "1.0", 1, "sample", "main", "abc", true)
        val decisions = ScanDecisions.parse("release | 1.0 (1)\n${findings[0].id} | accept | not reachable", release.id)
        val record = scanRecord(release, listOf("OSV-Scanner 2.3" to "osv-scanner scan"), findings, decisions)
        assertTrue("- Commit: abc with uncommitted changes" in record)
        assertTrue("Decision: accept: not reachable" in record)
        assertTrue("Decision: UNDECIDED" in record)
        assertTrue("## Licence and copyright texts: 0 findings" in record)
    }
}
