package com.businessdatamanager.buildlogic

import com.android.build.api.dsl.TestExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * The generator of the baseline profiles (claude/main/robustness.md, *Baseline profiles*): a test app of its own that
 * drives the app on a device. Nothing of it is in the app.
 */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class AndroidBaselineProfileConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("android-test"))
        pluginManager.apply(libs.pluginId("androidx-baselineprofile"))
        configureQuality()

        extensions.configure<TestExtension> {
            configureAndroidCommon(this)
            namespace = derivedNamespace
            // Profiles are collected without root only since Android 13.
            defaultConfig.minSdk = PROFILE_MIN_SDK
            defaultConfig.targetSdk = libs.version("targetSdk").toInt()
            targetProjectPath = APP_MODULE
        }

        dependencies {
            add("implementation", project(L10N_MODULE))
            add("implementation", libs.library("androidx-junit"))
            add("implementation", libs.library("androidx-benchmark-macro-junit4"))
            add("implementation", libs.library("androidx-uiautomator"))
        }
    }

    private companion object {
        const val APP_MODULE = ":app"
        const val PROFILE_MIN_SDK = 33
    }
}
