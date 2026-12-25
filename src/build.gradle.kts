import com.businessdatamanager.buildlogic.compliance.CheckSourceComplianceTask
import com.businessdatamanager.buildlogic.compliance.CheckTermsTask
import com.businessdatamanager.buildlogic.config.DomainPropertiesSettingsPlugin
import com.businessdatamanager.buildlogic.decimals.CheckDecimalSafetyTask
import com.businessdatamanager.buildlogic.strings.CheckStringResourcesTask

// Top-level build file. Module configuration lives in build-logic/ convention plugins.
// Plugins are declared here (apply false) so every module shares one classloader copy of them.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.androidx.baselineprofile) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.aboutlibraries.android) apply false
    alias(libs.plugins.cyclonedx) apply false
    alias(libs.plugins.kover)
}

// Root Kover reports (`koverHtmlReport`) aggregate every module.
dependencies {
    subprojects.filter { it.buildFile.exists() }.forEach { kover(project(it.path)) }
}

// String-file layout rules (claude/main/localization.md §4.4).
val checkStringResources = tasks.register<CheckStringResourcesTask>("checkStringResources") {
    group = "verification"
    description = "Checks where string resources live, their file names, key prefixes and placeholders."
    rootDirectory.set(layout.projectDirectory)
}

// Exact decimals: no floating point where money or exact quantities live (claude/features/calculations.md).
val checkDecimalSafety = tasks.register<CheckDecimalSafetyTask>("checkDecimalSafety") {
    group = "verification"
    description = "Checks that money and exact-quantity modules use no Double, Float or floating-point literals."
    rootDirectory.set(layout.projectDirectory)
}

// Third-party terms: "QR" only (claude/main/architecture.md, *Third-party names and logos*).
val checkTerms = tasks.register<CheckTermsTask>("checkTerms") {
    group = "verification"
    description = "Checks that forbidden third-party terms appear only where the rules allow them."
    rootDirectory.set(layout.projectDirectory)
    languages.set(DomainPropertiesSettingsPlugin.Handover.supportedLanguages(gradle))
}

// Publisher details, secrets, logging, wrapper jar and data inventory (claude/main/privacy-legal.md, *Repository gates*).
val checkSourceCompliance = tasks.register<CheckSourceComplianceTask>("checkSourceCompliance") {
    group = "verification"
    description = "Checks committable files for publisher details, secrets and logging, the wrapper jar and the data inventory."
    rootDirectory.set(layout.projectDirectory)
}

// Lets the quick check (`./gradlew ... testDebugUnitTest`) also run the unit tests outside the Android
// modules (build-logic and the pure Kotlin modules, which have no `testDebugUnitTest` of their own) and every gate.
tasks.register("testDebugUnitTest") {
    group = "verification"
    description = "Runs the build-logic and :core:model unit tests and the string, exact-decimal, term, " +
        "repository, release compliance and licence checks."
    dependsOn(gradle.includedBuild("build-logic").task(":settings-plugin:test"))
    dependsOn(":core:model:test")
    dependsOn(checkStringResources)
    dependsOn(checkDecimalSafety)
    dependsOn(checkTerms)
    dependsOn(checkSourceCompliance)
    dependsOn(":app:checkReleaseCompliance")
    // Licence gate (claude/main/architecture.md, *Licence enforcement*).
    dependsOn(":app:prepareLibraryDefinitionsRelease")
}
