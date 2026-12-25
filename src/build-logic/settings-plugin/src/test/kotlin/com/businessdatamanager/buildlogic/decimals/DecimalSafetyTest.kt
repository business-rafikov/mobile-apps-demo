package com.businessdatamanager.buildlogic.decimals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DecimalSafetyTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun lines(source: String) = DecimalSafety.checkSource(source).map { it.substringBefore(':').toInt() }

    @Test
    fun `reports floating-point types, conversions and literals`() {
        val source = """
            val a: Double = 0.0
            val b = price.toDouble()
            val c = BigDecimal(0.1)
            val d = 2f
            val e = 1e3
            val f = text.toFloatOrNull()
        """.trimIndent()

        assertEquals(listOf(1, 1, 2, 3, 4, 5, 6), lines(source))
    }

    @Test
    fun `accepts exact decimals, integers and durations`() {
        val source = """
            val a = BigDecimal("0.1")
            val b = BigDecimal.valueOf(100L)
            val c = 10_000
            val d = 2.minutes
            val e = 0xFF
            val f = amount.setScale(2, RoundingMode.HALF_UP)
            val g = version.toDoubleDigits()
        """.trimIndent()

        assertEquals(emptyList<Int>(), lines(source))
    }

    @Test
    fun `ignores comments and strings`() {
        val source = """
            // A Double would lose cents: 0.1 + 0.2
            /* Float 1.5
               2.5 */
            val a = "Double 1.5"
            val b = ""${'"'}Float 2.5""${'"'}
            val c = '1'
        """.trimIndent()

        assertEquals(emptyList<Int>(), lines(source))
    }

    @Test
    fun `the marker allows a justified line`() {
        val source = "val ratio: Float = 0.5f // decimal-safe: UI animation, not money"

        assertEquals(emptyList<Int>(), lines(source))
    }

    @Test
    fun `checks only the listed source roots`() {
        fun write(path: String) = folder.root.resolve(path).apply { parentFile.mkdirs() }.writeText("val x = 1.5\n")
        write("core/model/src/main/kotlin/A.kt")
        write("domain/acme/src/main/kotlin/calc/B.kt")
        write("core/ui/src/main/kotlin/C.kt")
        write("core/model/src/test/kotlin/D.kt")

        val problems = DecimalSafety.check(folder.root)

        assertEquals(2, problems.size)
        assertTrue(problems[0].startsWith("core/model/src/main/kotlin/A.kt:1:"))
        assertTrue(problems[1].startsWith("domain/acme/src/main/kotlin/calc/B.kt:1:"))
    }
}
