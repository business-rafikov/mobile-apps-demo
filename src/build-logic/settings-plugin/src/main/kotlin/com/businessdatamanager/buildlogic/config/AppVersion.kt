package com.businessdatamanager.buildlogic.config

/**
 * versionName / versionCode computed from `version.properties` and the domain properties.
 * Rules: claude/main/release.md → "Version numbers".
 */
data class AppVersion(val name: String, val code: Int) {
    companion object {
        const val FILE = "version.properties"

        private const val KEY_MAJOR = "commonMajor"
        private const val KEY_MINOR = "commonMinor"
        private const val KEY_PATCH = "commonPatch"

        private const val MAX_MINOR = 99
        private const val MAX_PATCH = 99
        private const val MAJOR_FACTOR = 10_000_000L
        private const val MINOR_FACTOR = 100_000L
        private const val PATCH_FACTOR = 1_000L

        /** Google Play's maximum versionCode. */
        const val MAX_VERSION_CODE = 2_100_000_000L

        /** @throws DomainPropertiesException if a component is missing or a limit is exceeded. */
        fun compute(versionPropertiesText: String, domainId: String, domainRevision: Int): AppVersion {
            val properties = DomainProperties.parseProperties(versionPropertiesText)
            val errors = mutableListOf<String>()

            (properties.keys - setOf(KEY_MAJOR, KEY_MINOR, KEY_PATCH)).sorted().forEach {
                errors += "Unknown key '$it' in $FILE"
            }
            fun component(key: String, max: Int): Int {
                val value = properties[key]?.toIntOrNull()
                if (value == null || value !in 0..max) {
                    errors += "'$key' in $FILE must be an integer 0–$max, was '${properties[key]}'"
                }
                return value ?: 0
            }
            val major = component(KEY_MAJOR, Int.MAX_VALUE)
            val minor = component(KEY_MINOR, MAX_MINOR)
            val patch = component(KEY_PATCH, MAX_PATCH)
            if (domainRevision !in 0..DomainProperties.MAX_DOMAIN_REVISION) {
                errors += "domainRevision must be 0–${DomainProperties.MAX_DOMAIN_REVISION}, was $domainRevision"
            }
            if (errors.isNotEmpty()) throw DomainPropertiesException(errors)

            val code = major * MAJOR_FACTOR + minor * MINOR_FACTOR + patch * PATCH_FACTOR + domainRevision
            if (code !in 1..MAX_VERSION_CODE) {
                throw DomainPropertiesException(listOf("versionCode $code is outside 1–$MAX_VERSION_CODE"))
            }
            return AppVersion(name = "$major.$minor.$patch-$domainId.$domainRevision", code = code.toInt())
        }
    }
}
