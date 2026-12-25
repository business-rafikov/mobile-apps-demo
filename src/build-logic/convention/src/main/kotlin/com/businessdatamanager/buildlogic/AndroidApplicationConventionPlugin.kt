package com.businessdatamanager.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.businessdatamanager.buildlogic.config.TargetLanguages
import com.businessdatamanager.buildlogic.release.ReleaseTests
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.register

/**
 * The app module: identity and version from the domain properties, active domain module, locale filters,
 * branding layers, release optimisation and the release guard (claude/main/branches.md, claude/main/release.md,
 * claude/main/localization.md).
 */
@Suppress("unused") // Loaded by Gradle by name (`implementationClass`), which the IDE cannot follow.
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("android-application"))
        configureQuality()
        val domain = domainProperties

        extensions.configure<ApplicationExtension> {
            configureAndroidCommon(this)
            namespace = BASE_NAMESPACE
            defaultConfig {
                applicationId = domain.applicationId
                targetSdk = libs.version("targetSdk").toInt()
                versionCode = domain.versionCode
                versionName = domain.versionName
            }
            // localeFilters and generateLocaleConfig are @Incubating in AGP but have no stable replacement
            // (claude/main/localization.md); check them on every AGP upgrade.
            @Suppress("UnstableApiUsage")
            androidResources {
                localeFilters += domain.supportedLanguages.map(TargetLanguages::resourceQualifier)
                generateLocaleConfig = true
            }
            // The in-app language picker needs every shipped language on the device; Play's language splits would
            // install only the device languages (claude/main/localization.md §3).
            bundle.language.enableSplit = false
            buildFeatures.buildConfig = true
            buildTypes {
                getByName("debug") {
                    applicationIdSuffix = ".debug"
                    isPseudoLocalesEnabled = true
                }
                getByName("release") {
                    optimization { enable = true }
                }
            }
            lint.checkDependencies = true
        }

        dependencies {
            add("implementation", project(domain.domainModule))
            add("implementation", project(L10N_MODULE))
        }

        configureBaselineProfiles()
        configureBrandingLayers(domain.domainModule)
        registerReleaseGuard(domain.releaseBlockers)
        configureReleaseCompliance(RELEASE_ARTIFACT_TASKS)
        configureReleaseScans(domain, RELEASE_ARTIFACT_TASKS)
        configureLicenceGate(domain.domainModule)
        configureBillOfMaterials(domain.versionName, RELEASE_ARTIFACT_TASKS)
        configureCopyrightNotice(domain.values)
        configureLegalAssets(domain.supportedLanguages, domain.values)
    }

    private fun Project.registerReleaseGuard(blockers: List<String>) {
        val guard = tasks.register<ReleaseGuardTask>("checkDomainPropertiesForRelease") {
            this.blockers.set(blockers)
            missingTests.set(
                ReleaseTests.problems(
                    gradle.startParameter.excludedTaskNames,
                    providers.gradlePropertiesPrefixedBy("android.").get().keys,
                ),
            )
        }
        // Gradle runs them for exactly the sources of the release; a failing or impossible one stops the build. Without
        // a device or emulator `connectedDebugAndroidTest` fails (claude/main/release.md).
        val tests = rootProject.allprojects.map { module -> module.tasks.named { it in ReleaseTests.TASKS } }
        // A wrong start is reported before the long tests.
        tests.forEach { found -> found.configureEach { shouldRunAfter(guard) } }
        // Only artifact-producing tasks: compiling or unit-testing the release variant stays possible in master.
        tasks.named { it in RELEASE_ARTIFACT_TASKS }.configureEach { dependsOn(guard, tests) }
    }

    private companion object {
        val RELEASE_ARTIFACT_TASKS = setOf("assembleRelease", "bundleRelease", "packageRelease", "packageReleaseBundle")
    }
}

/**
 * Fails when the build was started without some of the tests, or while `requiredForRelease` keys are not overridden, any
 * value is still `TODO` or the publisher's details are the template's samples
 * (claude/main/release.md, claude/main/branches.md).
 */
abstract class ReleaseGuardTask : DefaultTask() {
    @get:Input
    abstract val blockers: ListProperty<String>

    /** Tests the way the build was started would leave out (`ReleaseTests.problems`). */
    @get:Input
    abstract val missingTests: ListProperty<String>

    @TaskAction
    fun check() {
        val missing = missingTests.get()
        if (missing.isNotEmpty()) {
            throw GradleException(
                missing.joinToString(
                    separator = "\n  - ",
                    prefix = "Release build blocked: every release build runs all tests (claude/main/release.md → Tests " +
                        "before a release build):\n  - ",
                ),
            )
        }
        val problems = blockers.get()
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString(
                    separator = "\n  - ",
                    prefix = "Release build blocked: the app would ship with the sample identity or placeholder " +
                        "values (claude/main/branches.md → Domain properties files):\n  - ",
                ),
            )
        }
    }
}
