plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // The list's Export button (claude/features/export.md, *Columns of the common sections*).
    implementation(project(":core:export"))
    // Contacts, groups, memberships and drafts in common.db (claude/data/common-db.md).
    implementation(project(":core:data"))
    // Diacritic-insensitive search, recent phone countries (claude/features/settings.md).
    implementation(project(":core:settings"))
    // Failed saves and deletes are recorded as codes only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))
    // Phone countries and the autosave delay, shared with the Item form (claude/decisions/0005-shared-record-form-module.md).
    implementation(project(":core:forms"))
}
