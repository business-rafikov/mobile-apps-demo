plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.compose)
    alias(libs.plugins.bdm.android.hilt)
    alias(libs.plugins.bdm.android.screenshot)
}

dependencies {
    api(project(":core:model"))
    // Photos, clips, drafts and related records of the row a form edits (claude/data/common-db.md).
    api(project(":core:data"))
    // The photo and audio sections with their pickers, recorder and player (claude/features/capture.md).
    api(project(":core:media"))
    // Generated form fields, selection lists and section frames (claude/main/ui.md).
    api(project(":core:ui"))
    // App currency, recent phone countries and diacritic-insensitive search (claude/features/settings.md).
    api(project(":core:settings"))
    // Failed saves, deletes and draft writes are recorded as codes only (claude/main/robustness.md).
    api(project(":core:diagnostics"))
    implementation(project(":core:l10n"))
    // The contact created from a selection list comes back as a navigation result (claude/features/capture.md).
    implementation(libs.androidx.navigation.compose)
    // The list of items to choose from pages through the record store (claude/main/robustness.md, *Performance*).
    api(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)

    testImplementation(project(":core:testing"))
}
