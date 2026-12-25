plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.hilt)
}

dependencies {
    // Keystore-wrapped keysets; api: KeyManager hands out Tink primitives (claude/main/approvals.md, *Dependencies*,
    // claude/features/storage-encryption.md).
    api(libs.tink.android)
    // The password vault's encrypted entries.
    implementation(libs.androidx.datastore.preferences)
    // Key problems are recorded as codes only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))
}
