package com.businessdatamanager.buildlogic

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * The release contains the committed profiles of `app/src/release/generated/baselineProfiles/`; only
 * `:app:generateBaselineProfile` makes new ones, on a device (claude/main/robustness.md, *Baseline profiles*).
 */
internal fun Project.configureBaselineProfiles() {
    pluginManager.apply(libs.pluginId("androidx-baselineprofile"))
    extensions.configure<ApplicationAndroidComponentsExtension> {
        // Its own app ID: the generator deletes the app it has driven, which must never be the installed release.
        finalizeDsl { android ->
            android.buildTypes.matching { it.name in PROFILE_BUILD_TYPES }.configureEach {
                applicationIdSuffix = ".profile"
            }
        }
    }
    dependencies { add("baselineProfile", project(":baselineprofile")) }
}

/** Build types the plugin derives from `release`. */
private val PROFILE_BUILD_TYPES = setOf("nonMinifiedRelease", "benchmarkRelease")
