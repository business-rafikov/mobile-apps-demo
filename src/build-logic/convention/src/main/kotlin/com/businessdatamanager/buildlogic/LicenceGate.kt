package com.businessdatamanager.buildlogic

import com.mikepenz.aboutlibraries.plugin.AboutLibrariesExtension
import com.mikepenz.aboutlibraries.plugin.StrictMode
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Sync
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register

/**
 * Licence gate (claude/main/architecture.md, *Licence enforcement*): AboutLibraries collects the licences of every
 * library on each variant's runtime classpath and, in strict mode, fails the build for any licence that is not on the
 * allow-list of the licence policy. Fully offline: nothing is fetched from the network. The same data feeds the
 * open-source licenses screen.
 */
internal fun Project.configureLicenceGate(domainModule: String) {
    pluginManager.apply(libs.pluginId("aboutlibraries-android"))
    extensions.configure<AboutLibrariesExtension> {
        offlineMode.set(true)
        collect {
            // Reviewed licence overrides for libraries whose metadata names no SPDX licence
            // (claude/main/architecture.md, *Licence enforcement*).
            configPath.set(licenceConfig(domainModule))
            fetchRemoteLicense.set(false)
            fetchRemoteFunding.set(false)
            includeTestVariants.set(false)
        }
        license {
            mapLicensesToSpdx.set(true)
            strictMode.set(StrictMode.FAIL)
            allowedLicenses.addAll(ALLOWED_LICENCES)
            allowedLicensesMap.putAll(REVIEWED_LICENCES)
        }
    }
}

/**
 * The common licence data in `config/aboutlibraries`, together with the domain's own assets in `aboutlibraries/` of its
 * module when it has some, so that a domain branch never edits the common folder.
 */
private fun Project.licenceConfig(domainModule: String): Provider<Directory> {
    val common = rootProject.layout.projectDirectory.dir("config/aboutlibraries")
    val own = project(domainModule).layout.projectDirectory.dir("aboutlibraries")
    if (!own.asFile.isDirectory) return provider { common }
    val merge = tasks.register<Sync>("mergeLicenceConfig") {
        from(common, own)
        into(layout.buildDirectory.dir("licenceConfig"))
        // A domain adds assets; it never replaces a common one.
        duplicatesStrategy = DuplicatesStrategy.FAIL
    }
    return layout.dir(merge.map { it.destinationDir })
}

/**
 * SPDX IDs of the licences the policy allows for shipped libraries (claude/main/architecture.md, *Licence policy*).
 * Approved exceptions are added here only with their recorded approval; JUnit 4 (EPL-1.0) is test-only and never on
 * a runtime classpath.
 */
private val ALLOWED_LICENCES = setOf("Apache-2.0", "MIT", "BSD-2-Clause", "BSD-3-Clause", "ISC")

/**
 * Licences without an SPDX ID, allowed only for the listed libraries: reviewed texts and approved exceptions
 * (claude/main/architecture.md, *Licence enforcement*). The key is AboutLibraries' own ID of the licence, or its hash
 * when it has none; a changed licence no longer matches and fails the gate until it is reviewed again.
 */
private val REVIEWED_LICENCES = mapOf(
    // https://www.zetetic.net/sqlcipher/license/ : the Community Edition licence text is BSD-3-Clause (reviewed
    // 2026-10-04, claude/main/approvals.md).
    "45546b23f3f1354cdc022f8f8e4a7bb1" to listOf("net.zetetic:sqlcipher-android"),
    // Google Play's review card with its dependencies; exceptions approved 2026-10-05 (claude/main/approvals.md,
    // *Licence exceptions*). Play Core Software Development Kit Terms of Service:
    "PCSDKToS" to listOf("com.google.android.play:review", "com.google.android.play:core-common"),
    // Android Software Development Kit License:
    "ASDKL" to listOf(
        "com.google.android.gms:play-services-basement",
        "com.google.android.gms:play-services-tasks"
    )
)
