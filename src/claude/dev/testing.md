# Testing

Commands are listed in CLAUDE.md §4. The quick check runs after every change.

## Unit tests (JVM)
- **Each domain's calculations:** ≥ 95% line coverage, including edge cases (`features/calculations.md`).
- **Exporters** (with fake export sources, never a real domain; `features/export.md`):
  - golden-file tests for CSV, TXT and XLSX XML parts
  - formula-injection cases
  - BOM, delimiters, leading zeros, non-ASCII text
  - percent cells (fraction value and number format per scale), boolean "Yes" / "No" / "Not set" and Machine (ISO)
    `true` / `false` / empty, one column per `MULTI_CHOICE` option
  - photo and audio ZIP packaging
  - large streamed exports with a memory ceiling
- **Localization:** formatting and parsing round-trips for the locale set in `main/localization.md`, plural completeness,
  export golden files per export language × format region, and the string-file layout checks (`main/localization.md`,
  section 4.4; `checkStringResources`, rules tested in `build-logic/settings-plugin/src/test`).
- **Crypto and settings logic:** password vault, key-state handling (with fakes), retention date math, the app
  currency (default from the system region, none when the region has no currency, stored choice, invalid stored
  codes fall back to the default).
  - `:core:crypto` JVM tests use `FakeMasterKey` (in-memory Tink AEAD; `invalidate()` simulates
    `KeyPermanentlyInvalidatedException`): no keys without consent, round trips of all three keys, keys surviving a
    restart, no plaintext key on disk, `INVALIDATED` and `CORRUPT` detection (damaged, missing or swapped files),
    interrupted generation discarded, no silent replacement of keys needing recovery, `deleteKeys()`, atomic writes,
    diagnostics codes only; vault round trip, no plaintext stored, forget, refusal without keys, unreadable entries.
  - Failures of the Keystore: `KeystoreMappingTest` (which platform errors mean a lost key), `KeyManagerTest` and
    `PasswordVaultTest` (nothing is lost while it fails for now; a damaged file). `StorageStateTest`: a damaged state of
    the stored files comes back from its copy or from the databases. `StoredDataCheckTest`: a damaged database is kept,
    and damaged content is searched for only once it is suspected.
  - The real Keystore is covered by the instrumented `KeystoreKeyManagerTest` (run only when the user asks).
- **Common data** (`:core:data`, Robolectric with an in-memory `common.db` and real Tink file encryption): photo and
  audio services (order, limits, durations, reorder, deletes with dense positions, files and folders removed,
  encrypted files unreadable on disk and bound to their ID, source file left to the caller), logs (link and
  `SET NULL` on delete, retention deletes, validation of every input, unknown keys as `other`, chooser picks of known
  messengers), terms-acceptance history, contacts (validation of every messenger column, the number of assigned
  tasks, assignee cleared on delete), tasks (validation, keys with fallbacks, money as exact text, task limits for
  photos and clips, deleting attachments and draft with the task, expired-task deletes), categories (two-level rule,
  delete impact, cascade to sub-categories and links), item categories, drafts, locations (exact
  coordinates, ranges and limits, links kept or removed on delete), orphan sweep (gone items, tasks and locations,
  category links and drafts of gone items, old orphan files removed, young files kept), and
  the encrypted-data cleanup (when recovery is needed, full cleanup of encrypted storage, plain storage losing only
  encrypted attachments, repeated runs, the domain database closed first). The terms acceptance in `system.db` survives the cleanup. Instrumented: `CommonDatabaseMigrationTest` and
  `SystemDatabaseMigrationTest` (every committed schema) and `EncryptedCommonDatabaseTest` (SQLCipher round trip, no
  plain header).
- **Record store, photo and audio services:** the domain's record-store contract, and the photo and audio services'
  delete, count and duration limits and orphan sweep, with fakes for the other side.
  - Master domain (`:domain:master`, Robolectric with an in-memory `domain.db`): `MasterRecordStoreTest` (round trip
    of every field type, update, rejected records, keyset paging without gaps or duplicates on equal creation times,
    every sort order paged without gaps or duplicates and read from an index without sorting, the title order of German and Swedish with keys rebuilt for a
    new locale, the `enabled` filter including Not set, search in title and description with and without diacritic
    folding, combined search, filter and sort, rejected sort options, filters, filter values and foreign page keys,
    deletes returning only deleted IDs, expiry by creation time, ID sets
    larger than one query chunk, lists restricted to large ID sets, `observe`) and `MasterBackupTest` (round trip over several dump pages, replace,
    merge by `updated_at` with ties, rollback on an invalid item, malformed dumps, newer dump versions).
    Instrumented: `MasterDatabaseMigrationTest` (every committed schema).
- **Onboarding and legal texts:** `OnboardingViewModelTest` (Robolectric: every first-launch screen in order, the
  "adults only" path, the confirmation time of "Allow encryption", re-acceptance with the terms only, nothing shown
  for a current acceptance, progress restored after recreation); `OnboardingScreenshotTest` (language, country and currency, 18+, terms and
  encryption notice in light, dark, RTL and at font scale 2); `LegalMarkdownTest` and `AppLanguagesTest` in
  `:core:ui`; `RegionPickersTest` in `:core:ui` (formatting locale, country and currency lists and their search);
  `EmptyStorageEncryptionTest` in `:core:data`; `LegalDocumentsTest` in `build-logic`.
- **Field types:** `PHONE_E164` parsing, validation and formatting (default region from the field and from the
  locale, invalid numbers); three-state `BOOLEAN`; `MULTI_CHOICE` column expansion; every `MSG_*` type with valid
  and invalid usernames at each length and character boundary, phone/username detection, `@` removal, lowercase
  normalization and profile-link extraction; scanned-code JSON (`ScanJson`: keys, exact round trip, Base64 bytes,
  rejected shapes and unknown formats, e.g. ZXing's name for QRs, which is never stored), `QR` and `BARCODE` validation limits and allowed formats,
  `BARCODE` text and format columns, no `QR` export columns, `QR_NOT_SENSITIVE`, `INVALID_BARCODE_FORMATS` and
  duplicate export columns in the checker (`main/field-types.md`); filter and search field types in the checker;
  `SearchFoldingTest` (case, compatibility forms, diacritics).
- **Capture** (`:feature:capture`): `CaptureViewModelTest` (Robolectric with fakes: validation and save, canonical
  values, failed saves, double taps, process death, drafts written canonically after the quiet time and resumed in
  another language, the draft written before the first photo, discarding photos and drafts, minimum photo count, the
  photo limit message, codes read with the camera and the temp file deleted, reordering); `CaptureScreenshotTest`
  (every control kind, photos and clips, recording, errors and the resume offer, in light, dark, RTL and at font scale
  2).
- **Main page** (`:feature:home`): `HomeScreenshotTest` (the main page in both icon styles, in light, dark, RTL and at
  font scale 2, and the placeholder of a section without screens). `SectionNamesTest` (`:core:ui`, JVM): common names
  without renames, a domain's renames of a section and of New item, one name and icon per section, the main sections.
  The Icon style default and its fallback for an unknown stored value: `DataStoreSettingsRepositoryTest`.
- **Media** (`:core:media`): `AudioTagsTest` (JVM: ID3v2, Ogg Vorbis and Opus across pages, FLAC and MPEG-4 copyright
  tags, damaged files and invented comment counts, MPEG-4 tags written with chunk offsets shifted or kept). Instrumented: `MediaPipelineTest` (real
  platform codecs: photo turned, resized and stripped of EXIF; audio re-encoded to mono AAC with its copyright kept;
  too-long clips rejected).
- **Records** (`:feature:records`): `RecordPagingSourceTest` (JVM with Paging's `TestPager`: pages follow the store's
  cursor to the last page, storage errors become the error state); `RecordListViewModelTest` (Robolectric: the
  default query in the formatting locale, sort, filters and search becoming the query after the search delay, the
  diacritic setting, clearing, controls restored after process death); `RecordListScreenshotTest` (records with the
  controls closed, the empty state, a narrowed list with its controls open, no match, a domain without controls and the
  filter form, in light, dark, RTL and at font scale 2). `ItemFilterServiceTest` (`:core:data`): each kind alone, kinds
  combined, sub-categories, the result following changed links. `FieldValueTextTest` (`:core:ui`, Robolectric): numbers, percent,
  money with the currency's fraction digits, choice labels, Yes / No, dates and phone numbers kept left to right.
- **Screens before the app opens** (`:app`): `StartupScreenshotTest` (key recovery, encryption progress and failures,
  failed deletion, damaged data; light, dark, RTL, `en-XA`, font scale 2), `KeyRecoveryScreenTest` (nothing is deleted without the
  checkbox and the second confirmation, the restore choice, retrying, all controls off while deleting).
- **Review card** (`:app`): `ReviewPromptTest` (the waiting time, once per run, no card over another screen, a Google Play
  that is missing, disabled, outdated, failing or never answering, and the real library on a device without it).
- **Shared record form** (`:core:forms`, Robolectric with fakes): `RecordFormViewModelTest` (load, validation, save with
  the named lists, drafts and resuming, discarding, delete, a created contact selected in the list that asked, a missing camera or file app).
- **Tasks** (`:feature:tasks`): `TasksTest` (field conversion, list order and filter, hidden done tasks);
  `TasksScreenshotTest` (list, empty and no-match states, new and existing form, delete dialog, in light, dark, RTL and
  at font scale 2).
- **Locations** (`:feature:locations`): `LocationsTest` (list order and filter, coordinates in drafts, the most accurate
  reading kept after the time limit, on Stop and after lost access, exact decimals, rounding of approximate positions);
  `LocationsScreenshotTest` (list, empty and no-match states, form, measuring, the precise or approximate choice, delete
  dialog, in light, dark, RTL and at font scale 2). Reading real positions is checked on a device.
- **Export writers** (`:core:export`, fake sources): `CsvWriterTest` (BOM, line ends, quoting, every formula start, negative
  numbers, currency columns, regions
  incl. those with other digits, machine format, value keys), `XlsxWriterTest` (the parsed workbook: number formats, day
  numbers, text never a formula, characters XML cannot carry, frozen header, summary sheet, sheet names),
  `TxtWriterTest` (record blocks, regions, isolated values in RTL), `ExportFileTest` (ZIP entries, AES-256 on every
  entry, a wrong password, file names).
- **Export run** (`:core:export`): `ExportRunnerTest` (plain and ZIP results, password cleared, too little space, a failure
  or cancelling leaves no file, a second start ignored, progress never backwards); `ShareCacheTest` (`:core:share`,
  one-hour sweep, clearing, old captures); `DataStoreExportSettingsTest` (defaults, unknown values, encryption only while allowed);
  `MasterExportSourceTest` (rows and record count per selection).
- **Export of the common sections:** in each feature module's list tests, the columns and names an export gets
  (`TasksTest`, `ContactViewModelsTest`, `CategoryViewModelsTest`, `LocationsTest`), including that no internal ID and no
  phone-contact link is among them.
- **Backup files:** `BackupRestoreTest` (`:core:export`: real ZIP files, passwords, partly encrypted, oversized, damaged and
  newer ones, too little space, cancelling); `CommonBackupTest` and `RestoredMediaTest` (`:core:data`: round trip between two
  devices, merge rules, foreign photos and clips cleaned or refused).
- **Settings page** (`:feature:settings`): `SettingsTest` (every entry stores its value, defaults, the name filter),
  `SettingsScreenshotTest` (page, filter, no match; dark, RTL, font scale 2), `AboutScreenshotTest` (the pages of the
  About section); the developer contacts themselves: `ContactIntentsTest` (`:core:share`).
- **Export screen** (`:feature:export`): `ExportPasswordTest` (length, look-alike characters, strength),
  `ExportViewModelTest` (saved defaults, choices for one export, the notice, no unprotected file while protection is
  on, language and region), `ExportScreenshotTest` (choices, password, notice, progress, no space, ready; dark, RTL,
  font scale 2); `ProgressPanelTest` (`:core:ui`).
- **Sharing:** `ShareIntentsTest` (`:core:share`: grants, texts only for Email, installed apps, the manifest's `<queries>`
  and provider), `FileSharerTest` (one log entry per hand-over, chooser pick or none, a missing app, a deleted file,
  saving), `ShareCacheCleanerTest` (first and later starts, a picture the camera still returns); in `:feature:export`, `SharedExportsTest` (one export-log
  entry per file, texts in the export language) and `ShareViewModelTest`; `RestoreViewModelTest` (the typed password outlives a rotation, not its use). `SystemSettingsTest`
  (`:core:ui`): a missing settings page. The hand-over to real apps is checked on a
  device.
- **Code decoding** (`:core:media`, JVM, `ScanDecoderTest`): codes generated with ZXing's encoder: exact QR text
  including non-ASCII and whitespace, QR bytes kept only when not UTF-8, inverted codes, several linear formats,
  restricted formats, QRs not read as barcodes and vice versa, no code, two different codes rejected, two equal
  codes accepted, every `ScanFormat` mapped to a ZXing format, downsampling sizes.
- **Diagnostics:** the allow-list is enforced; exception messages and user data never appear in entries. The report text
  (`DiagnosticsReportTest`), and its page (`DiagnosticsTest`, `:feature:export`): the shared file equals the preview. The log follows the storage
  encryption in both directions, waits for the keys, and survives a crash before they are known
  (`DiagnosticsLogStoreTest`, `LocalDiagnosticsTest`, `StoredLogProtectionTest`).
- **Failing photos and clips:** `MediaFailuresTest` (`:core:media`: messages, a missing photo or clip, leaving the screen
  while a clip opens).
- **Full storage:** which errors count as full (`StorageFullTest`, `:core:data`); the form's own message, and neither
  camera nor recording without free space (`RecordFormViewModelTest`, `CaptureViewModelTest`).
- **Thumbnails in memory:** `ThumbnailCacheTest` (`:core:media`): decoded once, dropped for lack of room, on deletion and
  when the app is hidden.
- **Calculation results in the item form:** `CalculationResultsTest` (`:feature:capture`), with a sample calculation.
- **Domain sections and settings**, with a sample domain: `DomainSectionsTest` (`:feature:home`: opening, Home, a section
  without a screen), `DataStoreDomainSettingsTest` (`:core:settings`), `SettingsTest`, `DomainConfigCheckerTest`.
- **Branding:** `BrandConfigTest` (`:core:ui`: a brand's values reach the theme, dynamic colour, contrast of the main app
  colours); the main page with a sample brand is a screenshot test.
- **Indicators without system animations:** `StillIndicatorTest`; choices whose texts do not fit: `SingleChoiceButtonsTest`
  (both `:core:ui`).
- **Low-storage forecast:** growth rate, 95% forecast and the once-per-day alert rule (`main/robustness.md`);
  `StorageForecastTest`, `StorageAlertScreenshotTest` (`:feature:settings`), `DataStoreStorageHistoryTest`.
- **Progress and busy indicators** (`features/progress-feedback.md`), with a fake clock: indicator delay and minimum
  display time, a second activation ignored while busy, progress never moving backwards and reaching 100 % only on
  success, publishing rate limit, cancel availability per phase.
- **Build logic:** domain properties validation, version math, the exact-decimal check, the compliance checks
  (manifest gate with backup, debuggable and exported components; banned SDKs; term check, including translated
  files and the language entries; publisher details; secrets; logging; data inventory of Room tables and DataStore
  files; schema documentation; duplicated documentation) and the copyright notice filling (including that the committed `COPYRIGHT` uses
  only known placeholders)
  (`build-logic/settings-plugin/src/test`).
  The root `testDebugUnitTest` task runs these tests, so they are part of the quick check.
- Use fakes over mocks where practical. Inject dispatchers and clocks (`java.time.Clock`) for determinism.
- **Fixtures (MUST):** generated by the test or our own material, never downloaded files, real personal data or
  copyrighted media (`main/architecture.md`, *Code provenance*). Audio fixtures (e.g., for the tag reader) are
  synthesized or built byte by byte in the test; images are drawn or encoded by the test.

## Whole-app tests
- `:app` runs the whole app on the JVM (package `whole`, base class `WholeAppTest`): `MainActivity` with the real
  dependency graph, databases, settings and files of Hilt's test application, used only through what its screens show.
- **Covered:** `AppShellTest` (start, every section, Back and Home, the open page after process death, and the main page
  in light, dark, RTL and at font scale 2); `ItemFormFlowTest` (a new item up to the Items list, adding and changing from
  the list, process death, resuming a draft after the app was closed, discarding); `OnboardingFlowTest` (first launch up
  to the main page and only once, no acceptance without age confirmation, the step after process death);
  `KeystoreFailureTest` (a Keystore that does not answer, with and without encrypted data); `DamagedFilesTest` (damaged
  files with the app's own state, and a damaged database until "Delete all data").
- **Not covered, because the JVM lacks it:** encrypted storage (the Android Keystore is replaced by an empty one, and
  SQLCipher does not load), the camera, the microphone and other apps. In the simulated process death only screens and
  view models are new; the singletons live on. What the application class starts (crash handler, clearing shared files,
  App lock's timer) does not run.
- **Domain branches** run these tests too: section names come from the active `DomainConfig`, and tests that need
  master's fields or app name are skipped there. A domain tests its own form in its module.
- Use them for flows across several screens; one screen or view model is tested in its module.

## Shared test support
- `:core:testing` (`decisions/0008-shared-test-support-module.md`) holds the fakes that the unit tests of several modules
  use (settings, diagnostics, exports, drafts, photos and clips, audio devices) and `ScreenCapture`, which every
  screenshot test of a feature uses.
- A fake used by one module only stays in that module's tests. When a second module needs it, it moves to
  `:core:testing` instead of being copied.
- Instrumented tests and the modules below it (such as `:core:data`) do not use it.

## Instrumented tests (device/emulator)
- **Running (MUST):** Claude Code runs instrumented tests (`connectedDebugAndroidTest`) or anything else that needs a
  device or emulator **only when the user explicitly asks**. Never ask the user to run them, never suggest or remind
  them to, and don't list them as pending in the end-of-task summary. The user asks directly when needed.
  A request for a release build counts as that explicit request (`main/release.md`, *Tests before a release build*).
- **Writing:** Claude Code still writes and updates the instrumented tests that a change affects, and checks that they
  compile (`./gradlew assembleDebugAndroidTest`) as part of the task.

- **Room migrations:** `MigrationTestHelper` per database, from **every committed schema** (`core/data/schemas/`,
  `domain/<id>/schemas/`) to the latest, with data checks (`main/branches.md`). Mandatory after schema changes; the
  `common.db` and `system.db` tests also after each merge from master.
- **Encryption enable/disable migration:** including simulated interruption at each step, low free space, and a
  Keystore key-invalidation scenario.
- Sharing log: one entry per successful hand-over (each target, chooser pick, SAF save), none when `startActivity`
  fails, and no file names, recipients or message text in entries.
- FileProvider URI grants. Share-intent construction per target (package, MIME type, extras, flags, `<queries>`
  visibility).
- Retention cleanup (each cleanup interval, catch-up when the app becomes visible, the job while the app is closed, immediate
  run after shortening retention), backup/restore round-trip (including a mismatching `domainId` and a newer schema).
- Process-death scenarios for the capture form, the export flow and the migration.
- Audio: recording with the permission granted and denied, stop on leaving the screen, the maximum duration, picking
  long and unsupported files, metadata removed after re-encoding except artist and copyright, playback of encrypted
  clips.
- **Audio tags (JVM unit tests):** the copyright reader for ID3v2 `TCOP`, MPEG-4 `cprt` and Vorbis/Opus `COPYRIGHT`,
  including missing, empty and non-ASCII values; the MPEG-4 tag writer with `moov` before and after `mdat` (chunk
  offsets stay correct) and with no tags to write.

## Screenshot tests (Roborazzi)
- Main screens in light/dark, LTR/RTL, `en-XA`, and the largest font scale (`main/localization.md`).
- The busy button, loading state and progress panel (indeterminate, determinate with count, cancelling, "finishing"
  without cancel) in the same variants (`features/progress-feedback.md`).
- Record baselines only when the user asks or when a UI change is intended, and only the images of new or intentionally
  changed screens (never all modules at once, which would hide unintended changes). List changed images.
- **Languages:** the main screen of every section and page (main page, the lists of all sections, New item form,
  settings, export, the encryption notice of the onboarding) is also recorded in `en-XA`, Arabic, Hindi and Hindi in
  Latin script, one image each; other states and pages are not repeated per language (decided 2026-12-24).
- An endless animation never lets a screenshot finish; such a state is checked by a behaviour test with a paused clock.
- Modules applying `bdm.android.screenshot` (`:core:ui`, `:app`, features) run Robolectric tests in `src/test/`. Use
  `@GraphicsMode(NATIVE)` and `captureRoboImage()`. Golden images are stored in `<module>/src/test/screenshots/`.
- All tests of these modules run in the fixed time zone UTC+6, set by `bdm.android.screenshot`, so local times in the
  golden images are the same on every computer and in cloud sessions.

## Manual QA before each release (user)
- Export each format, plain and encrypted, to real Gmail, WhatsApp, WhatsApp Business and Telegram. Open the files in
  Excel, LibreOffice and Google Sheets, and the encrypted ZIP in 7-Zip.
- Test on at least: the minimum SDK device or emulator, a current Android version, one low-RAM device, and one RTL locale.
- Fresh install, upgrade from the previous release, restore from a backup.
