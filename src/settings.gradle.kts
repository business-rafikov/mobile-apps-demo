pluginManagement {
    includeBuild("build-logic")
    // Google's groups come only from Google's repository, so no other repository can serve an artifact under their
    // names (claude/main/architecture.md, *Dependency policy*). Keep the filter in sync with the blocks below.
    repositories {
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.android\\..*")
                includeGroupByRegex("com\\.google\\.testing\\.platform(\\..*)?")
                includeGroupByRegex("android\\.arch\\..*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    // Merges domain.defaults.properties + domain.properties and includes the active domainModule
    // (claude/main/branches.md). Do not include :domain:* modules here.
    id("bdm.domain-properties")
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.android\\..*")
                includeGroupByRegex("com\\.google\\.testing\\.platform(\\..*)?")
                includeGroupByRegex("android\\.arch\\..*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Business Data Manager"
include(":app")
include(":baselineprofile")

include(":core:model")
include(":core:data")
include(":core:crypto")
include(":core:export")
include(":core:share")
include(":core:settings")
include(":core:ui")
include(":core:diagnostics")
include(":core:l10n")
include(":core:media")
include(":core:forms")
include(":core:testing")

include(":feature:home")
include(":feature:capture")
include(":feature:records")
include(":feature:categories")
include(":feature:contacts")
include(":feature:tasks")
include(":feature:locations")
include(":feature:export")
include(":feature:settings")
include(":feature:onboarding")
