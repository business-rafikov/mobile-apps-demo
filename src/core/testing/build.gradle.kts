plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.compose)
}

// Test support shared by the unit tests of several modules; only ever a test dependency, so no app contains it
// (claude/dev/testing.md, *Shared test support*).
dependencies {
    // The contracts the fakes implement.
    api(project(":core:diagnostics"))
    api(project(":core:export"))
    api(project(":core:forms"))
    api(project(":core:media"))
    api(project(":core:settings"))
    // The theme every screenshot is captured in.
    api(project(":core:ui"))
    implementation(libs.junit)
    implementation(libs.robolectric)
    implementation(libs.roborazzi)
    implementation(libs.roborazzi.compose)
    // The versions the screenshot tests use, instead of the older ones Roborazzi brings
    // (`AndroidScreenshotConventionPlugin`).
    implementation(libs.androidx.compose.ui.test.junit4)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.junit)
    implementation(libs.androidx.espresso.core)
}
