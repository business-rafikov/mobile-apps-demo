package com.businessdatamanager.buildlogic

import androidx.room.gradle.RoomExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Room for `common.db` (`:core:data`) and `domain.db` (`:domain:*`): KSP, the Room Gradle plugin and schema export to
 * `<module>/schemas/` (claude/main/branches.md, *Databases across branches*). Apply after `bdm.android.library`.
 */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class AndroidRoomConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("ksp"))
        pluginManager.apply(libs.pluginId("room"))

        // Committed for every released version; MigrationTestHelper reads them (claude/dev/testing.md).
        extensions.configure<RoomExtension> { schemaDirectory("$projectDir/schemas") }

        dependencies {
            add("implementation", libs.library("androidx-room-runtime"))
            add("implementation", libs.library("androidx-room-ktx"))
            add("ksp", libs.library("androidx-room-compiler"))
            add("androidTestImplementation", libs.library("androidx-room-testing"))
        }
    }
}
