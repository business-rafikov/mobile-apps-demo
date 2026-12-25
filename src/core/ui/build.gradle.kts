plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.compose)
    alias(libs.plugins.bdm.android.screenshot)
    // Form inputs are encoded as JSON for SavedStateHandle and drafts (claude/features/capture.md, *Drafts*).
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":core:model"))
    // Per-app language (claude/main/localization.md §3).
    implementation(libs.androidx.appcompat)
    // Device authentication (claude/features/storage-encryption.md, *App lock*).
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.activity.compose)
    // PhoneNumbers implementation and the phone input control (claude/main/field-types.md, *Normalized phone numbers*).
    implementation(libs.libphonenumber.android)
    implementation(libs.kotlinx.serialization.json)
}
