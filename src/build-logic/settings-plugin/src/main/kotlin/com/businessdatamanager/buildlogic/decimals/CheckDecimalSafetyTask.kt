package com.businessdatamanager.buildlogic.decimals

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Runs [DecimalSafety] over the Gradle root; part of the quick check (CLAUDE.md §4). */
@DisableCachingByDefault(because = "Fast check without outputs")
abstract class CheckDecimalSafetyTask : DefaultTask() {
    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    @TaskAction
    fun check() {
        val problems = DecimalSafety.check(rootDirectory.get().asFile)
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString(
                    separator = "\n  - ",
                    prefix = "Floating point where exact decimals are required (claude/features/calculations.md):\n  - "
                )
            )
        }
    }
}
