package com.businessdatamanager.buildlogic

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.businessdatamanager.buildlogic.compliance.SqlCipherEdition
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register
import org.gradle.work.DisableCachingByDefault

/**
 * SQLCipher edition gate of `:app` (claude/main/privacy-legal.md, *SQLCipher edition gate*): checks the runtime
 * classpath of every variant.
 */
internal fun Project.registerSqlCipherGate(): TaskProvider<CheckSqlCipherEditionTask> {
    val gate = tasks.register<CheckSqlCipherEditionTask>("checkSqlCipherEdition")
    extensions.configure<ApplicationAndroidComponentsExtension> {
        onVariants { variant ->
            val classpath = variant.runtimeConfiguration
            gate.configure {
                modules.addAll(classpath.incoming.resolutionResult.rootComponent.map(::externalModules))
                files.from(otherFiles(classpath))
            }
        }
    }
    return gate
}

/** Everything on the classpath that is neither one of our modules nor the approved artifact. */
private fun otherFiles(classpath: Configuration): FileCollection = classpath.incoming.artifactView {
    componentFilter { id -> id !is ProjectComponentIdentifier && !id.isApproved }
}.files

private val ComponentIdentifier.isApproved: Boolean
    get() = this is ModuleComponentIdentifier && "$group:$module" == SqlCipherEdition.APPROVED

@DisableCachingByDefault(because = "Fast check without outputs")
abstract class CheckSqlCipherEditionTask : DefaultTask() {
    @get:Input
    abstract val modules: ListProperty<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val files: ConfigurableFileCollection

    @TaskAction
    fun check() {
        val problems = SqlCipherEdition.checkModules(modules.get()) + SqlCipherEdition.checkFiles(files.files)
        if (problems.isNotEmpty()) {
            throw GradleException(problems.joinToString("\n  - ", prefix = "SQLCipher edition:\n  - "))
        }
    }
}
