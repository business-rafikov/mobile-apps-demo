package com.businessdatamanager.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.withType

internal fun Project.configureAndroidCommon(android: CommonExtension) {
    android.compileSdk = libs.version("compileSdk").toInt()
    android.defaultConfig.minSdk = libs.version("minSdk").toInt()
    android.defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // Built-in Kotlin derives its jvmTarget from targetCompatibility.
    android.compileOptions.sourceCompatibility = jvmTarget
    android.compileOptions.targetCompatibility = jvmTarget
    android.lint.apply {
        abortOnError = true
        // claude/main/localization.md §4: hardcoded text, missing translations and plurals are errors.
        error += setOf("HardcodedText", "MissingTranslation", "MissingQuantity")
    }
    // Android unit-test tasks count merged test resources as "test sources", so a module without tests yet
    // would fail Gradle's no-tests check.
    tasks.withType<Test>().configureEach { failOnNoDiscoveredTests.set(false) }
}
