# Approvals register (MUST)

Every individual approval the user has given for something the rules otherwise forbid or reserve to the user:
dependencies, licence and gate exceptions, permissions, external tools and changes to local settings. One row per
approval, with its date, scope and conditions. An approval covers exactly its row; anything beyond needs a new one.

- **Add** a row in the same task as the approval (CLAUDE.md §5). Never add a row without the user's explicit approval.
- **Change or withdraw** an approval only on the user's request: edit the row and say so in the *Scope* column with
  the date. Rows are not deleted while the approved item is in use.
- What goes here, into `main/rejections.md` or into an ADR: CLAUDE.md §5; origin of the rows dated before
  2026-10-05: `decisions/README.md`.

Current versions of all libraries are in `gradle/libs.versions.toml`; the versions below are those at approval.

## Dependencies
| Approved | Dependency (version at approval) | Licence | Ships | Purpose and conditions | Details |
|---|---|---|---|---|---|
| 2026-09-30 | Room 2.8.5 (`room-runtime`, `room-ktx`, `room-paging`, `room-compiler` via KSP, `room-testing`, Gradle plugin `androidx.room`) | Apache-2.0 | runtime only | `common.db`, `system.db`, `domain.db`, migrations, schema export | `main/branches.md` |
| 2026-09-30 | AndroidX SQLite 2.7.1 (`androidx.sqlite:sqlite`) | Apache-2.0 | yes | Required by SQLCipher's open-helper factory | `features/storage-encryption.md` |
| 2026-09-30 | SQLCipher for Android 4.19.1 (`net.zetetic:sqlcipher-android`) | BSD-3-Clause | yes | Encrypted databases. **Community Edition only** (2026-10-05): never another edition or a Zetetic-supplied binary | `features/storage-encryption.md`, *SQLCipher edition* |
| 2026-09-30 | Tink 1.23.0 (`com.google.crypto.tink:tink-android`; transitive Gson, JSR-305, Error Prone annotations) | Apache-2.0 | yes | File encryption (StreamingAead), secrets (AEAD). JSR-305 was recorded as BSD-3-Clause until 2026-12-25; its published project file (3.0.2) names Apache-2.0 | `features/storage-encryption.md` |
| 2026-09-30 | DataStore Preferences 1.2.1 | Apache-2.0 | yes | Settings, vault, storage state | `features/settings.md` |
| 2026-09-30 | WorkManager 2.12.0 (`work-runtime-ktx`, `work-testing`) | Apache-2.0 | runtime only | Not used and not in the build: replaced on 2026-12-24 (`main/rejections.md`) | `data/data-lifecycle.md` |
| 2026-09-30 | Paging 3.5.1 (`paging-runtime`, `paging-compose`, `paging-testing`) | Apache-2.0 | runtime only | Record lists, long selection lists | `main/robustness.md` |
| 2026-09-30 | Navigation Compose 2.10.2 | Apache-2.0 | yes | Single-activity navigation | `main/architecture.md`, *Navigation* |
| 2026-09-30 | zip4j 2.11.6 | Apache-2.0 | yes | AES-256 ZIP for exports and backups | `features/export.md` |
| 2026-09-30 | AboutLibraries 15.2.0 (`aboutlibraries-core`, Gradle plugin `com.mikepenz.aboutlibraries.plugin.android`) | Apache-2.0 | core only | Licenses screen data and the strict licence gate (plugin pulled forward 2026-10-04) | `main/architecture.md`, *Licence enforcement* |
| 2026-09-30 | Hilt 2.60.1 with KSP 2.3.12 | Apache-2.0 | Hilt runtime | Dependency injection | `main/build-logic.md` |
| 2026-09-30 | ktlint Gradle plugin 14.2.0 (`org.jlleitschuh.gradle.ktlint`), ktlint 1.8.0 | MIT | no | Formatting check | `main/build-logic.md` |
| 2026-09-30 | detekt **2.0.0-alpha.6** | Apache-2.0 | no | Static analysis. Pre-release approved because it is build-time only (detekt 1.x cannot run on the JDK 25 daemon); move to 2.0 stable when released | `main/build-logic.md` |
| 2026-09-30 | Kover 0.9.11 | Apache-2.0 | no | Coverage | `main/build-logic.md` |
| 2026-09-30 | Roborazzi 1.76.0, Robolectric 4.17 | Apache-2.0, MIT | no | Screenshot and JVM UI tests | `dev/testing.md` |
| 2026-10-01 | Kotlin serialization compiler plugin (`org.jetbrains.kotlin.plugin.serialization`, Kotlin's version) | Apache-2.0 | no (runtime `kotlinx-serialization-core` ships transitively) | Type-safe navigation routes | `main/architecture.md`, *Navigation* |
| 2026-10-02 | libphonenumber-android 9.0.40 (`io.michaelrocks`) | Apache-2.0 | yes | `PHONE_E164`, phone input control | `main/field-types.md`, *Normalized phone numbers* |
| 2026-10-02 | kotlinx-coroutines-core 1.11.0 (`org.jetbrains.kotlinx:kotlinx-coroutines-core`, `api` of `:core:model`) | Apache-2.0 | yes | `Flow` and `suspend` in the domain contracts | `main/architecture.md`, *Domain contracts* |
| 2026-10-02 | ZXing `core` 3.5.4 | Apache-2.0 | yes | QR and barcode decoding from photos | `features/scanned-codes.md`, *Capture and decoding* |
| 2026-10-02 | kotlinx-serialization-json 1.11.0 | Apache-2.0 | yes | Scanned-code JSON | `features/scanned-codes.md`, *Stored value* |
| 2026-10-05 | Google Play In-App Review (`com.google.android.play:review`, with `core-common`; 2.0.2 when checked), latest stable at implementation | Play Core SDK Terms of Service (proprietary, free) | yes | Requesting Google Play's review card only | `features/app-review.md` |
| 2026-10-05 | `com.google.android.gms:play-services-basement` 18.4.0, `com.google.android.gms:play-services-tasks` 18.2.0 | Android Software Development Kit License (proprietary, free) | yes | Only as dependencies of the In-App Review library | `features/app-review.md` |
| 2026-10-06 | AppCompat 1.8.0 (`androidx.appcompat:appcompat`) | Apache-2.0 | yes | Per-app language (`AppCompatDelegate`, `AppCompatActivity`), pulled forward from step 11 into step 6 | `main/localization.md` §3 |
| 2026-10-06 | Hilt Navigation Compose 1.4.0 (`androidx.hilt:hilt-navigation-compose`) | Apache-2.0 | yes | `hiltViewModel()` in feature screens (all `:feature:*` modules) | `main/architecture.md`, *Navigation* |
| 2026-12-24 | AndroidX Biometric 1.4.0 (`androidx.biometric:biometric`) with its AndroidX dependencies | Apache-2.0 | yes | Device authentication and App lock | `features/storage-encryption.md`, *Device authentication* |
| 2026-12-24 | CycloneDX Gradle plugin 3.6.1 (`org.cyclonedx.bom`) | Apache-2.0 | no (build only) | Bill of materials of every release build | `main/architecture.md`, *Licence enforcement* |
| 2026-12-25 | Hilt's testing library 2.60.1 (`com.google.dagger:hilt-android-testing`) | Apache-2.0 | no (test only) | Tests of the whole app without a device; postponed earlier the same day, then approved for step 14 | `dev/testing.md`, *Whole-app tests* |
| 2026-12-25 | Baseline profile tools: Gradle plugin `androidx.baselineprofile` and `androidx.benchmark:benchmark-macro-junit4` 1.5.0, `androidx.test.uiautomator:uiautomator` 2.4.1 | Apache-2.0 | no | Generating the baseline profiles on the user's device, in a module of its own | `main/robustness.md`, *Baseline profiles* |

## Licence exceptions
Licences outside the allow-list of the licence policy (`main/architecture.md`, *Licence policy*), each allowed only for
the listed dependency and scope; the strict licence gate enforces them (*Licence enforcement*).

| Approved | Dependency | Licence | Scope |
|---|---|---|---|
| 2026-09-30 | JUnit 4 (`junit:junit`, 4.13.2 at approval) | EPL-1.0 | Unit and instrumented tests only; never ships. Required by Robolectric, Roborazzi and AndroidX test. A general rule for all test tools was rejected in favour of this single exception |
| 2026-10-05 | Google Play In-App Review and its Play Core common module | Play Core SDK Terms of Service | Ships, for the review card only |
| 2026-10-05 | `play-services-basement`, `play-services-tasks` | Android Software Development Kit License | Ship only as dependencies of the In-App Review library |

**Reviewed licences** (metadata without an SPDX ID, classified after reading the text): SQLCipher
(`net.zetetic:sqlcipher-android`), Community Edition licence = BSD-3-Clause, reviewed 2026-10-04. A changed licence
text fails the gate until reviewed again.

## Rule and gate exceptions
| Approved | Rule | Exception | Enforced by |
|---|---|---|---|
| 2026-09-30 | No pre-release dependencies in release builds | detekt 2.0.0-alpha.6 (build-time only, never in an APK) | Review |
| 2026-10-05 | Banned SDKs: no Google Play services (`com.google.android.gms`) | `play-services-basement` and `play-services-tasks`, only while `com.google.android.play:review` is on the release classpath too | `DependencyCompliance.APPROVED_EXCEPTIONS` (`main/privacy-legal.md`, *Banned SDKs*) |
| 2026-12-25 | Stored data is encrypted while storage encryption is on (`features/storage-encryption.md`) | New diagnostics entries wait in a small unencrypted file while the keys cannot be used; allow-listed technical data only, never user data | `main/robustness.md`, *Local diagnostics log* |
| 2026-12-25 | No hardcoded user-facing text (`main/localization.md`) | The content of the diagnostics report is English in every app language; the page around it is translated | Review |
| 2026-10-07 | The "QR" naming rule (`features/scanned-codes.md`, *Naming and trademark*) | ZXing's API names in `ScanDecoder` and its test only; the allowed path moved with them from `:feature:capture` to `:core:media` (`decisions/0002-shared-media-module.md`), no other file | `TermCompliance.ALLOWED_FILES` |

## Permissions and manifest entries
- 2026-10-02: `RECORD_AUDIO`, requested only when the user taps Record (`features/capture.md`, *Audio*).
- 2026-10-07: `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`, foreground only, requested only when the user
  taps the button that takes a location's coordinates from the device; the app works with either precise or
  approximate access. Never `ACCESS_BACKGROUND_LOCATION`.
- The approved permissions and components of the merged manifest are listed with their reasons in
  `main/privacy-legal.md`, *Manifest gate*; that list is the record of those approvals.
- 2026-10-05: the manifest components added by the In-App Review library and its two Google Play services modules,
  as long as they are not exported (or only with a system permission) and add no permission. The exact entries, approved
  2026-12-24: the activity `PlayCoreDialogWrapperActivity` (not exported) and the version note
  `com.google.android.gms.version`; no permission.
- 2026-10-06: `androidx.appcompat.app.AppLocalesMetadataHolderService` (not exported, disabled, `autoStoreLocales`),
  which keeps the per-app language on Android 8–12 (`main/localization.md` §3).
- 2026-10-06: `androidx.core.content.FileProvider` (from AndroidX Core, already a dependency): not exported, with
  `grantUriPermissions`, its paths limited to `cacheDir/tmp/`; for the system camera (`TakePicture`) in capture
  (`features/capture.md`), later reused by sharing (`features/sharing.md`). On the manifest gate's list since
  2026-10-07.
- 2026-12-24: the same `FileProvider` also shares `cacheDir/export/`, and its authority is the documented
  `${applicationId}.fileprovider`; manifest `<queries>` for the messenger packages of `features/sharing.md` and for
  `mailto:`. No new permission.
- 2026-12-24: `USE_BIOMETRIC` and `USE_FINGERPRINT`, brought by AndroidX Biometric (`main/permissions.md`).
- 2026-12-24: the app's own `CleanupJobService`, a `JobService` for the retention cleanup (`data/data-lifecycle.md`,
  *Retention*). No new permission, not kept across a restart of the device.

## Tools, external services and supply chain
| Approved | What | Scope |
|---|---|---|
| 2026-12-23 | Recording screenshot baselines in cloud sessions, permanently | Images of new or intentionally changed screens only, each listed (`dev/testing.md`, *Screenshot tests*) |
| 2026-10-04 | Trusted PGP keys of the dependency verification (72 trusted, 13 ignored) | Each key after the owner check; a new trusted key needs a new approval (`main/architecture.md`, *Dependency verification*) |
| 2026-10-06 | Google's existing AndroidX keys also trusted for `androidx.appcompat`, `androidx.hilt`, and two more of them for `androidx.lifecycle` and `androidx.core` | Follows from the approval of AppCompat and Hilt Navigation Compose; no new key; the ignored keys and the disabled key servers unchanged |
| 2026-10-06 | Trusted PGP key `0FEC0969B1C54BD1E4AC835ED949A8E2F332C1CF` (Michael Rozumyanskiy, author of libphonenumber-android; owner checked on keyserver.ubuntu.com) | Only for `io.michaelrocks:libphonenumber-android` 9.0.40; the ignored keys and the disabled key servers unchanged |
| 2026-12-24 | Trusted PGP key `2A35D0FCBF518BC0F8EEBECA414FF73A7737AD60` (Srikanth Lingala, author of zip4j; owner checked on keys.openpgp.org, its email matches the project file) | Only for `net.lingala.zip4j`; the ignored keys and the disabled key servers unchanged |
| 2026-12-24 | Google's existing AndroidX keys also trusted for `androidx.biometric`, `androidx.fragment` and `androidx.activity` | Follows from the approval of AndroidX Biometric; no new key; the ignored keys and the disabled key servers unchanged |
| 2026-12-25 | Trusted PGP key `E04FCA076C716DA6773565EAC0E2EB10E7B60FAD` (Mike Penz, author of AboutLibraries; fetched from keyserver.ubuntu.com and added to the keyring by hand, because the key servers stay disabled) | Only for the group `com.mikepenz`; the ignored keys unchanged |
| 2026-12-25 | Trusted PGP keys `1D217F8475EEE9F19AB8DD6B793FD5751A0F0780` (Block Open Source Releases) and `A6D6C97108B8585F91B158748671A8DF71296252` (Jesse Wilson); names unconfirmed, from keyserver.ubuntu.com, keys.openpgp.org shows none | The first only for `com.squareup.wire` and `com.squareup.okio`, the second only for `com.squareup.moshi` and `com.squareup.okio`; needed only by the baseline profile generator |
| 2026-12-25 | Google's existing AndroidX keys also trusted for `androidx.baselineprofile`, `androidx.benchmark`, `androidx.test.uiautomator` and, one more of them, `androidx.tracing` | Follows from the approval of the baseline profile tools; no new key; the ignored keys and the disabled key servers unchanged |
| 2026-12-24 | Trusted PGP keys of the CycloneDX plugin's dependencies, each after the owner check: `DC61AE5DFD409C64F592AC1A6FD54E1F311B47E9` (OWASP CycloneDX) for `org.cyclonedx`; `5D283C23D9D9DC2D9C2130E6AADF2C18DCF95764` (Steve Springett, listed developer) for `com.github.package-url`; `28118C070CB22A0175A2E8D43D12CA2AC19F3181` (Tatu Saloranta, author of Jackson and Woodstox) for `com.fasterxml` and its groups and `org.codehaus.woodstox`; `AEB1E1AEC035C66FA39589D13EFC46EE83C40224` (Steve Hu, listed developer) for `com.networknt`; `B18679A17A21DE79FF9DE8B0636D10E7975B6E6F` (ethlo, the publisher's domain) for `com.ethlo.time`; `F4DD59C90148BDC52BEB90A4530AA5F25C25011F` (Gary Gregory, Apache Commons) for `commons-codec`; `6A814B1F869C2BBEAB7CB7271A2A1C94BDE89688` (Michael Osipov, Apache Maven) and `F3D15B8FF9902805DE4BE6B18DC6F3D0ABDBD017` (subkey of Tamás Cservenák, Apache Maven) for `org.codehaus.plexus`; `D5F46BC0B86AF5DC56DF58F05E975CB00C643DBF` (Xiaoming Jia, Google Guice, named in the key and in the public `pgp-keys-map` list) for `com.google.inject`; Maven's existing key `88BE34F94BDB2B5357044E2E3A387D43964143E3` also for `org.apache.maven` and `org.apache.maven.resolver` | Only for the named groups, build only. For one parent project file each: `EC86F41279F2EC8FFD2F54906CCC36CC6C69FC17` (Gregory Kick, Google), Gary Gregory's key, `FA77DCFEF2EE6EB2DEBEDD2C012579464D01C06A` (Hervé Boutemy, Apache Maven), `716EE302674CDBB2E660E1B44DB5EA09F2E3C800` (Olivier Lamy, Jetty), `147B691A19097624902F4EA9689CBE64F4BC997F` (Szczepan Faber, Mockito). The plugin itself is unsigned and verified by checksum; the ignored keys and the disabled key servers unchanged |
| 2026-10-05 | OSV-Scanner, run by Claude Code before every release build | Sends only package names and versions to `osv.dev`; installed by the user, never by Claude Code (`main/scanning.md`) |
| 2026-10-19 | Downloading the Fluent UI Emoji SVGs (Flat and High Contrast) and their `LICENSE` from `github.com/microsoft/fluentui-emoji` (MIT), into the scratchpad, and converting them to vector drawables with Claude Code's own script; with the same consent the Material Symbol "filter_list" SVG (`google/material-design-icons`, Apache-2.0) and the official Apache-2.0 text (apache.org) for the licence data | Only the icons the UI uses (`main/ui.md`, *Icons*), each with its source noted; every icon set and licence text entered in the licence data in the same task (`main/architecture.md`, *Open-source licenses screen*) |
| 2026-10-22 | Downloading further icons of the approved icon sets (Fluent UI Emoji, Material Symbols) into the scratchpad and converting them to vector drawables, whenever the UI needs a new motif (first: the Fluent "Wastebasket" for Delete) | Only from the sets and sources of the 2026-10-19 entry, only icons the UI uses, same rules for the source note and the licence data; another icon set needs a new approval |
| 2026-10-05 | ScanCode Toolkit, run by Claude Code before every release build | Runs locally; nothing leaves the computer; installed by the user (`main/scanning.md`) |
| 2026-12-25 | The release build runs OSV-Scanner and ScanCode Toolkit itself | Only the release artifact tasks and `:app:runReleaseScans`; the conditions of the two entries of 2026-10-05 stay; SCANOSS not included (`main/scanning.md`) |

## Repository and local settings
| Approved | What | Scope |
|---|---|---|
| 2026-12-25 | Creating the files `LICENSE` and `README.md` in the repository root, outside `src/`; the README may repeat a short feature list for external reviewers, although `product.md` is its home | Those two files only, in the session of 2026-12-25 only; later changes outside `src/` need a new approval |
| 2026-10-02 | `git rm --cached domain.defaults.properties` | That file only (`dev/git.md`) |
| 2026-10-05 | `git config core.hooksPath src/tools/git-hooks` | The only git setting Claude Code may change, with the user's agreement each time; since 2026-12-23 without asking in cloud sessions (`dev/git.md`, *Pre-commit hook*) |
| 2026-10-07 | `supportedLanguages` in the local `domain.defaults.properties` set to the template's full list of target languages | That key only; no other value of the file read, printed or changed |
| 2026-10-07 | Reading outside the repository: the allow-list of paths in CLAUDE.md §1 (*Reading is limited to this list*) | Exactly those paths; `./notes/` never; anything else only after asking |
| 2026-12-23 | Hosting the repository in a private GitHub repository owned by the publisher | Private only; access only for the publisher and Claude Code's cloud sessions; no other collaborators while the history still holds the publisher's details (`dev/git.md`, *Sharing the repository*) |
| 2026-12-23 | Cloud setup script installing a JDK and the Android SDK into the cloud container, creating `domain.defaults.properties` as a copy of the template and enabling the pre-commit hook | Cloud containers only; sample values only, never the publisher's details; nothing installed on the user's computer (`dev/local-environment.md`, *Cloud sessions*) |
| 2026-12-23 | Google's mirror of Maven Central as the download source in cloud containers | Cloud containers only, never local or release builds; dependency verification stays on (`dev/local-environment.md`, *Maven Central mirror*) |
| 2026-12-23 | In cloud sessions: creating a task branch from another task branch, with its pull request into that task branch | Only when the user directly says so for the task and names the task branch (`dev/git.md`, *Cloud sessions*) |
| 2026-12-23 | In cloud sessions: creating a task branch, staging and committing its own changes, pushing it, and opening a pull request into its base branch | Cloud sessions only; never merging, approving, force-pushing, amending, or deleting branches; local sessions unchanged (`dev/git.md`, *Cloud sessions*) |
