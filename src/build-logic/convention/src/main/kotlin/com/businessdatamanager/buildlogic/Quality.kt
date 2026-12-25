package com.businessdatamanager.buildlogic

import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/** ktlint, detekt and Kover for every module (CLAUDE.md §4 quick check, coverage report). */
internal fun Project.configureQuality() {
    pluginManager.apply(libs.pluginId("ktlint"))
    pluginManager.apply(libs.pluginId("detekt"))
    pluginManager.apply(libs.pluginId("kover"))

    extensions.configure<KtlintExtension> {
        version.set(libs.version("ktlint"))
        filter {
            exclude { it.file.path.contains("${java.io.File.separator}build${java.io.File.separator}") }
        }
    }

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig.set(true)
        config.setFrom(rootDir.resolve("config/detekt/detekt.yml"))
        // Explicit sources: with AGP's built-in Kotlin, detekt's plugin-based source detection does not apply.
        source.setFrom(
            listOf("main", "test", "androidTest", "debug", "release")
                .flatMap { listOf("src/$it/kotlin", "src/$it/java") },
        )
    }
    tasks.withType<Detekt>().configureEach {
        jvmTarget.set(this@configureQuality.jvmTarget.toString())
    }
}
