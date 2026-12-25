package com.businessdatamanager.buildlogic.strings

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Runs [StringResourceLayout] over the Gradle root; part of the quick check (CLAUDE.md §4). */
@DisableCachingByDefault(because = "Fast check without outputs")
abstract class CheckStringResourcesTask : DefaultTask() {
    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    @TaskAction
    fun check() {
        val problems = StringResourceLayout.check(rootDirectory.get().asFile)
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString(
                    separator = "\n  - ",
                    prefix = "String resource layout violations (claude/main/localization.md §4):\n  - ",
                ),
            )
        }
    }
}
