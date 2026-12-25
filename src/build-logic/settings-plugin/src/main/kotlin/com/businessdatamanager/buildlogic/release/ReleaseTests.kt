package com.businessdatamanager.buildlogic.release

/** The tests every release build runs first (claude/main/release.md, *Tests before a release build*). */
object ReleaseTests {
    /** Run in every module that has them; the root `testDebugUnitTest` brings the gates and the pure Kotlin tests. */
    val TASKS = setOf(
        "ktlintCheck",
        "detekt",
        "lintDebug",
        "testDebugUnitTest",
        "verifyRoborazziDebug",
        "connectedDebugAndroidTest",
    )

    /** Limits the instrumented tests to some of them. */
    private const val RUNNER_ARGUMENTS = "android.testInstrumentationRunnerArguments."

    /** Ways to start the build that would leave out some of the tests; empty = all of them run. */
    fun problems(excludedTasks: Collection<String>, properties: Collection<String>): List<String> =
        excludedTasks.sorted().map { "the task $it is left out (-x)" } +
            properties.filter { it.startsWith(RUNNER_ARGUMENTS) }.sorted()
                .map { "the property $it limits the instrumented tests" }
}
