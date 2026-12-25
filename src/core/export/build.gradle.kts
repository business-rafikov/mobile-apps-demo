plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.hilt)
}

dependencies {
    // ExportSource and its columns, rows and cells (claude/features/export.md, *Module boundary*).
    api(project(":core:model"))
    // The photo and audio services: the only stored data an export reads itself.
    api(project(":core:data"))
    // The words of an export in the export language (claude/main/localization.md §7).
    implementation(project(":core:l10n"))
    // The folder of the finished files and their hand-over to other apps (claude/features/sharing.md).
    api(project(":core:share"))
    // Failed exports are recorded as codes only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))
    // AES-256 ZIP (claude/main/approvals.md, *Dependencies*).
    implementation(libs.zip4j)

    testImplementation(libs.robolectric)
}
