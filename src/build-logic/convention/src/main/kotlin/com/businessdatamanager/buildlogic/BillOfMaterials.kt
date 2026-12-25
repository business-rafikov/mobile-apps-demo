package com.businessdatamanager.buildlogic

import org.cyclonedx.gradle.CyclonedxDirectTask
import org.cyclonedx.model.Component
import org.gradle.api.Project
import org.gradle.kotlin.dsl.named

/**
 * The CycloneDX bill of materials of a release (claude/main/architecture.md, *Licence enforcement*): every library on the
 * release runtime classpath with its version, licence and hashes, written next to every release artifact.
 */
internal fun Project.configureBillOfMaterials(appVersion: String, releaseArtifactTasks: Set<String>) {
    pluginManager.apply(libs.pluginId("cyclonedx"))
    val billOfMaterials = tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
        includeConfigs.set(listOf("releaseRuntimeClasspath"))
        projectType.set(Component.Type.APPLICATION)
        componentVersion.set(appVersion)
        includeBuildEnvironment.set(false)
        // An incomplete list must never pass for the list of a release.
        failOnUnresolvedDependencies.set(true)
        jsonOutput.set(layout.buildDirectory.file("outputs/sbom/release/bom.json"))
        xmlOutput.unsetConvention()
        xmlOutput.set(null as java.io.File?)
    }
    tasks.named { it in releaseArtifactTasks }.configureEach { dependsOn(billOfMaterials) }
}
