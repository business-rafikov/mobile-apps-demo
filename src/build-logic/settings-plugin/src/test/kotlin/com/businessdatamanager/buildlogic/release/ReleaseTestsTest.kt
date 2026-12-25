package com.businessdatamanager.buildlogic.release

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseTestsTest {
    @Test
    fun `a release build that runs everything has no problems`() {
        assertEquals(emptyList<String>(), ReleaseTests.problems(emptyList(), listOf("org.gradle.jvmargs")))
    }

    @Test
    fun `left out tasks and limited instrumented tests are problems`() {
        val property = "android.testInstrumentationRunnerArguments.class"
        assertEquals(
            listOf(
                "the task connectedDebugAndroidTest is left out (-x)",
                "the property $property limits the instrumented tests",
            ),
            ReleaseTests.problems(listOf("connectedDebugAndroidTest"), listOf(property)),
        )
    }
}
