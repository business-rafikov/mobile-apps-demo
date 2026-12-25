plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // Terms acceptance in system.db and encrypting the still empty storage (claude/data/system-db.md,
    // claude/features/storage-encryption.md).
    implementation(project(":core:data"))
    // "Allow encryption" and "Encrypt stored data" (claude/features/settings.md).
    implementation(project(":core:settings"))
    // A failed key generation is recorded as a code only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))
}
