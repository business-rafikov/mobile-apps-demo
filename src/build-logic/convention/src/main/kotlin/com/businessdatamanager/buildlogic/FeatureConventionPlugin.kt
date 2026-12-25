package com.businessdatamanager.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * `:feature:*` modules. Features depend on the `DomainConfig` contract, never on a domain module
 * (claude/main/architecture.md).
 */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class FeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("bdm.android.library")
        pluginManager.apply("bdm.android.compose")
        pluginManager.apply("bdm.android.hilt")
        pluginManager.apply("bdm.android.screenshot")
        // Type-safe navigation routes are @Serializable objects (claude/main/architecture.md, *Navigation*).
        pluginManager.apply(libs.pluginId("kotlin-serialization"))

        dependencies {
            add("implementation", project(":core:model"))
            add("implementation", project(":core:ui"))
            add("implementation", project(L10N_MODULE))
            add("implementation", libs.library("androidx-navigation-compose"))
            // hiltViewModel() in navigation destinations (claude/main/architecture.md, *Navigation*).
            add("implementation", libs.library("androidx-hilt-navigation-compose"))
            // Shared fakes and the screenshot helper (claude/dev/testing.md, *Shared test support*).
            add("testImplementation", project(":core:testing"))
        }
    }
}
