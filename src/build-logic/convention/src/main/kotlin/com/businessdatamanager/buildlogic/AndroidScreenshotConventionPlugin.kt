package com.businessdatamanager.buildlogic

import com.android.build.api.dsl.CommonExtension
import io.github.takahirom.roborazzi.RoborazziExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType

/** Roborazzi screenshot tests on Robolectric (claude/dev/testing.md). Apply after `bdm.android.compose`. */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class AndroidScreenshotConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("roborazzi"))
        extensions.getByType<CommonExtension>().testOptions.unitTests.isIncludeAndroidResources = true

        // Golden images are committed, so they must live outside build/.
        extensions.configure<RoborazziExtension> {
            outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
        }

        tasks.withType<Test>().configureEach {
            // Screens show local times, so the golden images must not depend on the computer's time zone.
            systemProperty("user.timezone", SCREENSHOT_TIME_ZONE)
            // Robolectric patches FileDescriptor internals, which recent JDKs no longer export by default.
            jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
        }

        dependencies {
            add("testImplementation", libs.library("robolectric"))
            add("testImplementation", libs.library("roborazzi"))
            add("testImplementation", libs.library("roborazzi-compose"))
            add("testImplementation", libs.library("roborazzi-junit-rule"))
            add("testImplementation", libs.library("androidx-compose-ui-test-junit4"))
            add("testImplementation", libs.library("androidx-junit"))
            // Upgrades the transitive Espresso of compose ui-test, which calls APIs removed in recent SDKs.
            add("testImplementation", libs.library("androidx-espresso-core"))
            add("debugImplementation", libs.library("androidx-compose-ui-test-manifest"))
        }
    }
}

/** UTC+6 (the sign of `Etc` zones is inverted), the zone in which the golden images are recorded. */
private const val SCREENSHOT_TIME_ZONE = "Etc/GMT-6"
