plugins {
    alias(libs.plugins.bdm.android.library)
    alias(libs.plugins.bdm.android.compose)
    alias(libs.plugins.bdm.android.hilt)
}

dependencies {
    // Photo and audio services in common.db (claude/data/common-db.md, `photos`, `audio`).
    api(project(":core:data"))
    implementation(project(":core:diagnostics"))
    // Labelled groups, busy indicators and form inputs of scanned codes (claude/features/capture.md).
    implementation(project(":core:ui"))
    // On-device QR and barcode decoding from pictures; no camera permission, nothing leaves the device
    // (claude/features/scanned-codes.md).
    implementation(libs.zxing.core)

    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
}
