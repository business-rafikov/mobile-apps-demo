dependencyResolutionManagement {
    // Same repository pinning as the root settings.gradle.kts (claude/main/architecture.md, *Dependency policy*).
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
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"

// Two separate modules on purpose: the settings plugin is loaded into the settings classloader, which cannot see
// AGP/KGP. Keeping project conventions in their own jar lets them be loaded per project, below the root buildscript.
include(":settings-plugin")
include(":convention")
