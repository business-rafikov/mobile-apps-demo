plugins {
    alias(libs.plugins.bdm.feature)
}

dependencies {
    // Photos, audio clips and reading codes of the record being captured (claude/features/capture.md).
    implementation(project(":core:media"))
    // Shared form parts: staged photo and clip changes, pickers, drafts and related-record choices.
    implementation(project(":core:forms"))
    // App currency, recent phone countries and diacritic-insensitive search (claude/features/settings.md).
    implementation(project(":core:settings"))
    // Drafts in common.db (claude/features/capture.md, *Drafts*).
    implementation(project(":core:data"))
    // Failed saves and draft writes are recorded as codes only (claude/main/robustness.md).
    implementation(project(":core:diagnostics"))
}
