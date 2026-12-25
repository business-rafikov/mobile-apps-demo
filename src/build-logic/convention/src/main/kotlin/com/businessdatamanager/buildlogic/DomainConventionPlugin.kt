package com.businessdatamanager.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * `:domain:*` modules. A domain provides a Hilt-bound `DomainConfig` and owns its models, database, migrations and
 * calculations; `:app` depends on the active one via `domainModule` (claude/main/branches.md), so switching domains
 * needs no edits in master-owned build files.
 */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class DomainConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("bdm.android.library")
        pluginManager.apply("bdm.android.hilt")

        // Lint flags domain resources without the prefix, so they never collide with common ones
        // (claude/main/localization.md §4).
        extensions.configure<LibraryExtension> { resourcePrefix = "domain_" }

        dependencies {
            add("api", project(":core:model"))
        }
    }
}
