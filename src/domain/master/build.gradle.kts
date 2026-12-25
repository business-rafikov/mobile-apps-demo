// Master domain (master only). Domain branches never modify this module (claude/main/branches.md).
plugins {
    alias(libs.plugins.bdm.domain)
    // domain.db with its `items` table (claude/domain/domain-db.md).
    alias(libs.plugins.bdm.android.room)
}

dependencies {
    // DatabaseOpener (plain or SQLCipher, claude/features/storage-encryption.md) and DomainDatabaseHandle.
    implementation(project(":core:data"))
    // The app currency of exported money values (claude/features/settings.md, *Currency*).
    implementation(project(":core:settings"))

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.room.testing)
}
