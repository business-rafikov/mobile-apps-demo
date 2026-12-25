package com.businessdatamanager.buildlogic.compliance

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Runs [TermCompliance] over the Gradle root; part of the quick check (CLAUDE.md §4). */
@DisableCachingByDefault(because = "Fast check without outputs")
abstract class CheckTermsTask : DefaultTask() {
    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    /** `supportedLanguages` of this build; each needs an entry in [TermCompliance.LANGUAGES]. */
    @get:Input
    abstract val languages: ListProperty<String>

    @TaskAction
    fun check() {
        val problems = TermCompliance.check(rootDirectory.get().asFile, languages.get())
        if (problems.isNotEmpty()) {
            throw GradleException(problems.joinToString("\n  - ", prefix = "Forbidden terms:\n  - "))
        }
    }
}
