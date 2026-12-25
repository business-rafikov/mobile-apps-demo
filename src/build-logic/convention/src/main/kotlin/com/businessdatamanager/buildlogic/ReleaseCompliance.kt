package com.businessdatamanager.buildlogic

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.businessdatamanager.buildlogic.compliance.DependencyCompliance
import com.businessdatamanager.buildlogic.compliance.ManifestCompliance
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register
import org.gradle.work.DisableCachingByDefault

/**
 * Release compliance gates of `:app` (claude/main/privacy-legal.md, *Manifest gate* and *Banned SDKs*):
 * `checkReleaseManifestCompliance` checks the merged release manifest, `checkReleaseDependencyCompliance` the release
 * runtime classpath, and `checkSqlCipherEdition` ([registerSqlCipherGate]) every runtime classpath.
 * `checkReleaseCompliance` runs all of them; the quick check and every release artifact task depend on it.
 */
internal fun Project.configureReleaseCompliance(releaseArtifactTasks: Set<String>) {
    val manifest = tasks.register<CheckReleaseManifestTask>("checkReleaseManifestCompliance")
    extensions.configure<ApplicationAndroidComponentsExtension> {
        onVariants(selector().withBuildType("release")) { variant ->
            manifest.configure {
                mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
                applicationId.set(variant.applicationId)
            }
        }
    }
    val dependencies = tasks.register<CheckReleaseDependenciesTask>("checkReleaseDependencyCompliance") {
        modules.set(
            provider { configurations.getByName(RELEASE_RUNTIME_CLASSPATH) }
                .flatMap { it.incoming.resolutionResult.rootComponent }
                .map(::externalModules)
        )
    }
    val sqlCipher = registerSqlCipherGate()
    val compliance = tasks.register("checkReleaseCompliance") {
        group = "verification"
        description = "Checks the merged release manifest and the release dependencies against the approved lists."
        dependsOn(manifest, dependencies, sqlCipher)
    }
    tasks.named { it in releaseArtifactTasks }.configureEach { dependsOn(compliance) }
}

private const val RELEASE_RUNTIME_CLASSPATH = "releaseRuntimeClasspath"

/** `group:module` of every external module in the resolved graph. */
internal fun externalModules(root: ResolvedComponentResult): List<String> {
    val seen = mutableSetOf<ResolvedComponentResult>()
    val queue = ArrayDeque(listOf(root))
    val modules = sortedSetOf<String>()
    while (queue.isNotEmpty()) {
        val component = queue.removeFirst()
        if (!seen.add(component)) continue
        (component.id as? ModuleComponentIdentifier)?.let { modules += "${it.group}:${it.module}" }
        component.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { queue += it.selected }
    }
    return modules.toList()
}

@DisableCachingByDefault(because = "Fast check without outputs")
abstract class CheckReleaseManifestTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:Input
    abstract val applicationId: Property<String>

    @TaskAction
    fun check() {
        val problems = ManifestCompliance.check(mergedManifest.get().asFile, applicationId.get())
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString(
                    "\n  - ",
                    prefix = "Merged release manifest (claude/main/privacy-legal.md, *Manifest gate*):\n  - "
                )
            )
        }
    }
}

@DisableCachingByDefault(because = "Fast check without outputs")
abstract class CheckReleaseDependenciesTask : DefaultTask() {
    @get:Input
    abstract val modules: ListProperty<String>

    @TaskAction
    fun check() {
        val problems = DependencyCompliance.check(modules.get())
        if (problems.isNotEmpty()) {
            throw GradleException(problems.joinToString("\n  - ", prefix = "Release dependencies:\n  - "))
        }
    }
}
