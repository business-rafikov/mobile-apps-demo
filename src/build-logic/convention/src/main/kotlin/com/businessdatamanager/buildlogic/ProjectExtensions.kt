package com.businessdatamanager.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

/**
 * Code package root. Fixed in every branch; only applicationId differs per domain app (claude/main/branches.md).
 */
internal const val BASE_NAMESPACE = "com.businessdatamanager"

/** Resource-only module with all common strings (claude/main/localization.md §4.1). */
internal const val L10N_MODULE = ":core:l10n"

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.version(alias: String): String = findVersion(alias).get().requiredVersion

internal fun VersionCatalog.library(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).get()

internal fun VersionCatalog.pluginId(alias: String): String = findPlugin(alias).get().get().pluginId

internal val Project.jvmTarget: JavaVersion
    get() = JavaVersion.toVersion(libs.version("jvmTarget"))

/** `:core:data` → `com.businessdatamanager.core.data`. */
internal val Project.derivedNamespace: String
    get() = BASE_NAMESPACE + path.replace(':', '.')
