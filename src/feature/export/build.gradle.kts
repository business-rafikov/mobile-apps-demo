plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // The export runner, its state and the words of an export (claude/features/export.md).
    implementation(project(":core:export"))
    // Export defaults and the privacy notice (claude/features/settings.md, *Export*).
    implementation(project(":core:settings"))
    // The remembered export password (claude/features/storage-encryption.md).
    implementation(project(":core:crypto"))
    // The report of "Send diagnostics" (claude/main/robustness.md, *Local diagnostics log*).
    implementation(project(":core:diagnostics"))
}
