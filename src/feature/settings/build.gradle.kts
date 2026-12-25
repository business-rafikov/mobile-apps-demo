plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // The settings themselves (claude/features/settings.md).
    implementation(project(":core:settings"))
    // The keys, the saved password and the encryption of stored data (claude/features/storage-encryption.md).
    implementation(project(":core:crypto"))
    implementation(project(":core:data"))
    implementation(project(":core:diagnostics"))
    // Whether a long operation runs (claude/features/progress-feedback.md).
    implementation(project(":core:export"))
    // The default email subject, shown until the user enters one (claude/features/sharing.md).
    implementation(project(":core:share"))
    // Reads the licence data the build generates (claude/main/architecture.md, *Open-source licenses screen*).
    implementation(libs.aboutlibraries.core)
}
