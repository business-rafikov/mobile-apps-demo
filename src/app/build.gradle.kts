// applicationId, version, locale filters and the active domain module come from the domain properties
// via bdm.android.application (claude/main/branches.md). Do not set them here.
plugins {
    alias(libs.plugins.bdm.android.application)
    alias(libs.plugins.bdm.android.compose)
    alias(libs.plugins.bdm.android.hilt)
    alias(libs.plugins.bdm.android.screenshot)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":core:settings"))
    implementation(project(":core:diagnostics"))
    // common.db, attachment services and the encrypted-data recovery at start (claude/data/common-db.md).
    implementation(project(":core:data"))
    // Handing a contact created in the contact form to the form that asked for it.
    implementation(project(":core:forms"))
    implementation(project(":core:crypto"))
    // Cleaning the shared files (claude/features/sharing.md, *Temp-file cleanup*).
    implementation(project(":core:share"))
    implementation(project(":feature:home"))
    implementation(project(":feature:capture"))
    implementation(project(":feature:records"))
    implementation(project(":feature:categories"))
    implementation(project(":feature:contacts"))
    implementation(project(":feature:tasks"))
    implementation(project(":feature:locations"))
    implementation(project(":feature:export"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:onboarding"))

    implementation(libs.androidx.activity.compose)
    // Per-app language (claude/main/localization.md §3): AppCompatActivity and AppCompatDelegate.
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    // Google Play's review card (claude/features/app-review.md).
    implementation(libs.play.review)
    testImplementation(project(":core:testing"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    // The whole app with its real dependency graph (claude/dev/testing.md, *Whole-app tests*).
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
