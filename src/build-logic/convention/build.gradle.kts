plugins {
    `kotlin-dsl`
}

group = "com.businessdatamanager.buildlogic"

dependencies {
    // Shares DomainProperties constants and the handover keys; loaded separately from the settings plugin.
    implementation(project(":settings-plugin"))
    // compileOnly: at runtime these come from the root build's plugins block, so every project sees one copy.
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.detekt.gradle.plugin)
    compileOnly(libs.ktlint.gradle.plugin)
    compileOnly(libs.roborazzi.gradle.plugin)
    compileOnly(libs.room.gradle.plugin)
    compileOnly(libs.aboutlibraries.gradle.plugin)
    compileOnly(libs.cyclonedx.gradle.plugin)
}

gradlePlugin {
    plugins {
        fun conventionPlugin(id: String, className: String) = register(id) {
            this.id = id
            implementationClass = "com.businessdatamanager.buildlogic.$className"
        }
        conventionPlugin("bdm.android.application", "AndroidApplicationConventionPlugin")
        conventionPlugin("bdm.android.library", "AndroidLibraryConventionPlugin")
        conventionPlugin("bdm.android.baselineprofile", "AndroidBaselineProfileConventionPlugin")
        conventionPlugin("bdm.android.compose", "AndroidComposeConventionPlugin")
        conventionPlugin("bdm.android.hilt", "AndroidHiltConventionPlugin")
        conventionPlugin("bdm.android.room", "AndroidRoomConventionPlugin")
        conventionPlugin("bdm.android.screenshot", "AndroidScreenshotConventionPlugin")
        conventionPlugin("bdm.jvm.library", "JvmLibraryConventionPlugin")
        conventionPlugin("bdm.feature", "FeatureConventionPlugin")
        conventionPlugin("bdm.domain", "DomainConventionPlugin")
        conventionPlugin("bdm.domain-properties-source", "DomainPropertiesSourceConventionPlugin")
    }
}
