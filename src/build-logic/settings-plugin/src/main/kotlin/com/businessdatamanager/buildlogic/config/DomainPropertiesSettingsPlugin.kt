package com.businessdatamanager.buildlogic.config

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.initialization.Settings
import org.gradle.api.invocation.Gradle
import org.gradle.kotlin.dsl.extra

/**
 * Loads, merges and validates the domain properties, includes the active domain module and hands the result
 * to the project convention plugins via [Handover].
 *
 * Files are read through `providers.fileContents`, so the configuration cache is invalidated when they change.
 */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class DomainPropertiesSettingsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val templateText = settings.readRootFile(DomainProperties.TEMPLATE_FILE)
            ?: throw GradleException("${DomainProperties.TEMPLATE_FILE} is missing from the Gradle root")
        val defaultsText = settings.readRootFile(DomainProperties.DEFAULTS_FILE)
            ?: throw GradleException(
                "${DomainProperties.DEFAULTS_FILE} is missing from the Gradle root. It is local and never " +
                    "committed: copy ${DomainProperties.TEMPLATE_FILE} to it and fill in your values " +
                    "(claude/dev/local-environment.md)",
            )
        val versionText = settings.readRootFile(AppVersion.FILE)
            ?: throw GradleException("${AppVersion.FILE} is missing from the Gradle root")

        val (config, version) = try {
            val mismatches = DomainProperties.checkDefaultsMatchTemplate(templateText, defaultsText)
            if (mismatches.isNotEmpty()) throw DomainPropertiesException(mismatches)
            val catalog = settings.readRootFile(TargetLanguages.CATALOG_FILE)
                ?: throw GradleException("${TargetLanguages.CATALOG_FILE} is missing from the Gradle root")
            val config = DomainProperties.parse(
                defaultsText,
                settings.readRootFile(DomainProperties.OVERRIDES_FILE),
                TargetLanguages.parse(catalog),
            )
            config to AppVersion.compute(versionText, config.domainId, config.domainRevision)
        } catch (e: DomainPropertiesException) {
            throw GradleException(e.message.orEmpty(), e)
        }

        val domainDir = settings.rootDir.resolve(config.domainModule.removePrefix(":").replace(':', '/'))
        if (!domainDir.resolve("build.gradle.kts").isFile) {
            throw GradleException(
                "${DomainProperties.KEY_DOMAIN_MODULE}=${config.domainModule}, but ${domainDir.relativeTo(settings.rootDir)}" +
                    "/build.gradle.kts does not exist",
            )
        }
        settings.include(config.domainModule)

        // Only JDK types cross this boundary: project plugins live in a different classloader.
        settings.gradle.extra.apply {
            set(Handover.VALUES, config.values)
            set(Handover.RELEASE_BLOCKERS, config.releaseBlockers() + config.samplePublisherDetails(templateText))
            set(Handover.VERSION_NAME, version.name)
            set(Handover.VERSION_CODE, version.code)
        }
    }

    private fun Settings.readRootFile(name: String): String? =
        providers.fileContents(layout.rootDirectory.file(name)).asBytes.orNull?.toString(Charsets.UTF_8)

    /** Keys in `gradle.extra` read by the project convention plugins. */
    object Handover {
        const val VALUES = "bdm.domain.values"
        const val RELEASE_BLOCKERS = "bdm.domain.releaseBlockers"
        const val VERSION_NAME = "bdm.version.name"
        const val VERSION_CODE = "bdm.version.code"

        /** `supportedLanguages` of this build, for tasks registered in the root build script. */
        fun supportedLanguages(gradle: Gradle): List<String> {
            @Suppress("UNCHECKED_CAST")
            val values = gradle.extra[VALUES] as Map<String, String>
            return values.getValue(DomainProperties.KEY_SUPPORTED_LANGUAGES).split(',').map(String::trim)
        }
    }
}
