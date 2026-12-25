package com.businessdatamanager.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("android-library"))
        configureQuality()

        extensions.configure<LibraryExtension> {
            configureAndroidCommon(this)
            namespace = derivedNamespace
            // Screenshot tests of the features in en-XA (claude/dev/testing.md); :app generates its own.
            buildTypes.getByName("debug") { isPseudoLocalesEnabled = true }
        }

        dependencies {
            // Common strings live only in :core:l10n (claude/main/localization.md §4.1); domains keep their own.
            if (path.startsWith(":core:") && path != L10N_MODULE) add("implementation", project(L10N_MODULE))
            add("testImplementation", libs.library("junit"))
            add("androidTestImplementation", libs.library("androidx-junit"))
        }
    }
}
