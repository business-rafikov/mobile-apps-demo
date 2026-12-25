# Privacy & legal baseline (MUST)

The app's privacy posture is its main legal protection. Preserve it.

## No data leaves the device except by explicit user action
- No network access: the `INTERNET` permission and every other permission rule are in `main/permissions.md`.
- **NEVER** add analytics, crash reporting, ads, attribution or any SDK that transmits data without explicit user
  approval. Approval also requires updating the privacy policy and the Play Data Safety answers.
- Field diagnostics use the **local** error log (`main/robustness.md`), exported only by the user.
- The *Manifest gate* and *Banned SDKs* below enforce these rules in every quick check and before every release
  artifact.

## Manifest gate (MUST)
`./gradlew :app:checkReleaseCompliance` (part of the quick check, and a dependency of `assembleRelease`,
`bundleRelease` and the packaging tasks) checks the **merged release manifest** (`checkReleaseManifestCompliance`):
- **Permissions:** forbidden permissions fail with the rule that forbids them, and every other permission must be
  declared in `main/permissions.md` (*Forbidden*, *Declared permissions*).
- **Every component** (activity, service, receiver, provider) must be on the approved list below; anything a library
  adds through manifest merging fails the build until the user approves it.
- **Application settings:** `android:allowBackup="false"`, `android:fullBackupContent="false"` and
  `android:dataExtractionRules` present (`features/storage-encryption.md`, *Leak prevention*); the release build is
  not debuggable.
- **Exported components:** only the approved ones below may be exported, each with its required permission; every
  other component must be `android:exported="false"`. An exported provider, service or receiver without a protecting
  permission can be started by any app.
- Approving an entry is a decision of the user: add it to the lists in
  `build-logic/settings-plugin/.../compliance/ManifestCompliance.kt` and to the table below (components) or to
  `main/permissions.md` (permissions) in the same task, and check whether the privacy policy, the Data Safety notes
  or the Play permission declarations change.

| Approved | Kind | Why |
|---|---|---|
| `com.businessdatamanager.MainActivity` | activity | The single activity; exported (launcher), no permission |
| `androidx.startup.InitializationProvider` | provider | AndroidX App Startup (used by AndroidX libraries) |
| `androidx.room.MultiInstanceInvalidationService` | service | Room; not exported |
| `androidx.profileinstaller.ProfileInstallReceiver` | receiver | Baseline-profile installation by the Play Store and adb; exported, protected by `android.permission.DUMP` (system only) |
| `androidx.appcompat.app.AppLocalesMetadataHolderService` | service | AppCompat's storage of the per-app language on Android 8–12 (`main/localization.md` §3); disabled, not exported |
| `androidx.core.content.FileProvider` | provider | Temp files for the system camera in `cacheDir/tmp/` (`features/capture.md`) and export files in `cacheDir/export/` (`features/sharing.md`), no other folder; not exported, grants per request |
| `com.businessdatamanager.CleanupJobService` | service | Retention cleanup while the app is closed (`data/data-lifecycle.md`, *Retention*); not exported, protected by `android.permission.BIND_JOB_SERVICE` (system only) |
| `com.google.android.play.core.common.PlayCoreDialogWrapperActivity` | activity | The window of Google Play's review card (`features/app-review.md`); not exported |

## Repository gates (MUST)
`./gradlew checkSourceCompliance` (part of the quick check) checks every file git would commit (tracked files plus new,
not ignored ones), with `build-logic/settings-plugin/.../compliance/SourceCompliance.kt`. Its messages never contain the
values it found.
- **Publisher details:** the real values of `supportEmail`, `legalCompanyName`, `legalCompanyAddress`,
  `developerWhatsapp` and `developerTelegram` from the local `domain.defaults.properties` (values that differ from the
  template, at least 5 characters) appear in no committable file (`dev/local-environment.md`).
- **Secrets:** no keystore or key files (`.jks`, `.keystore`, `.p12`, `.pfx`), private keys, signing passwords, or
  API keys and tokens (Google, AWS, GitHub, Slack, generic `api_key=`/`secret_token=` values) in committable files.
- **Logging:** no `android.util.Log`, `println`/`print`, `printStackTrace` or `System.out`/`System.err` in production
  Kotlin code (`app`, `core/*`, `feature/*`, `domain/*`, `src/main`); diagnostics go through `:core:diagnostics` only
  (*Logging* below). A justified line carries `// log-safe: <reason>`.
- **Dependency verification:** in `gradle/verification-metadata.xml`, verification is on, key servers are off, no key
  is both ignored and trusted, and every trusted key has a full fingerprint and a group (`DependencyVerification.kt`;
  `main/architecture.md`, *Dependency policy*).
- **Gradle wrapper:** `gradle/wrapper/gradle-wrapper.jar` matches its pinned SHA-256 (`main/architecture.md`,
  *Dependency policy*).
- **Data inventory:** every table of the latest committed Room schema of each database, and every DataStore file
  opened by production code (written as "DataStore `<name>`"), appears in *Data inventory* below. A DataStore file
  name must be a string literal or a `const val`, so the check can always resolve it; anything else fails.
- **Schema documentation:** the latest committed Room schema of each database matches its schema document
  (`data/common-db.md`, `data/system-db.md`, `domain/domain-db.md`): every table has a section headed with its name in
  backticks and a column table with *SQLite* and *Null* columns, and every column has a row with the same storage
  class and nullability. Tables and columns marked "not implemented yet" may exist in the document only. A database
  without a mapped document fails.
- **Duplicated documentation:** no two documents in `claude/` (legal texts excepted) share a prose passage of 12 or
  more words; tables, code blocks, headings and link text are ignored (CLAUDE.md §1, *Single source of truth*).
- The check needs git; it reads the file list with `git ls-files --cached --others --exclude-standard` only.

## Banned SDKs (MUST)
`checkReleaseDependencyCompliance` (part of `:app:checkReleaseCompliance`) fails when the release runtime classpath,
direct or transitive, contains:
- data-transmitting SDKs: analytics, crash reporting, ads, attribution, push messaging (e.g., Firebase, Crashlytics,
  Sentry, Bugsnag, Facebook SDK, AppsFlyer, Adjust, Amplitude, Mixpanel, Segment, OneSignal, ad networks);
- Google Play services and ML Kit;
- network clients (OkHttp, Retrofit, Ktor, Volley, Cronet);
- bundled audio, video or image codecs (FFmpeg, Opus, FDK-AAC, LAME, Media3 decoder extensions; `features/capture.md`, *Audio*).

**Approved exception:** `com.google.android.gms:play-services-basement` and `play-services-tasks`, only while Google
Play's In-App Review library is on the classpath too (`main/approvals.md`, *Rule and gate exceptions*). Every other Google Play services module stays banned.

The list is in `build-logic/settings-plugin/.../compliance/DependencyCompliance.kt`. It is a safety net, not the
policy: a library that is not on it still needs the user's approval and the licence gate (`main/architecture.md`).
**NEVER** remove an entry or bypass the check to get a build through.

### SQLCipher edition gate (MUST)
Enforces the SQLCipher Community Edition rule (`features/storage-encryption.md`, *SQLCipher edition*) with
`:app:checkSqlCipherEdition`, a part of `:app:checkReleaseCompliance`, so the quick check and every release artifact
run it.
- It fails when any runtime classpath of the app, direct or transitive, contains a SQLCipher artifact other than
  `net.zetetic:sqlcipher-android` (any other `net.zetetic` artifact, including the deprecated
  `android-database-sqlcipher`), or a file or local-repository dependency (AAR, JAR or native library) that
  provides SQLCipher.
- Its messages name the offending artifact and this section; like every gate, it is never bypassed or weakened
  (CLAUDE.md §2).

## Logging
- **NEVER** log record contents, photos, audio clips, passwords, keys, or file paths/names containing user data.
- Use the project's logging wrapper. Debug logging is stripped from release builds (R8 rules). Platform logging and
  console output in production code fail `checkSourceCompliance` (*Repository gates*).
- Exception messages can contain user input. Never log `exception.message` from parsing or validation of user data.

## Data inventory (MUST)
Every category of data the app stores, in one place. Any task that adds, removes or changes stored data updates this
table in the same task, together with the schema documents, the privacy policy table (`legal/<lang>/privacy_policy.md`,
section 3) and the Data Safety notes (`main/release.md`). Before every release (release checklist,
`main/release.md`) and in the legal audit (`dev/build-sequence.md`, step 18), the table is compared with the schemas,
the privacy policy and the Data Safety answers. Nothing leaves the device except by the user's export, sharing,
backup or diagnostics report, so for the Play Data Safety form nothing is "collected" or "shared" by the developer.

| Data | Stored in | Personal data | Encrypted when "Encrypt stored data" is on | Lifecycle | Privacy policy row |
|---|---|---|---|---|---|
| Domain items (records) | domain database `items` (`domain/domain-db.md`) | Depends on the domain's fields (`sensitive`) | yes | `data/data-lifecycle.md` | Business records |
| Photos | `common.db` `photos` + files | May show people | yes | `data/common-db.md`, *Lifecycle* | Photos |
| Audio clips | `common.db` `audio` + files | Voices | yes | `data/common-db.md`, *Lifecycle* | Audio |
| QR and barcode text | domain database (`QR`, `BARCODE` fields) | QR: possibly secrets | yes | with the item | QR / barcode |
| Contacts (with their groups, their links to tasks and items, and the lookup key of a phone contact they were copied from) | `common.db` `contacts`, `groups`, `contact_groups`, `task_contacts`, `item_contacts` | **yes** (other people) | yes | `data/common-db.md`, *Lifecycle* | Contacts |
| Tasks | `common.db` `tasks` (+ photos, audio), `task_items` | Free text, assignee | yes | `data/common-db.md`, *Lifecycle* | Tasks |
| Locations (coordinates show where the user was; links to items, tasks, contacts and categories) | `common.db` `locations`, `location_coordinates` (+ photos), `item_locations`, `task_locations`, `location_contacts`, `location_categories` | **yes** (coordinates) | yes | `data/common-db.md`, *Lifecycle* | Locations |
| Categories, item categories | `common.db` `categories`, `item_categories` | no | yes | `data/common-db.md`, *Lifecycle* | Categories |
| Drafts | `common.db` `drafts` | As their owner | yes | `data/common-db.md`, *Lifecycle* | Drafts |
| Settings (incl. region format, currency, security and App lock settings, default email recipient and subject, encryption consent date, recent phone countries, times of the last retention cleanup and of the last backup or closed backup reminder) | DataStore `settings` | Only the default email recipient, if the user enters one | no | `data/data-lifecycle.md`, *Delete all data* | App settings |
| Storage encryption state (whether the files on disk are encrypted; the step of a running migration; a confirmed "Delete all data" that is not finished) | DataStore `storage`, and its copy in DataStore `storage_copy` | no | no | `features/storage-encryption.md`, *Implementation (`:core:data`)* | – (technical) |
| Mark that the databases may be damaged (an empty file) | `noBackupFilesDir/databases_damaged` | no | – | `main/robustness.md`, *Damaged databases* | – (technical) |
| App language (only an explicit choice; "System default" stores nothing) | the system's per-app language setting (Android 13+), AppCompat's locale file in app storage (8–12) | no | no | Until changed in Settings or the app is uninstalled | App settings |
| Saved export password | DataStore `vault` (Tink AEAD) | secret | always | `features/storage-encryption.md`, `features/export.md` | Saved export password |
| Keys | `noBackupFilesDir/crypto/` (Keystore-wrapped) | no | always | `features/storage-encryption.md` | – (technical) |
| Terms acceptance | `system.db` `terms_acceptance` | no (version, language, time) | never | `data/system-db.md`, *Lifecycle* | Acceptance record |
| Export and sharing logs | `system.db` `export_log`, `sharing_log` | no | never | `data/system-db.md`, *Lifecycle* | Export / sharing log |
| Diagnostics log | local log (`main/robustness.md`) | no (allow-list) | yes, except entries recorded while the keys cannot be used | `main/robustness.md` | Diagnostics log |
| Storage usage history (daily sizes, date of the last check) | DataStore `settings` (`main/robustness.md`) | no | – | `main/robustness.md` | – (technical) |
| Temporary files (also finished backups, and the copy of a backup being restored) | `cacheDir/tmp/`, `cacheDir/export/` | As their content | – | `features/storage-encryption.md`, *Leak prevention* | – (technical) |

## Data minimisation
- **Country for the language list:** the language list reads the user's country (system locale region, else the SIM
  or mobile network country, no permission) only to suggest that country's languages (`main/localization.md` §3). It
  is never stored, logged or sent, so it is not in the data inventory.
- Collect only the fields defined in the active `DomainConfig`, plus the common data every domain app has
  (`data/common-db.md`): contacts, tasks, categories and locations.
- **The device's position** is read only while the user waits for it, and the user can choose an approximate one
  (`features/locations.md`, *Coordinates*).
- **Contacts** are personal data of other people (names, phone numbers, messenger IDs), and task assignees point to
  them. They stay on the device, are never logged, and are covered by the privacy policy and the user's
  responsibility for data about other people (`legal/<lang>/privacy_policy.md`).
- Photos may contain third-party personal data. Store only what the user captures, and never analyse images beyond
  what a feature requires (on-device only).
- **EXIF stripping** is mandatory for every stored photo (`features/capture.md`).
- **QR and barcodes:** the picture is never stored, and the content is never logged or acted on by common code
  (`features/scanned-codes.md`, *Privacy*).
- Audio clips may contain the voices of other people. Record only when the user taps Record, show a visible recording
  indicator, never record in the background, and never analyse or transcribe audio. **Metadata stripping** (re-encoding)
  is mandatory for every stored clip, except the artist and copyright tags, which are kept (`features/capture.md`).
- **Permissions:** as few as possible (`main/permissions.md`).

## Adults only
- First-launch onboarding (`:feature:onboarding`) starts with the **language selection** screen (`main/localization.md`
  §3), so that the following screens and legal texts are shown in the chosen language, and the country and currency
  (same section). It then MUST require the user to:
  1. Confirm they are **18 or older** (yes/no attestation; **do not** collect a date of birth).
  2. Accept the Terms of Use and Privacy Policy.
- After that, onboarding shows the storage-encryption notice (informational, `features/storage-encryption.md`).
- **Implementation (`:feature:onboarding`):** `OnboardingGate` stands in front of the app shell until the current
  `LEGAL_DOCS_VERSION` is accepted (`main/legal-texts.md`). Its progress survives process death and the recreation
  after a language change.
  - Answering **No** to the 18+ question shows an "adults only" screen with **Close app** and **Back** (to the
    question); nothing is stored.
  - **Accept** is enabled only after each document (terms, privacy policy, and the domain addendum if the domain
    has one) was opened in full-screen view. Accepting stores the row in `terms_acceptance`, with the language the
    documents were shown in.
  - **Re-acceptance** of updated documents shows only the terms screen (no language screen, no 18+ question, no
    encryption notice); the earlier 18+ confirmation stands, so the new row also stores it as confirmed.
  - The encryption notice comes right after the acceptance; if the app is closed in between, it is not shown again
    (encryption stays available on the Security page).
- Acceptance and re-acceptance of the legal documents: `main/legal-texts.md`, *Versioning & acceptance*.
- Play Console: target audience **18+ only**, not in Designed for Families (release step, `main/release.md`).

## Legal documents
Files, placeholders, versioning, acceptance, translation, markers and rendering of the legal texts:
`main/legal-texts.md` (**read it before changing them**). This section lists only what the texts must cover.
**Whenever app behaviour changes in a way these texts describe** (data handled, sharing, encryption, retention,
diagnostics, permissions), update the English texts in the same task and flag the change to the user; translations
follow `main/legal-texts.md`.

- **`privacy_policy.md`** must cover:
  - local-only processing, with no developer access to data
  - camera and photo use, EXIF removal
  - microphone and audio use (recording only on request, picked audio files), audio metadata removal (artist and
    copyright kept)
  - reading QRs from pictures on the device; the picture is not kept, only the decoded text
  - optional storage encryption
  - user-initiated sharing to third-party apps (email, WhatsApp, Telegram) and that their policies then apply
  - optional export and sharing encryption and the remembered password
  - backup and restore, with optional backup encryption
  - that no encryption is used until the user turns on "Allow encryption" and confirms its legal consequences
  - the device's position: only on request, precise or approximate, stored on the device only
  - contacts, tasks, categories and locations (common data of every domain app); contacts are personal data of other people
  - the retention settings and delete-all
  - the local diagnostics log and its manual export
  - adults only
  - controller/contact details `TODO(legal-review)`
- **`terms_of_use.md`** (EULA) must cover:
  - licence grant
  - **disclaimer and limitation of liability for calculation results** ("for informational purposes; verify before
    relying on them for tax, invoicing or accounting")
  - the user's responsibility for data they collect and share, and for compliance with record-keeping and data-protection laws
  - the app is not certified accounting, tax or fiscal software
  - the prohibition on taking, recording, importing, storing or sharing photos, audio or other content the user has
    no rights to (third-party copyright, photos or recordings of people without a required consent)
  - the prohibition on illegal content, nudity, pornography or sexually explicit content, and privacy violations, in
    any form, even where local law allows it and no copyright issue exists. The app never scans content to enforce
    this (data minimisation above); breach is handled under the terms (termination, indemnity)
  - stored photos and audio clips are converted to lossy formats: they are copies, not the original files (audio keeps
    only the artist and copyright tags)
  - governing law `TODO(legal-review)`

## In-app notices
- **Pre-export notice:** before **every** unencrypted export, show a notice until the user ticks
  "Don't show again"; Settings turns it on again (decided 2026-12-24). It says:
  - the file leaves the app's protection
  - the user is responsible for the recipient and the channel
  - personal data sent via messengers or email may be subject to data-protection law
- **Legally relevant texts (MUST):** the following texts are legally relevant. They are always fully localized, never
  left in English in a shipped language, and their final wording is part of the legal review. Their content is
  specified only in the document named:
  - the 18+ confirmation and the onboarding screens (*Adults only*);
  - the pre-export notice (above);
  - the encryption-law warning and the "Allow encryption" confirmation dialog (`features/storage-encryption.md`,
    *Legal warning about encryption laws*, *Allow encryption*);
  - the onboarding encryption notice and the other encryption notices (`features/storage-encryption.md`);
  - the key-loss and key-recovery texts (`features/storage-encryption.md`, *Encrypted-data cleanup*);
  - the retention warnings and the "Delete all data" texts (`data/data-lifecycle.md`), and export password guidance (`features/export.md`).

## Encryption & export control
- Use only standard algorithms and libraries: Android Keystore, Tink, SQLCipher, zip4j (AES-GCM, AES-256).
  **NEVER** implement custom cryptography.
- **Encryption inventory:** every algorithm, library and purpose is documented where it is used, and must stay
  complete there. Together these files are the inventory used for the mass-market export-control classification
  (US EAR) and for questions about encryption-restricted countries at release:
  - `features/storage-encryption.md`: Keystore master key (AES-256-GCM, StrongBox when available), data key (256-bit,
    wrapped by the master key), SQLCipher databases, Tink `StreamingAead` (AES256_GCM_HKDF_4KB) for photo and audio
    files, Tink AEAD (AES256_GCM) for secrets in DataStore; keysets wrapped by the master key (*Implementation*)
  - `features/export.md`: zip4j AES-256 encrypted ZIP for exports; `data/data-lifecycle.md`: the same for backups
  - `main/approvals.md`: library versions and licences
