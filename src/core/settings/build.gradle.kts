plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.hilt)
}

dependencies {
    // The settings a domain declares (claude/features/settings.md, *Domain settings*).
    api(project(":core:model"))
    implementation(libs.androidx.datastore.preferences)
    // Implements EncryptionConsent with "Allow encryption" (claude/features/storage-encryption.md).
    implementation(project(":core:crypto"))
}
