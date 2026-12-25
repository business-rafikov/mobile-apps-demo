plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // The list's Export button (claude/features/export.md, *Columns of the common sections*).
    implementation(project(":core:export"))
    // Categories and their item links in common.db (claude/data/common-db.md, `categories`).
    implementation(project(":core:data"))
    // Diacritic-insensitive search of the name filter (claude/features/settings.md).
    implementation(project(":core:settings"))
    // Failed saves and deletes are recorded as codes only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))
}
