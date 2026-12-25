package com.businessdatamanager.buildlogic

import com.businessdatamanager.buildlogic.config.DomainProperties
import com.businessdatamanager.buildlogic.config.DomainPropertiesSettingsPlugin.Handover
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.kotlin.dsl.extra

/** Merged domain properties as published by the `bdm.domain-properties` settings plugin. */
internal class DomainBuildProperties(
    val values: Map<String, String>,
    val releaseBlockers: List<String>,
    val versionName: String,
    val versionCode: Int,
) {
    val applicationId: String get() = values.getValue(DomainProperties.KEY_APPLICATION_ID)
    val domainModule: String get() = values.getValue(DomainProperties.KEY_DOMAIN_MODULE)
    val supportedLanguages: List<String>
        get() = values.getValue(DomainProperties.KEY_SUPPORTED_LANGUAGES).split(',').map(String::trim)

    /** Values exposed to app code as the generated `DomainProperties` object. */
    val appValues: Map<String, String> get() = values - DomainProperties.BUILD_ONLY_KEYS
}

internal val Project.domainProperties: DomainBuildProperties
    get() {
        val extra = gradle.extra
        if (!extra.has(Handover.VALUES)) {
            throw GradleException("Apply the 'bdm.domain-properties' plugin in settings.gradle.kts")
        }
        @Suppress("UNCHECKED_CAST")
        return DomainBuildProperties(
            values = extra[Handover.VALUES] as Map<String, String>,
            releaseBlockers = extra[Handover.RELEASE_BLOCKERS] as List<String>,
            versionName = extra[Handover.VERSION_NAME] as String,
            versionCode = extra[Handover.VERSION_CODE] as Int,
        )
    }
