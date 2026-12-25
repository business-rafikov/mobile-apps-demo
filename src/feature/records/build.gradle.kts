plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // Record lists page through the record store with Paging 3 (claude/main/robustness.md, *Performance*).
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    // Loads the records page by page; shared with the lists that choose related items.
    implementation(project(":core:forms"))
    // App currency of money values (claude/features/settings.md).
    implementation(project(":core:settings"))
    // Deleting several items with their photos, clips, links and drafts (claude/features/records.md, *Delete*).
    implementation(project(":core:data"))
    // Hands the listed or selected items to the export screen (claude/features/export.md).
    implementation(project(":core:export"))
    // Failed deletes are recorded as codes only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))

    testImplementation(libs.androidx.paging.testing)
}
