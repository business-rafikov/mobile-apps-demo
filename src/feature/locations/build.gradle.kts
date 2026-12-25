plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // The list's Export button (claude/features/export.md, *Columns of the common sections*).
    implementation(project(":core:export"))
    // The form with photos, drafts and related records, shared with the tasks (claude/features/locations.md).
    implementation(project(":core:forms"))
}
