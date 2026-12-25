package com.businessdatamanager.buildlogic.compliance

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Runs the [SourceCompliance] checks over the Gradle root; part of the quick check (CLAUDE.md §4). Messages never
 * contain the secrets or publisher details that were found.
 */
@DisableCachingByDefault(because = "Fast check without outputs")
abstract class CheckSourceComplianceTask : DefaultTask() {
    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    @TaskAction
    fun check() {
        val root = rootDirectory.get().asFile
        val files = SourceCompliance.committableFiles(root)
        val problems = SourceCompliance.publisherLeaks(root, files) + SourceCompliance.secrets(root, files) +
            SourceCompliance.logging(root, files) + SourceCompliance.wrapperJar(root) +
            SourceCompliance.dataInventory(root) + SourceCompliance.dataStoreInventory(root) +
            SourceCompliance.schemaDocs(root) + SourceCompliance.docDuplication(root) +
            DependencyVerification.problems(root)
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString(
                    "\n  - ",
                    prefix = "Repository compliance (claude/main/privacy-legal.md, *Repository gates*):\n  - "
                )
            )
        }
    }
}
