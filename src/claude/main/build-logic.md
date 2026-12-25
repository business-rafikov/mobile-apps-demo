# Build logic (convention plugins)

How the Gradle build is organised: the `build-logic/` included build, the `bdm.*` plugins it provides, and the rules
for changing them. Approved tools: `main/approvals.md`; rejected alternatives: `main/rejections.md`, *Build, tooling
and compliance*. Tool versions live only in `gradle/libs.versions.toml`.

## 1. Approach
- **Convention plugins:** all build configuration shared by several modules lives in Gradle plugins in
  `build-logic/`, never in module build files. A module build file only applies `bdm.*` plugins and declares its
  module and library dependencies. This is the standard pattern recommended by Gradle (*sharing build logic*) and
  used by Google's Now in Android reference app; it replaces `buildSrc` and shared `apply from:` scripts.
- **Why:** one place for SDK levels, JVM target, lint, quality tooling, DI, Room and test setup across all modules;
  typed, testable Kotlin instead of copied script blocks; changes to build logic do not invalidate the whole build
  the way `buildSrc` does; and domain branches can switch identity and domain module without editing master-owned
  build files (`main/branches.md`).
- **Prefix:** every plugin id starts with `bdm.` (Business Data Manager, the code package root
  `com.businessdatamanager`). Plugin ids use "domain" for app specializations, never "business" (`main/branches.md`, *Terminology*).
- **Ownership:** `build-logic/` is master-owned; domain branches never change it (`main/branches.md`).

## 2. Structure
- `build-logic/` is an **included build** (`pluginManagement { includeBuild("build-logic") }` in the root
  `settings.gradle.kts`). It reads the same version catalog as the main build and uses the same repository pinning
  (`main/architecture.md`, *Dependency policy*).
- It has **two modules, built as separate jars:**
  - `settings-plugin`: the settings plugin `bdm.domain-properties` and the repository-wide check tasks. A settings
    plugin is loaded into the settings classloader, which cannot see the Android and Kotlin Gradle plugins, so it
    uses only Gradle and JDK types.
  - `convention`: the project plugins (§4). It depends on `settings-plugin` for the shared domain-properties
    constants, and on the Android, Kotlin, detekt, ktlint, Roborazzi, Room, AboutLibraries and CycloneDX
    Gradle plugins as compile-only dependencies.
- **One copy of each third-party plugin:** the root `build.gradle.kts` declares every third-party Gradle plugin with
  `apply false`, so all modules share one classloader copy; the convention plugins then apply them by catalog id.
- **Catalog registration:** every `bdm.*` project plugin also has an entry in the `[plugins]` section of the version
  catalog (without a version), so module build files apply it as `alias(libs.plugins.bdm.…)`.

## 3. Settings plugin and handover
`bdm.domain-properties` is applied in the root `settings.gradle.kts`, before any project is configured. It:
- reads `domain.defaults.properties.example`, `domain.defaults.properties`, `domain.properties` (if present) and
  `version.properties` through Gradle providers, so the configuration cache is invalidated when they change;
- checks that the local defaults have the template's keys, merges and validates the values (`main/branches.md`,
  *Domain properties files*) and computes the app version (`main/release.md`);
- includes the active `domainModule` (domain modules are never listed in `settings.gradle.kts`);
- hands the merged values, the release blockers and the version to the project plugins through `gradle.extra`,
  using JDK types only, because the two jars live in different classloaders. A project plugin that needs these values
  fails with a clear message when the settings plugin is not applied.

The `settings-plugin` module also contains the tasks that the root `build.gradle.kts` registers:
`checkStringResources` (`main/localization.md` §4.4), `checkDecimalSafety` (`features/calculations.md`, *Exact
decimals*), `checkTerms` (`features/scanned-codes.md`, *Naming and trademark*) and `checkSourceCompliance`
(`main/privacy-legal.md`, *Repository gates*), and the rule code of the release compliance gate, the release scans, the
branding-layer merge and the copyright notice filling used by `bdm.android.application`.

## 4. Project plugins

| Plugin id | Applied to | Does |
|---|---|---|
| `bdm.android.application` | `:app` | Android application with the common Android defaults (§5) and quality tooling; applicationId, versionCode and versionName from the domain properties; targetSdk; `.debug` applicationId suffix and pseudolocales in debug; `localeFilters` from `supportedLanguages` + generated locale config; BuildConfig; R8 and resource shrinking in release; lint also checks dependencies; depends on the active domain module and `:core:l10n`; merges the three branding layers into a generated resource folder (`merge<Variant>BrandingResources`, `main/branches.md`); registers the release guard `checkDomainPropertiesForRelease` and all tests before the release artifact tasks (`main/release.md`, *Tests before a release build*); registers `checkReleaseCompliance` (`main/privacy-legal.md`, *Manifest gate*, *Banned SDKs*); runs the release scans before the release artifact tasks (`main/scanning.md`); applies the AboutLibraries licence gate and writes the SBOM before the release artifact tasks (`main/architecture.md`, *Licence enforcement*); generates the filled copyright notice `app/build/legal/COPYRIGHT` before every build (`generateCopyrightNotice`, `main/architecture.md`, *Copyright notice*); takes the baseline profiles from `:baselineprofile` and gives the builds made for them their own applicationId suffix |
| `bdm.android.baselineprofile` | `:baselineprofile` | Android test app with the common Android defaults (§5) and quality tooling, the producer side of the baseline profile plugin, and the libraries the generator needs; minSdk 33 (`main/robustness.md`, *Baseline profiles*) |
| `bdm.android.library` | Android `:core:*` modules; base of `bdm.feature` and `bdm.domain` | Android library with the common Android defaults (§5) and quality tooling; namespace derived from the project path (`:core:data` → `com.businessdatamanager.core.data`); pseudolocales in debug, for the screenshot tests; `:core:*` modules also get `:core:l10n`; JUnit for unit tests, AndroidX JUnit for instrumented tests |
| `bdm.jvm.library` | pure Kotlin modules (`:core:model`) | Kotlin/JVM module with the same JVM target as the Android modules, quality tooling, Android lint (so `:app`'s dependency lint covers it) and JUnit |
| `bdm.domain-properties-source` | `:core:model` | `bdm.jvm.library` + generates the `DomainProperties` object from the merged domain properties, without the build-only keys (`main/branches.md`) |
| `bdm.android.compose` | UI modules (after `bdm.android.application` or `bdm.android.library`) | Compose compiler, Compose BOM, UI, Material 3 and tooling |
| `bdm.android.hilt` | `:app`, domains, features, core modules with Hilt bindings (`:core:settings`, `:core:diagnostics`, `:core:data`, …) | KSP, the Hilt plugin, Hilt runtime and compiler |
| `bdm.android.room` | `:core:data`, `:domain:master` and every domain with `domain.db` | KSP, the Room Gradle plugin with schema export to `<module>/schemas/`, Room runtime/KTX and compiler, `room-testing` for instrumented migration tests (`data/common-db.md`, `dev/testing.md`) |
| `bdm.android.screenshot` | `:core:ui`, `:app`, features (after `bdm.android.compose`) | Roborazzi on Robolectric with golden images in `<module>/src/test/screenshots/`, Android resources in unit tests, the JDK export Robolectric needs, a fixed time zone for the tests, compose ui-test with an upgraded Espresso (`dev/testing.md`) |
| `bdm.feature` | `:feature:*` | `bdm.android.library` + `bdm.android.compose` + `bdm.android.hilt` + `bdm.android.screenshot` + Kotlin serialization (type-safe routes, `main/architecture.md`, *Navigation*); unit tests use `:core:testing`; depends on `:core:model`, `:core:ui`, `:core:l10n`, Navigation Compose and Hilt Navigation Compose |
| `bdm.domain` | `:domain:*` | `bdm.android.library` + `bdm.android.hilt`; `api(:core:model)` (the domain contracts, `main/architecture.md`, *Domain contracts*); `resourcePrefix = "domain_"`, so lint flags domain resources without the prefix (`main/localization.md` §4.3) |

A module adds further plugins and dependencies as it needs them (for example `bdm.android.room` and `:core:data` in a
domain with `domain.db`, `domain/main.md`).

## 5. Common configuration
Applied by the plugins above to every module of the given kind:
- **SDK levels and JVM target:** `compileSdk`, `minSdk`, `targetSdk` and `jvmTarget` (17, the minimum for AGP 9) are
  catalog versions read by build-logic; no module sets them itself.
- **Android lint:** aborts on error; `HardcodedText`, `MissingTranslation` and `MissingQuantity` are errors
  (`main/localization.md` §4).
- **Unit tests:** Android unit-test tasks do not fail when a module has no tests yet.
- **Quality tooling** on every application, library and JVM module: ktlint (`.editorconfig`), detekt
  (`config/detekt/detekt.yml`, on top of the default config, with explicit source folders) and Kover. The root
  project aggregates Kover reports (`koverHtmlReport`).

## 6. Quick check integration
The root `testDebugUnitTest` additionally runs the `settings-plugin` unit tests, the unit tests of the pure Kotlin
module `:core:model` (it has no `testDebugUnitTest` of its own), `checkStringResources`, `checkDecimalSafety`,
`checkTerms`, `checkSourceCompliance`, `:app:checkReleaseCompliance` and the licence gate, so the quick check
(CLAUDE.md §4) covers the unit tests of all modules, build-logic and every gate. A new pure Kotlin module is added
there too. Build-logic tests: `dev/testing.md`.

## 7. Rules for changes
- **NEVER** put shared configuration into a module build file; add it to the matching convention plugin, or create
  a new plugin when no existing one fits.
- **New plugin:** register it in `build-logic/convention/build.gradle.kts`, add it to the `[plugins]` section of
  the catalog, and add it to the table in §4 in the same task. A significant new build concern also gets an ADR.
- Versions only in the catalog. A new Gradle plugin or build-logic dependency needs the user's approval and updated
  dependency verification metadata (`main/architecture.md`, *Dependency policy*).
- Third-party Gradle plugins are declared in the root `build.gradle.kts` with `apply false` and applied only
  through convention plugins.
- Data from the settings plugin reaches project plugins only through the `gradle.extra` handover (§3), with JDK
  types.
- Keep the plugins compatible with the configuration cache: read files through providers, give custom tasks
  declared inputs and outputs.
- Never bypass or weaken a gate wired here (CLAUDE.md §2).
- Every change to a plugin's behaviour updates §4 or §5 in the same task.
