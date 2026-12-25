plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.hilt)
    alias(libs.plugins.bdm.android.room)
}

dependencies {
    // RecordId, policies and RecordStore in the service API (claude/main/architecture.md, *Domain contracts*).
    api(project(":core:model"))
    // Keys for SQLCipher and file encryption; KeyState in the recovery API.
    api(project(":core:crypto"))
    implementation(project(":core:diagnostics"))
    // Encrypted databases (claude/features/storage-encryption.md, claude/main/approvals.md, *Dependencies*).
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)
    // StorageEncryptionState: whether the files on disk are encrypted.
    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.room.testing)
}
