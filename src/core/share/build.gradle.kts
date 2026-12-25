plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.hilt)
}

dependencies {
    // The sharing log and its targets (claude/data/system-db.md).
    api(project(":core:data"))
    // The email texts in the export language.
    implementation(project(":core:l10n"))
    // A failed save is recorded as a code only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))
    // FileProvider and receivers that are not exported.
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.robolectric)
}
