plugins {
    alias(libs.plugins.bdm.domain.properties.source)
}

dependencies {
    // Flow and suspend functions in the domain contracts (claude/main/architecture.md, *Domain contracts*). Exposed to
    // every module using the contracts.
    api(libs.kotlinx.coroutines.core)
    // Encodes and checks the stored JSON of QR fields (claude/features/scanned-codes.md, *QR*).
    implementation(libs.kotlinx.serialization.json)
}
