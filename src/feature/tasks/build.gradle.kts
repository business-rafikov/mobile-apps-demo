plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // The list's Export button (claude/features/export.md, *Columns of the common sections*).
    implementation(project(":core:export"))
    // The form with photos, clips, drafts and related records, shared with the locations (claude/features/tasks.md).
    implementation(project(":core:forms"))
}
