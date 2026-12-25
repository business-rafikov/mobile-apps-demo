package com.businessdatamanager.core.diagnostics

/**
 * Device and app facts recorded with every entry. Adding a field requires updating the allow-list in
 * claude/main/robustness.md and the privacy policy.
 */
data class DiagnosticsEnvironment(
    val versionName: String,
    val versionCode: Long,
    val domainId: String,
    val apiLevel: Int,
    val manufacturer: String,
    val model: String,
    val languageTag: String,
    val regionCode: String,
    val storageEncrypted: Boolean
)

/** Supplied by `:app`, which knows the version, the current locale and the storage-encryption state. */
fun interface DiagnosticsEnvironmentProvider {
    fun current(): DiagnosticsEnvironment
}
