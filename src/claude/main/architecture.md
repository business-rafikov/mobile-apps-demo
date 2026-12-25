# Architecture, conventions & dependencies

## Tech stack
- **Language:** Kotlin (latest stable). No Java in new code.
- **UI:** Jetpack Compose + Material 3. Single-activity architecture with Navigation Compose.
- **Architecture:** MVVM + unidirectional data flow (ViewModel → `StateFlow<UiState>`), repository pattern, Coroutines/Flow.
- **DI:** Hilt.
- **Persistence:** Room. Encrypted mode uses SQLCipher for Android, Community Edition only (`net.zetetic:sqlcipher-android`, `features/storage-encryption.md`, *SQLCipher edition*). See `features/storage-encryption.md`.
- **Settings:** Jetpack DataStore. Secrets are always encrypted (`features/storage-encryption.md`).
- **Crypto:** Android Keystore + Google Tink.
- **Background work:** inside the app process, with a stored state; periodic cleanups with the platform's
  `JobScheduler`. No WorkManager (`main/rejections.md`).
- **Camera / photos:** `ActivityResultContracts.TakePicture` (or CameraX if in-app preview is needed), `PickVisualMedia`.
- **Audio:** platform `MediaRecorder` for recording, SAF `OpenDocument` for picking, `MediaExtractor` / `MediaCodec` /
  `MediaMuxer` for re-encoding, `MediaPlayer` for playback; platform codecs only (`features/capture.md`, *Audio*).
- **QR and barcodes:** ZXing `core` (`com.google.zxing:core`, Apache-2.0, `features/scanned-codes.md`, *Stored value*) in `:core:media`,
  decoding QRs and linear barcodes from pictures from the system camera or photo picker on the device
  (`features/scanned-codes.md`, *Capture and decoding*). The stored JSON uses `kotlinx-serialization-json` in `:core:model`. No live
  scanner, no Play services or ML Kit scanner.
- **Phone numbers:** libphonenumber (`io.michaelrocks:libphonenumber-android`, `main/field-types.md`, *Normalized phone numbers*) for the `PHONE_E164` field type
  (`main/field-types.md`).
- **OCR (optional, only for domains that require it):** Tesseract, on-device, in `:core:ocr` (`features/capture.md`). Not
  included by default.
- **Lists:** Paging 3 for record lists (`main/robustness.md`).
- **Export archive encryption:** zip4j (AES-256).
- **XLSX:** a small in-house SpreadsheetML writer is preferred. Any library needs approval (see *Dependency policy*).
- **Min SDK:** 26. **Target/compile SDK:** the level currently required by Google Play. Check before each release.
- **Build:** Gradle Kotlin DSL, version catalog `gradle/libs.versions.toml`, convention plugins in `build-logic/`
  (`main/build-logic.md`),
  R8 + resource shrinking in release.

## Module layout
```
:app                      – Activity, navigation, App lock, start-up screens (migration, key recovery, "Delete all data"), starting the retention cleanup, requesting the review card, DI wiring
:baselineprofile          – generator of the baseline profiles, run on a device; a test app of its own, in no app (`main/robustness.md`, *Baseline profiles*)
:core:model               – common models, FieldDefinition / DomainConfig / Calculation / record-store / export-source contracts, field-type validation (pure Kotlin, *Domain contracts*)
:core:data                – common.db (photos, audio clips, contacts, tasks, categories, item categories, locations, drafts), system.db (terms acceptance, export log, sharing log), their services, orphan sweep, SQLCipher plumbing (DatabaseOpener), storage-encryption migration, encrypted-data recovery, retention cleanup, deletion of all stored data
:core:crypto              – Keystore, Tink, key management, password vault
:core:export              – CSV / XLSX / TXT writers, photo and audio ZIP, encrypted ZIP; schema-independent (only linked photos and clips); running a backup or restore, and the rule that only one long operation runs
:core:share               – intent building for Email / WhatsApp / Telegram, writing the sharing log
:core:settings            – DataStore-backed settings
:core:ui                  – theme, BrandConfig, shared composables, generated forms, phone-number implementation (libphonenumber), legal-text renderer, app languages, encryption warning and dialog, device authentication, busy and progress indicators
:core:diagnostics         – local privacy-safe error log
:core:media               – photo and audio pipelines, recording and playback, QR and barcode reading (ZXing decoder), the attachments of a record and their form sections; shared by every screen that adds or shows photos and clips (`decisions/0002-shared-media-module.md`)
:core:forms               – the form of a record of a common section (tasks, locations): its state, drafts, attachments, delete and return of a created contact; the related-record controls and drafts the Item form uses too (`decisions/0005-shared-record-form-module.md`)
:core:testing             – fakes and the screenshot helper that the unit tests of several modules share; only a test dependency, in no app (`dev/testing.md`, *Shared test support*, `decisions/0008-shared-test-support-module.md`)
:core:l10n                – all common string resources, one file per topic; no code (`main/localization.md`)
:core:ocr                 – optional Tesseract OCR wrapper; created only when a domain first needs OCR (`features/capture.md`)
:domain:master            – master domain (master only; never modified in domain branches)
:domain:<domainId>        – domain module (domain branches only): item model, domain.db (`items`), calculations, export profiles
:feature:home             – the main page with its section buttons and the New item shortcut (`main/ui.md`)
:feature:capture          – the Item form: entry and update of an item with its photos, clips and codes from `:core:media`, and Delete (`features/capture.md`, *Item form*)
:feature:records          – the Items list with search, sort, filters and deleting several items (`features/records.md`)
:feature:categories       – the Categories section: category tree list and category form (`features/categories.md`)
:feature:contacts         – the Contacts and Groups sections: lists and forms, copying from phone contacts (`features/contacts.md`)
:feature:tasks            – the Tasks section: list and form (`features/tasks.md`)
:feature:locations        – the Locations section: list, form, reading the device's position (`features/locations.md`)
:feature:export           – export flow, backup and restore pages
:feature:settings         – settings screens
:feature:onboarding       – language, country and currency selection, terms, 18+ confirmation, privacy notice
```
- `:core:model` has no Android dependencies, so it can be unit-tested on the JVM.
- Features depend on the contracts in `:core:model` (`DomainConfig`, record store), never on a concrete domain
  module. `:app` binds the active domain via Hilt. See `main/branches.md` and `domain/` [*Domain lookup*, CLAUDE.md §1].
- Each domain owns its items (the domain database with its one table `items`), migrations and calculations.
  `common.db` holds the photo and audio metadata and the common data of every domain app (contacts, tasks,
  categories, item categories, locations, drafts), and the always-plain `system.db` the terms acceptance, the export log and the
  sharing log (`main/branches.md`, *Databases across branches*, `features/capture.md`, *Audio*, `data/system-db.md`, `data/common-db.md`; schemas: `data/common-db.md`,
  `data/system-db.md`, `domain/domain-db.md`).
- **App currency:** money values use the app currency setting (`features/settings.md`); `:core:model` carries it as
  the default currency source of `MONEY` fields and money calculations, resolved from `:core:settings` by the UI and
  the exporters (`data/common-db.md`).

## Domain contracts (`:core:model`)
Common code (capture, records, export, retention, backup, orphan sweep) works with every domain without knowing its
schema, through contracts in the pure-Kotlin `:core:model`, so they and the field-type rules are unit-tested on the JVM.
- **Generic values:** a record is a map from field id to a field value. Field values hold canonical values only
  (`BigDecimal`, dates, instants, option keys, E.164 phone numbers, normalized messenger contacts, scanned codes;
  text always NFC). Domains keep their own typed entities in `domain.db` and convert at the record-store boundary.
- **Field-type rules in code live only here:** the field types, the record validator and the messenger username rules,
  mirroring `main/field-types.md`. Phone parsing is the `PhoneNumbers` contract, implemented with libphonenumber in
  `:core:ui`, so `:core:model` has no Android dependency.
- **`DomainConfig`:** the domain's fields, calculations, export profiles per format, retention date field, photo and
  audio policies, list fields, sort options, filters and search fields, and optionally its own names of the common
  sections and of the New item button (`main/ui.md`, *Domain sections and names*; the common sections are the
  `CommonSection` values, unnamed ones keep their common name), own sections and own settings
  (`decisions/0007-domain-sections-and-settings.md`). A configuration checker finds mistakes; every
  domain runs it in a unit test.
- **Record queries:** a list query names a sort option, a value per filter (a field value, or "not set") and a search
  (text and whether diacritics are folded), with the formatting locale for text order. The search folding is defined
  once in `:core:model` and used by the stores and the query alike (`features/records.md`).
- **Calculations:** pure functions from record values to a result that is a value, empty or an error; they never throw
  (`features/calculations.md`).
- **Record store:** reading, writing and backup of the domain's items, and counting and deleting those that expired. Lists use the store's own **keyset paging**
  (page after a key, with a limit), which `:feature:records` adapts to Paging 3, and a change signal after every write
  that makes open lists reload; deletes return the deleted item ids
  for the common services (photos, audio, links, drafts). Drafts are common (`data/common-db.md`), not part of the
  store.
- **Export:** an export source streams typed rows; one mapper turns field types into columns and cells for every
  format (`features/export.md`), and a domain can add its own columns (e.g., for `QR` content).
- Coroutines (`Flow`, `suspend`) are part of the contracts (`main/approvals.md`).
- Rejected alternatives (Paging types in the contracts, callbacks without coroutines, typed record classes per
  domain): `main/rejections.md`.

## Build logic
Module build files only apply the `bdm.*` convention plugins from `build-logic/` and declare module dependencies.
The settings plugin `bdm.domain-properties` merges the domain properties and includes the active domain module;
the project plugins configure SDK levels, JVM target, lint, quality tooling, Compose, Hilt, Room, screenshot tests and
the compliance gates. Structure, plugin reference and rules for changes: `main/build-logic.md`.

## Navigation
- Single activity (`MainActivity`) with one `NavHost` in `:app` (`navigation/AppShell.kt`), without a bottom bar: the
  main page of `:feature:home` is the start destination and the only hub (`main/ui.md`, *Navigation*). Every screen
  below it is framed by `SectionScaffold` (`:core:ui`): a top bar with Back, the title and Home; Home pops the back
  stack to the main page. A form with unsaved entries routes Back and Home through its unsaved-entries confirmation.
- `:app` resolves the displayed section names from `DomainConfig` (*Domain contracts*) and passes them, and the
  navigation callbacks, to the features.
- Type-safe routes (*Navigation*): each feature declares `@Serializable` route objects or classes and a
  `NavGraphBuilder.<feature>Screen()` extension in its `navigation` package. Features never navigate to each other
  directly; `:app` passes navigation callbacks.
- Onboarding gating (`main/privacy-legal.md`) is added in front of the shell by `:feature:onboarding`: `MainActivity`
  shows `OnboardingGate { AppShell() }` once the key check is done. Feature ViewModels are Hilt ViewModels obtained
  with `hiltViewModel()`.

## Icons
Material Symbols (outlined, Apache-2.0, `google/material-design-icons`) copied as vector drawables into
`core/ui/src/main/res/drawable/` (`ic_<area>_<name>.xml`), with the source noted in a comment. No icon library.
Illustrative icons (`main/ui.md`, *Icons*): Fluent UI Emoji (MIT, `microsoft/fluentui-emoji`) copied as vector
drawables `ic_emoji_<motif>_color.xml` (*Flat* style) and `ic_emoji_<motif>_mono.xml` (*High Contrast* style, white
fill, tinted at runtime), converted from the SVGs with their solid fills unchanged and the source noted in each file.
`IllustratedIcon` in `:core:ui` draws a motif in the icon style that `BusinessDataManagerTheme` provides
(`LocalMulticoloredIcons`, set by `MainActivity` from the Icon style setting); a Material Symbol takes the primary
colour in the multicolored style and the content colour in black and white.
Directional icons set `android:autoMirrored="true"` (`main/localization.md` §5). The icon set is listed as an asset on the
open-source licenses screen.

### Third-party names and logos (MUST)
Applies everywhere: `MSG_*` fields (`main/field-types.md`), share targets (`features/sharing.md`), developer contacts
(`features/developer-contacts.md`), store texts and any other screen or export.
- **NEVER** use third-party logos, icons, brand colours or other brand styling (WhatsApp, Telegram, Facebook, etc.),
  in the app, in exports or in store listings. Use generic Material Symbols (e.g., chat, send, mail) instead.
- **Store screenshots and other store graphics** show only our own app with synthetic sample data: never another
  app's screen, a share sheet or app chooser with third-party icons, a third-party logo, or real personal data. They
  are generated from screenshot tests (`main/localization.md` §9, `dev/testing.md`).
- Third-party service names may appear **only as plain text** in the regular app font, and only to say what something
  is for (e.g., a field label "WhatsApp contact", a share target "Telegram"). Write them exactly as the owner does.
- **NEVER** word anything so that it suggests a partnership with, or endorsement or sponsorship by, a third-party
  service.
- **"QR" only:** the naming rule for QRs, its automated term check in every language and the Denso Wave trademark
  attribution: `features/scanned-codes.md`, *Naming and trademark*.

## Coding conventions
- Follow the official Kotlin style and Android architecture guidance. ktlint + detekt enforced. Fix warnings rather than suppressing them.
- All user-facing strings are resources: common ones in `:core:l10n`, domain ones in the domain module, one file per
  topic (`main/localization.md`, section 4).
- `Result` / sealed error types across layer boundaries. No silent `catch {}`.
- No `!!` in production code. No `GlobalScope`. Use structured concurrency. Inject dispatchers for testability.
- Compose: stateless composables with hoisted state, and `@Preview` for main screens (light, dark, RTL): the main page,
  every section, the item form. Previews and their generated sample data live in the module's `src/debug/`, so no release
  contains them; the annotation `ScreenPreviews` (`:core:ui`) gives the three variants.
- Every screen has explicit **loading, empty, content and error** states. Loading and busy indicators, and guarding
  actions against double activation: `features/progress-feedback.md`.
- Keep functions small and use domain names. Comments explain *why*, not *what*.
- Package root: fixed `namespace` (e.g., `com.example.dataapp`) in every branch. Only `applicationId`
  differs per domain app (`main/branches.md`). Never rename packages per branch.

## Dependency policy (MUST)
- **Ask the user before adding any dependency.** State its purpose, licence, size impact and alternatives.
- Versions are declared **only** in `gradle/libs.versions.toml`. No versions in module build files.
- No alpha, beta or RC versions in release builds unless the user approves (e.g., when no stable alternative exists).
- Prefer AndroidX / Jetpack / Kotlin libraries over third-party ones, and the platform over libraries.
- No library may transmit data (`main/privacy-legal.md`) or add a permission without approval (`main/permissions.md`).
- Record every approved dependency in `main/approvals.md` (plus an ADR when the choice is a significant decision); it
  appears on the OSS licenses screen.
- Update dependencies deliberately: one logical group per change, with the tests passing.
- **Repository pinning (MUST):** both settings files (`settings.gradle.kts`, `build-logic/settings.gradle.kts`)
  declare Google's repository only through `exclusiveContent` for Google's groups (`androidx.*`, `com.android*`,
  `com.google.android.*`, `com.google.testing.platform*`, `android.arch.*`): these groups come only from Google, and
  Google serves nothing else. Everything else resolves from Maven Central, and plugins also from the Gradle Plugin
  Portal. Keep the filter identical in all three blocks; a new repository needs the user's approval.
  Cloud containers use an approved mirror of Maven Central (`dev/local-environment.md`, *Maven Central mirror*).
- **Gradle wrapper (MUST):** `distributionSha256Sum` pins the Gradle distribution, and `checkSourceCompliance` pins
  `gradle/wrapper/gradle-wrapper.jar` (`SourceCompliance.WRAPPER_JAR_SHA256`). On a Gradle upgrade, compare both with
  the checksums Gradle publishes (`https://services.gradle.org/distributions/gradle-<version>-wrapper.jar.sha256` and
  `…-bin.zip.sha256`) before updating the pinned values.
- **Dependency verification (MUST):** Gradle verifies every downloaded artifact (plugins, libraries, build tools)
  against `gradle/verification-metadata.xml`: by its **PGP signature** against the trusted keys listed there (the
  public keys are exported to `gradle/verification-keyring.keys`, so no key server is needed), or by its SHA-256
  checksum when it has no signature or its key is ignored. An artifact that is missing there, does not match, or is
  signed by an untrusted key fails the build. Key servers are disabled (`<key-servers enabled="false"/>`): builds
  never contact them; only the regeneration run downloads keys. `checkSourceCompliance` keeps these settings
  (`main/privacy-legal.md`, *Repository gates*).
  - **Trusted keys need a known owner (MUST):** a key is trusted only after its owner was looked up on a public key
    server (Gradle's export strips names) and matches the publisher of the groups it is trusted for. Look on
    `keys.openpgp.org` first, because it shows only names whose email address was confirmed; names on
    `keyserver.ubuntu.com` are not confirmed. A key whose owner cannot be identified, or that could not be downloaded,
    goes under `ignored-keys` with its reason; the artifacts it signs are then verified by their checksum alone.
  - **Review of 2026-12-24:** all trusted keys were looked up again (73 for groups, 12 more for one parent project file
    each): every one has a named owner that fits its publisher, and none was revoked as compromised. Of the 73:
    - 20 are in the Apache projects' own key lists (11) or have a confirmed email address (9);
    - 49 show only an unconfirmed name, but are confirmed by Google's published signing key file (4), or by the trusted
      keys of the AndroidX repository or the public `pgp-keys-map` list (45; kotlin-logging under its former group);
    - 4 have only a consistent release history: SQLCipher (since 2017; earlier releases carry the company key shown on
      zetetic.net), ZXing (since 2013), libphonenumber-android (since 2021) and Poko (since 2023, build only).

    Of the 13 ignored keys, 12 now show an owner; they stay ignored until the user approves them.
  - **Narrowed keys (approved 2026-12-24):** five keys that were trusted for all of `com.google`, `com.sun` or
    `com.squareup` are now trusted only for the groups they sign here. An update that brings a new group signed by one
    of them needs a new approval.
  - **Regenerating** (only after an approved dependency or Gradle change):
    `tools/update-dependency-verification.sh --trust <fingerprint>=<group>`, with one `--trust` for each new key the
    user approved after the owner check above. Trusting a key trusts everything it signs in that group.
    - The script runs `--write-verification-metadata pgp,sha256 --export-keys` over the quick-check tasks,
      `assembleDebug`, `assembleDebugAndroidTest`, `koverHtmlReport` and the Gradle-bundled metadata (*IDE-only
      artifacts*), then over the release analysis, shrinking and SBOM tasks
      and both apps of the baseline profiles (`main/robustness.md`, *Baseline profiles*).
    - Only `checkSourceCompliance` is left out of the quick-check tasks, because it rejects the key servers that this run
      needs. The script runs it at the end, on the final files, unless something new was not trusted.
    - Gradle's own run trusts every key it meets and drops the key server setting. The script therefore puts the
      reviewed settings and key lists back and adds only the approved keys. Any other new key or scope is listed as
      not trusted, and the script ends with an error. A failed run leaves both files unchanged.
    - Afterwards, review the diff of both files (only the expected artifacts and keys) and run the quick check.
  - **IDE-only artifacts:** sources and Javadoc jars and the Gradle source distribution (`gradle-<version>-src.zip`),
    which the IDE downloads for code navigation, are trusted without verification; they never reach the build.
    Android Studio's sync also resolves the metadata (`.module`, `.pom`) of the libraries bundled with Gradle
    (Groovy, Kotlin, kotlinx), which no command-line task resolves. They are recorded in the regeneration run by the
    init script `tools/verification/gradle-bundled-metadata.init.gradle.kts`: it reads the exact coordinates of these
    modules from the Gradle distribution's `lib` folder and resolves only their metadata (a detached, non-transitive
    configuration; no jars). An artifact recorded by checksum only is
    first checked against the SHA-1 published on Maven Central. Never trust a whole group.
  - **NEVER** add a checksum or key for an artifact that was not expected, and never disable verification to get a
    build through.

### Licence policy (MUST). The app is closed-source and commercial.

Allowed: Apache-2.0, MIT, BSD-2/3-Clause, ISC; for assets also OFL-1.1, CC0, Unlicense, CC BY (with attribution).
Ask the user first: EPL-2.0 and MPL-2.0 (weak copyleft: modifications to the library's own files must be published), anything proprietary but free (e.g., Google SDK terms), and any licence not listed here.
Never: GPL, AGPL, LGPL, and any licence restricting commercial use (e.g., CC BY-NC, BSL, SSPL, Commons Clause). For dual-licensed libraries, never use the copyleft option.
Every included library and asset appears on the open-source licenses screen with its licence text.

### Code provenance (MUST)
- **NEVER** copy code from external repositories, articles or answers (documentation, blogs, Q&A sites, AI chats)
  verbatim. Code is written for this project from its specifications.
- **Adapted implementations:** if an implementation is adapted from a known source (an algorithm from a paper,
  a pattern from official documentation, a library's sample), name the source and its licence to the user and ask
  before including it. The licence must be allowed by the policy below; record the source in a code comment next to
  the adapted code and, when the licence requires it, on the open-source licenses screen.
- **Forbidden sources (NEVER, not even adapted or after asking):** code, resources or designs obtained by decompiling,
  disassembling or otherwise reverse-engineering apps or libraries; source code of proprietary products (including
  leaked code and non-public SDK sources); paid course or book material whose licence does not allow reuse in a
  commercial product. They may not be used as a reference for an "adapted" implementation either.
- Applies equally to build scripts, tests, resources (XML, drawables) and documentation, not only to Kotlin code.
- **Test data and fixtures (MUST):** photos, audio clips, documents, codes and any other test or screenshot content
  are generated by our own code (e.g., ZXing's encoder for QRs and barcodes, synthesized audio, drawn images) or are
  our own recordings and pictures. **NEVER** use downloaded files, real personal data (names, phone numbers, faces,
  voices of real people) or copyrighted media in tests, screenshot tests, store screenshots or sample data. A
  fixture file records its origin in the test that uses it or in a comment next to it.
- **Brand assets of domain apps (MUST):** every logo, icon, app name, font or image in a domain's branding layer
  (`domain/<id>/branding/`) or named by its `BrandConfig` is listed in the domain specification (`domain/main.md`) with its owner and the
  permission or licence that allows its use in the app and the store listing. An asset without that record is not
  added. Before the first release, the domain app's name has passed a trademark search in its target markets (by the
  user or a lawyer), recorded in the domain specification too.
- **External contributors:** code from people outside the publisher (freelancers, agencies) is accepted only under a
  written assignment of rights or a contributor licence agreement (`dev/git.md`, *External contributions*).
- **Assets** under the licence policy are not affected: Material Symbols icons are copied as documented in *Icons*.
- **Tool-generated and template files:** the Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`,
  generated by `gradle wrapper`) keeps its own headers and needs no further attribution (it never ships).
  Android Studio template code is not attributed (user decision, *Code provenance*): template images and template resources
  the app does not use are not kept; brand images are our own resources in the branding layers
  (`main/branches.md`, *Branding layers*).
- **Provenance scan:** before every release build, as `main/scanning.md` specifies.

### Copyright notice (MUST)
- The code is proprietary. `COPYRIGHT` in `src/` states it ("All rights reserved"); it holds only the notice, no
  rules.
- **`LICENSE` in the repository root** tells external reviewers of a copy of the repository that its contents are
  proprietary, what a review may do with them, and that third-party materials keep their own licences. It names no
  publisher. It does not allow sharing: `dev/git.md`, *Sharing the repository*. Wording `TODO(legal-review)`.
- **`README.md` in the repository root** introduces the project to the same reviewers: a short feature list, why the code
  is in `src/`, the project status with its legal caveats, and links. It is updated when its feature list, number of
  languages or status no longer fits (for example after the first release scans, `main/scanning.md`).
- **`COPYRIGHT` is a template (MUST):** the publisher's details are not committed (`dev/local-environment.md`), so the committed file
  contains placeholders instead: `[YEAR]` (the build year), `[COMPANY_NAME]` (`legalCompanyName`) and
  `[CONTACT_EMAIL]` (`supportEmail`, for permission requests). **NEVER** write real values into it.
- **Filled on every build:** every app build (`preBuild` of every variant) fills the placeholders with the merged
  domain properties (`domain.defaults.properties`, overridden by `domain.properties`; `main/branches.md`) and writes
  the result to `app/build/legal/COPYRIGHT`. The build output is ignored by git and is never committed. The task runs
  on every build, so the year is always current. The build fails when the template uses an unknown placeholder or a
  value is empty (`main/build-logic.md`). A new placeholder needs a value source added to build-logic and to this list
  in the same task.
- Settings → About shows "© <year> [COMPANY_NAME]. All rights reserved." (`about_copyright`), with the year of the
  build (generated into `:core:model` beside the legal documents' version) and `legalCompanyName` from the domain
  properties. Wording `TODO(legal-review)`.

### Licence enforcement (MUST)
- **Automated licence gate:** the AboutLibraries Gradle plugin (*Open-source licenses screen*), applied by `bdm.android.application`
  (`build-logic/convention/.../LicenceGate.kt`), runs in **strict mode** in `:app:prepareLibraryDefinitions<Variant>`
  (the quick check runs the release variant; every app build runs its own variant). Every library on the variant's
  runtime classpath, direct or transitive, must have an SPDX licence on the allow-list (`Apache-2.0`, `MIT`,
  `BSD-2-Clause`, `BSD-3-Clause`, `ISC`); any other or unidentified licence **fails the build**. Offline only: no
  remote licence or funding lookups. Implemented ahead of the licenses screen at the user's request (2026-10-04).
  - **Reviewed licences:** a licence whose metadata has no SPDX ID is allowed only for the libraries listed with its
    hash in `REVIEWED_LICENCES`, after its text was read and classified; `config/aboutlibraries/libraries/` holds the
    matching override, so the licenses screen shows the right licence. Current entry: SQLCipher
    (`net.zetetic:sqlcipher-android`), whose metadata only links to Zetetic's licence page; the Community Edition
    licence text is BSD-3-Clause (reviewed 2026-10-04). A changed licence gets a new hash and fails until reviewed.
    The licences of Google's review-card libraries are entered in the same list, under the approved exceptions
    (`main/approvals.md`, *Licence exceptions*); the licenses screen links to Google's pages.
  - The gate is never disabled or set to warn to get a build through; a failing dependency is replaced, or the user
    approves an exception, which is recorded below.
  - **Bundled native components:** the gate sees Maven metadata only. Zetetic requires attribution of the components
    built into SQLCipher (SQLite, OpenSSL and others); SQLCipher's entry on the licenses screen links to the licence
    page of Zetetic, which lists them with their licences. Any other library that bundles native code is checked the
    same way when it is added.
- **Version bumps** re-run the gate; a licence that changed between versions is reported to the user even when the
  new licence is allowed.
- **NOTICE files:** for every dependency that ships a `NOTICE` file (Apache-2.0 §4(d)), its attribution text is shown
  on the open-source licenses screen together with the licence text. The text comes from the library's own files
  (currently one: Jakarta Dependency Injection).
- **Software bill of materials (SBOM):** every release build produces a CycloneDX SBOM (all shipped components,
  versions, licences and hashes) in `app/build/outputs/sbom/release/bom.json`, which the user keeps with the release
  (`main/release.md`). It covers the release runtime classpath; a library that cannot be resolved fails it.
  `./gradlew :app:cyclonedxDirectBom` writes it without a release build.
  - Entries without a hash are our own modules, version lists (BOMs) and libraries that only point to their Android
    or JVM variant, which has its own entry with a hash. Without a licence are our own modules and SQLCipher, whose project file names none (its
    licence: `main/approvals.md`, *Reviewed licences*).

**Approved exceptions:** licences outside the allow-list are allowed only for the dependencies and scopes listed in
`main/approvals.md`, *Licence exceptions* (each approved individually by the user).

### Open-source licenses screen
Settings → About → **Open-source licenses** (`features/settings.md`) is a separate page listing every library and asset that
ships in the app. The Terms of Use refer to it (`legal/<lang>/terms_of_use.md`).
- **Data:** generated at build time by the AboutLibraries Gradle plugin (Apache-2.0, *Open-source licenses screen*) from the release
  runtime classpath, with `NOTICE` attributions, in strict mode (*Licence enforcement*).
  Nothing is fetched at runtime; the app has no network.
- **Assets** (fonts, icons, images) are not Maven dependencies, so they are added as manual entries in the
  AboutLibraries config, each with its licence text and required attribution (e.g., CC BY): a library file in
  `config/aboutlibraries/libraries/` and, when the licence text is specific to the asset (e.g., MIT with its copyright
  line), a licence file in `config/aboutlibraries/licenses/`. Current entries: Material Symbols (Apache-2.0) and
  Fluent UI Emoji (MIT, Microsoft's licence text).
- **Licence texts and links (decided by the user 2026-12-25):** the plugin fetches no texts, and none are downloaded
  for this page (`main/rejections.md`). The texts in `config/aboutlibraries/licenses/` are shown offline: the official
  Apache-2.0 text, shared by every Apache-2.0 library, and the Fluent UI Emoji MIT text. The licences of the other
  libraries (SQLCipher with its bundled components, Protocol Buffers inside DataStore) are links to their official
  pages. `TODO(legal-review)`: BSD-3-Clause asks for its copyright notice, conditions and disclaimer to be reproduced
  with a binary distribution; whether links are enough must be settled before the first release.
- **Trademark notices** are shown at the end of the page, below the list (currently the QR attribution,
  *Third-party names and logos* above).
- **UI:** our own Compose screens in `:feature:settings` using only the AboutLibraries data library (not its UI
  library), so the page follows the app theme, RTL and localization rules. List: name, version, licence name.
  Detail: the identifier, the project website, and each licence with its text or link. Links open outside the app via
  an intent; when no app can open one, a message offers to copy it. Names and texts are shown untranslated and left to
  right.
- Test and build-only dependencies do not ship, so they are not listed.
- Libraries added in a domain branch appear automatically. A branch lists its own assets (e.g., branding fonts) in
  `domain/<id>/aboutlibraries/`, with the same `libraries/` and `licenses/` folders as the common config; the build merges
  both. A file with the name of a common one fails the build, so a branch adds entries but never replaces them.

## Theming & branding
- Material 3 theme in `:core:ui`. Supports light and dark mode.
  - Settings → General → **Theme** (`features/settings.md`).
- **Dynamic colour (Material You): off by default** for consistent branding. A domain branch may enable it via `BrandConfig`.
- All brand-specific values live in **`BrandConfig`** (`:core:ui`: light and dark colour scheme, dynamic colour,
  typography, shapes, logo) and in the branding layers, which hold the app name and the launcher icon
  (`main/branches.md`, *Branding layers*).
  - The defaults of `BrandConfig` are the main app brand (master-owned, without a logo). A domain module that wants
    another look binds its own `BrandConfig` with Hilt and sets only what it changes; the master domain binds none.
  - The logo is shown beside the app name on the main page, in its own colours. A brand font is set for all text styles
    at once.
  Feature code never references brand colours or logos directly. Use `MaterialTheme` tokens only.
- Custom fonts must cover every supported script (`main/localization.md`). Otherwise use system fonts.
- Colours meet basic contrast in both themes (a visual-quality requirement, not an accessibility programme).
