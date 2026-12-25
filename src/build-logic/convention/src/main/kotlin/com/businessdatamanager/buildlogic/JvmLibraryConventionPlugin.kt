package com.businessdatamanager.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/** Pure Kotlin module without Android dependencies (`:core:model`). */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("kotlin-jvm"))
        // Lets :app's lint (checkDependencies) analyse these sources too.
        pluginManager.apply("com.android.lint")
        configureQuality()

        // Same bytecode level as the Android modules that consume these libraries.
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = jvmTarget
            targetCompatibility = jvmTarget
        }
        extensions.configure<KotlinJvmProjectExtension> {
            compilerOptions.jvmTarget.set(JvmTarget.fromTarget(jvmTarget.toString()))
        }

        dependencies {
            add("testImplementation", libs.library("junit"))
        }
    }
}
