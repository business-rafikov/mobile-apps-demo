# Master build sequence

The order in which the **initial version** of `master` is built: the common functionality plus the master domain.
Master-owned.

## Scope
- This sequence exists only to build the first complete version of the app in `master`. It is a one-time plan.
- When step 18 is done, the sequence is **complete and no longer used**. Later work, in `master` or in domain
  branches, is requested and planned as ordinary tasks (CLAUDE.md §5), never as new steps of this sequence and never
  in its order.
- Domain branches never follow it. Features of a domain are built independently of it, in the branch
  (`main/branches.md`, *Domain lookup* in CLAUDE.md §1).
- After completion, this file remains only as a record of how the initial version was built. One part stays in
  use: the legal audit procedure of step 18, which the release checklist runs before every release
  (`main/release.md`).

## Rules (MUST)
- **NEVER** start, continue or implement any step of this sequence, fully or partly (including "preparing" code for
  a later step), without a **direct command from the user** that names the step (e.g., "do step 3") or an approved
  large-run plan that names it (`dev/large-run.md`). Finishing a step never authorizes the next one. When a task seems to need work from another step, say so and stop.
- One step per request, except inside an approved large run (`dev/large-run.md`). Each step follows CLAUDE.md §5: present a plan first when the step touches several modules,
  the DB schema, encryption, export formats or branch boundaries, and wait for approval.
- At the end of every step, update this file in the same task: the step's status (with the commit) and its
  carry-over items. Items deferred to a later step are added to that step's *Carry-over* list.
- Step 17 is a refactoring step: **NEVER** change code in it before the user has approved its plan.
- Step 18 is an audit: it reports, it does not fix. **NEVER** change code, docs or legal texts in it; fixes are made
  only in a later task the user asks for.

## Steps

| # | Step | Main modules | Status |
|---|---|---|---|
| 1 | Foundations | `:app`, `:core:l10n`, `:core:settings`, `:core:diagnostics`, `:core:ui`, `build-logic` | Done 2026-10-01 (`241cd34`) |
| 2 | Contracts | `:core:model`, `:domain:master` | Done 2026-10-02 (`84c97ea`); QR type added (`ca6bb46`); BARCODE type added (`d204fa0`) |
| 3 | Crypto | `:core:crypto` | Done 2026-10-02 (`ee0d1f5`) |
| 4 | Common data | `:core:data` | Done 2026-10-02 (`06e8d58`); contacts, tasks, categories, item categories, drafts and owner tables added (`data/common-db.md`) |
| 5 | Master domain | `:domain:master` | Done 2026-10-06 (`37a7a41`) |
| 6 | Onboarding | `:feature:onboarding` | Done 2026-10-06 (`9635299`) |
| 7 | Capture | `:feature:capture`, `:core:ui` | Done 2026-10-07 (`f35b8a2`) |
| 8 | Records | `:feature:records`, `:feature:home`, `:core:media`, `:core:data`, `:domain:master` | Done 2026-12-23: phase A done 2026-10-07 (`17f6c82`); phase B done 2026-10-07 (`0757429`); phase C (UI redesign) done 2026-10-19 (`3de6fd1`); phase C open points settled 2026-10-21; phase E done 2026-10-21 (not committed yet); phase F: categories and contacts with groups done 2026-10-21, tasks, the item filter form and locations done 2026-12-23 (phase D dropped: no record detail) |
| 9 | Export | `:core:export`, `:feature:export` | Done 2026-12-24 |
| 10 | Sharing | `:core:share`, `:feature:export` | Done 2026-12-24 for exports |
| 11 | Settings and Security page | `:feature:settings`, `:core:settings` | Done 2026-12-24 (parts in step 6) |
| 12 | Data lifecycle | `:core:data`, `:feature:settings`, `:feature:export`, `:app` | Done 2026-12-25 |
| 13 | About section | `:feature:settings`, `:feature:export` | Done 2026-12-25 (parts in steps 6 and 8) |
| 14 | Robustness | all | In progress: phases 14a–14k (2026-12-25); generating the baseline profiles remains |
| 15 | Release readiness | `:app`, `build-logic` | In progress: phases 15a–15f (2026-12-24) |
| 16 | Missed items | all | Done (2026-12-25) |
| 17 | Refactoring (plan + approval first) | all | Done 2026-12-25 |
| 18 | Legal audit (report only) | all, `legal/`, release dependencies | Run 2026-12-25 without the release scans (reported in the conversation); its findings that needed no lawyer fixed the same day; repeat before each release |

### 1. Foundations
- **Request:** navigation shell with type-safe routes (`main/architecture.md`, *Navigation*), `:core:l10n` with the string-file layout check,
  `:core:settings` (DataStore), basic `:core:diagnostics`, theme and icons in `:core:ui`, default branding (since replaced by the
  three branding layers, `main/branches.md`).
- **Why at this point:** every later module builds on the shell, strings, settings and diagnostics.
- **Carry-over:** per-app language → done in step 6 (the Settings entry → step 11); debug "(debug)" app-name
  suffix → step 15; screenshot tests of the shell → step 14; AboutLibraries manual entry for Material Symbols →
  done in step 8, phase C; `hilt-navigation-compose` → done in step 6.

### 2. Contracts
- **Request:** `FieldDefinition` and all field types (`main/field-types.md`), full `DomainConfig`, `Calculation` /
  `CalcResult`, record-store and export-source contracts, photo and audio limits, `DomainConfigChecker` (`main/architecture.md`, *Domain contracts*);
  QR type with ZXing decoder and `DomainExportColumn` (`features/scanned-codes.md`, *QR*); BARCODE type and the shared scanned-code JSON
  (`features/scanned-codes.md`, *Stored value*).
- **Why at this point:** common code is built only against these contracts, so they come first.
- **Carry-over:** `PhoneNumbers` implementation with libphonenumber in `:core:ui` and the phone input control
  (`main/field-types.md`, *Phone input control*) → step 7; currency preselection
  from the locale → replaced by the app currency setting (`data/common-db.md`; setting in `:core:settings`, resolved in the UI
  and exporters → steps 7, 9 and 11); master sort options and filters → step 8; export summary values → step 9.

### 3. Crypto
- **Request:** Keystore master key, data key, Tink `StreamingAead` for files and AEAD for DataStore secrets, password
  vault, key-state handling and recovery signals (`features/storage-encryption.md`).
- **Why at this point:** `common.db`, `domain.db`, photo and audio files and remembered passwords need keys.
- **Carry-over:** the SQLCipher open-helper factory using `KeyManager.dataKey()`, `KeyManager.refresh()` on app start
  before the databases open, and wiring `:core:crypto` into the app (through `:core:data`) → step 4; binding
  `EncryptionConsent` to "Allow encryption", "Remember export password" with `PasswordVault`, and `deleteKeys()` when
  encryption is turned off → step 11; the recovery screen for `KeyState.INVALIDATED` / `CORRUPT` and encrypting the
  diagnostics log → step 14. The recovery screen itself was built with step 4 (*Encrypted-data cleanup* in
  `features/storage-encryption.md`).

### 4. Common data
- **Request:** `common.db` (photos, audio clips; `data/common-db.md`) and the always-plain `system.db` (terms
  acceptance, export log, sharing log; `data/system-db.md`) with migrations and schema export, SQLCipher open-helper factory, photo and audio services (save order, deletes, orphan sweep, limits)
  (`main/branches.md`, `features/capture.md`).
- **Why at this point:** the master domain and all features use these services.
- **Carry-over:** to step 5: the domain opens `domain.db` with `DatabaseOpener` (`DOMAIN_DB`) and the `bdm.android.room`
  plugin, and binds its `RecordStore`; then `OrphanSweep.run()` gets its first caller. To step 7: the photo and audio
  processing pipelines in front of `PhotoService.add` / `AudioService.add`. The "Allow encryption" binding of
  `EncryptionConsent` → done in step 6. To step 11: the enable/disable migration sets
  `StorageEncryptionState` and each row's `is_encrypted`; device authentication before the encrypted-data cleanup. To step 8:
  screens for contacts, tasks, categories and item categories (selection controls with search,
  `features/capture.md`, *Selecting related records*), with the delete warnings for contacts with tasks and
  categories with items (`data/common-db.md`); the `task_contacts` and `item_contacts` tables with their services,
  orphan sweep and backup, and the related-contacts UI of tasks and items; copying contacts from the phone's contacts
  with `contacts.device_contact_key` (`data/common-db.md`, *Copy from phone contacts*). To step 11: the Currency setting and "Delete expired tasks" on the
  settings screens. To
  step 12: schedule `OrphanSweep` in the cleanup worker; task retention with "Delete expired tasks" and backup of the
  common data tables; retention deletes of the export and sharing logs; a "Restore
  from backup" action on the recovery screen. To step 14: screenshot tests of the recovery screen.

### 5. Master domain
- **Request:** the domain database (`domain.db`, table `items`, `domain/domain-db.md`) of `:domain:master` with record
  store, backup dump/restore and migration tests (`domain/` [*Domain lookup*, CLAUDE.md §1], `main/branches.md`).
  Drafts are common (`DraftService`, `data/common-db.md`).
- **Why at this point:** features need a working record store to show and change data.
- **Done:** `domain.db` version 1, `MasterRecordStore` (keyset paging, checks, deletes, backup dump and restore),
  `DomainDatabaseHandle` so the encrypted-data cleanup closes `domain.db`, tests (`dev/testing.md`). The `RecordStore`
  binding lets `OrphanSweep.run()` be called; scheduling it stays in step 12.
- **Carry-over:** record search (`RecordQuery.search`, `main/localization.md` §5) → step 8, together with the sort
  options and filters; the encryption enable/disable migration must close `domain.db` through `DomainDatabaseHandle`
  → step 11; the backup's common part and the restore flow around `restoreBackup` → step 12.

### 6. Onboarding
- **Request:** language selection, 18+ confirmation, terms and privacy acceptance with version and language,
  storage-encryption notice whose "Turn on encryption" opens the *Allow encryption* confirmation dialog
  (`main/privacy-legal.md`, `main/localization.md` §3, `features/storage-encryption.md`).
- **Why at this point:** the app must not be usable before acceptance.
- **Pulled forward (decided by the user 2026-10-06):** from step 13 the legal assets, `LEGAL_DOCS_VERSION` and the
  renderer; from step 11 the per-app language mechanism (AppCompat), the "Allow encryption" and "Encrypt stored data"
  settings with the consent date, the confirmation dialog, the encryption-law warning and the `EncryptionConsent`
  binding. Approved with it: AppCompat, Hilt Navigation Compose and AppCompat's locale service (`main/approvals.md`).
- **Done:** `:feature:onboarding` (`main/privacy-legal.md`, *Adults only*), `EmptyStorageEncryption`, tests and
  screenshot baselines (`dev/testing.md`).
- **Added 2026-12-23 (requested by the user):** the country and currency screen, the "Region format" setting's stored
  value and the formatting locale built from it (`main/localization.md` §3). The setting's own row in the Settings
  screen → step 11, with the country and currency lists of `:core:ui`.
- **Carry-over:** no test of the onboarding flow as a whole → step 14 (done in phase 14j); onboarding in pseudolocales (`en-XA`) → step 14, because the feature's screenshot
  tests cannot load the app's pseudolocale resources.

### 7. Capture
- **Request:** generated forms for every field type, locale-aware parsing, drafts, photos, audio recording and
  picking, QR and barcode reading with their limitations notes (`capture_qr_tips_*`, `capture_barcode_tips_*`)
  (`features/capture.md`, `main/field-types.md`).
- **Why at this point:** records must be created before they can be listed or exported.
- **Carry-over:** see step 2 (`PhoneNumbers` implementation, currency preselection); the shared busy and progress
  composables in `:core:ui` and the progress model in `:core:model` (`features/progress-feedback.md`, added
  2026-10-06), and the double-activation guard on the onboarding actions of step 6.
- **Plan (approved 2026-10-06), delivered in phases with a stop after each:** A shared UI and model (progress model,
  busy and loading composables, locale-aware decimal parser, `PhoneNumbers` with libphonenumber, phone input
  control, recent phone countries); B generated form inputs for every field type with validation; C drafts and save;
  D photos, audio and scanned codes (with the approved `FileProvider`, `main/approvals.md`); E the Capture tab, the
  onboarding double-activation guard, docs and screenshot tests. After a save the Capture tab confirms and starts a
  fresh form (decided 2026-10-06).
- **Phase A done:** `OperationProgress`, `BusyButton`, `LoadingState`, `NextPageLoading`, `DecimalInputParser`,
  `TextSearch`, `LibPhoneNumbers` (bound in `:app`), `PhoneInputField` with its country list, recent phone countries
  in `:core:settings`. The progress panel composable is left for step 9, with the first long operation.
- **Phase B done:** the generated form in `:core:ui` (`FormReader`, `FieldInput` with its JSON codec, `GeneratedForm`
  with one control per field type, `SearchableListDialog`), the "Diacritic-insensitive search" setting value in
  `:core:settings` (its Settings entry stays in step 11), and the Capture tab (`CaptureViewModel`, `CaptureScreen`):
  validation, save as a new record, fresh form after saving, unsaved-entries confirmation, inputs kept in
  `SavedStateHandle`. Left for phase C: drafts; for phase D: photos, audio and reading codes (the Read button is
  hidden until then).
- **Phase C done:** drafts of new records on the Capture tab (`FormDrafts` canonical encoding, autosave after 1 s,
  resume or discard an earlier draft, draft deleted after save and discard, the record saved under the draft's ID),
  failed saves and draft writes recorded as diagnostics codes. Attachments join the save order in phase D.
- **Phase D done:** `FileProvider` and `RECORD_AUDIO` in the manifest (gate list updated); the photo pipeline
  (`PhotoProcessor`), the audio pipeline (`AudioReencoder`, `AudioProcessor`, the in-house `CopyrightTagReader` and
  `Mp4TagWriter`), recording (`AudioRecorder`) and playback through seekable decryption (`ClipPlayer`,
  `AudioService.open`); photo and audio sections, code reading with the limitations note, the microphone permission
  flow; the orphan sweep keeps attachments of new-record drafts (ADR 0001). Instrumented `MediaPipelineTest` written,
  not run (needs a device).
- **Phase E done:** the double-activation guard on the onboarding actions (Accept and Turn on encryption as busy
  buttons, a second start ignored, each only on its own step); docs and carry-over items. The Capture tab and its
  screenshot tests were built in phases B–D.
- **Carry-over (handed on 2026-10-07):** record editing reusing the generated form and its drafts (existing rows,
  `is_new` false) and the related-record selection controls on `SearchableListDialog` → step 8; the progress panel
  composable → step 9; the "Diacritic-insensitive search" entry in Settings → step 11; clearing the recent phone
  countries with "Delete all data" → step 12; running `MediaPipelineTest` on a device, the Capture tab in
  pseudolocales and tests of the capture flow as a whole → step 14 (the latter done in phase 14i);
  the privacy policy's wording that drafts also keep the photos and clips of an unsaved record → the open
  `TODO(legal-review)` list of step 15.

### 8. Records
- **Request:** record list with keyset paging adapted to Paging 3, detail, edit, delete, search, sort and filters.
- **Why at this point:** export and sharing select records from these screens.
- **Carry-over:** see step 2 (master sort options and filters); see step 4 (the screens for contacts, tasks,
  categories and item categories, `task_contacts` and `item_contacts`, copying contacts from the phone's contacts);
  see step 5 (record search in the record store); see step 7 (record editing with the generated form and drafts,
  related-record selection controls); contact groups, requested 2026-10-07 (`data/common-db.md`, *`groups`* and
  *`contact_groups`*): the two tables in `common.db` v1 (changed in place, not released), `GroupType`, `GroupService`
  with the default groups created with the database, the groups of a contact in the contact form and detail, the
  group list with create, rename, type and delete (with its warning); the key-recovery screen's list of deleted data
  names the contact groups (`features/storage-encryption.md`).
- **Plan (approved 2026-10-07), delivered in phases with a stop after each:** A `:core:media` (the media code of
  `:feature:capture` moved into a shared module, `decisions/0002-shared-media-module.md`) and the record list; B
  search, sort and filters: master sorts newest first (default), oldest first and title A–Z, filters on `enabled`
  and searches title and description, with derived columns in `domain.db` (an ICU collation key of the title, rebuilt
  when the language or region changes, and case-folded and diacritic-folded search columns), and an ADR; C the UI
  redesign (added 2026-10-07, see *Phase C* below); D the record detail; E edit (generated form, drafts of existing
  rows, media, categories and related contacts with `item_contacts`) and delete (single and multiple, through a common
  record deleter in `:core:data`); F contacts, contact groups, tasks, categories and locations, placed where phase C
  decides (`task_contacts`, `task_items`, "Choose from phone contacts").
- **Phase C, UI redesign (requested 2026-10-07; an approved plan first, no code before):** the design is specified
  in `main/ui.md` (main page with main and additional sections, section lists with filter, export and add new,
  update forms with delete, icons with the icon style setting, no bottom bar); all its open points are decided. It
  replaces the Tasks and Contacts tabs decided earlier (`main/rejections.md`) and fixes where the screens of phase F
  live. Phases D and E follow it: there is no record detail, tapping a record opens the update form.
- **Phase C done (2026-10-19, plan approved the same day):** `:feature:home` with the main page (New item, main and
  additional section buttons, placeholders for the sections of phase F) and no bottom bar; `SectionScaffold` with Back
  and Home on every screen below it; the Items list with Filter and Add new; the Capture tab turned into the New item
  form (Back and Home through the unsaved-entries confirmation); `CommonSection` and the domain's section names in
  `DomainConfig`; the Icon style setting value and the Fluent UI Emoji icons in both styles (`main/ui.md`, *Icons*);
  the licence data of both icon sets and the Apache-2.0 text (decided by the user: all required licences now,
  `main/architecture.md`, *Open-source licenses screen*); strings in all languages; screenshot tests. Handed on:
  Export on the section lists → step 9; the Settings page with its name filter and the Icon style entry → step 11;
  the item filter form by related records → phase F; domains adding their own sections to the main page → step 16;
  the licence texts of the BSD-3-Clause libraries and SQLCipher → step 13.
- **Open points found in phase C, settled 2026-10-21:** the onboarding language baselines re-recorded with the
  current picker (confirmed by the user); the garbled loanwords of gu+Latn, kn+Latn, mr+Latn and mai+Latn corrected
  ("Settings" and, in mai+Latn, "Africa", "tap", "backup", "Phone"); the common glossary `i18n/glossary.md` created
  from the existing translations.
- **Phase E done (2026-10-21, decisions approved the same day):** the Item form also opens existing items (title =
  headline, loading and missing states), Save closes the form for an existing item and after Add new of the list;
  photo and clip removals and reordering of an existing item wait for Save, additions are stored at once and deleted
  on discard; drafts of existing items with the resume note; Delete in the form and selection mode with Select all
  in the list, through the common record deleter (`ItemDeleter`) in `:core:data`; strings in all languages; tests and
  screenshot baselines. Moved to phase F (decided 2026-10-21): the item form's category and related-contact
  selectors, built with the Categories and Contacts sections. The 🗑️ wastebasket icon of Delete (`main/ui.md`,
  *Section lists*) was added on 2026-10-22.
- **Phase F, categories done (2026-10-21, decisions approved the same day):** `:feature:categories` with the tree list
  (name filter keeping each match's context), the category form (parent among the top-level categories, locked while
  it has sub-categories, no draft, delete with its warning), `CategoryNode`/`asTree` in `:core:data`, the item form's
  categories control with `SearchableMultiSelectDialog` in `:core:ui` (categories kept in the item's draft through
  `DraftEnvelope`); strings in all languages; tests and screenshot baselines. Still in phase F: contacts with groups
  and `item_contacts` (the item form's related contacts), tasks with `task_contacts` and `task_items`, locations, and
  the item filter form by related records.
- **Phase F, contacts and groups done (2026-10-21, decisions approved the same day):** `groups`, `contact_groups`,
  `item_contacts` and `contacts.device_contact_key` in `common.db` v1 (changed in place), `GroupService` with the
  default groups created by a database callback (named through `DefaultGroupNames`, bound in `:app`),
  `ItemContactService`, the record deleter and orphan sweep covering `item_contacts`; `:feature:contacts` with the
  contact list (name and phone filter through `ContactSearch` in `:core:ui`), the contact form (generated form fields,
  Add messenger, groups, drafts, Choose from phone contacts with the take-over offer), the group list and form; the
  item form's related contacts; `PhoneNumbers.nationalPrefix`; a fix of the draft encoding of messenger inputs (their
  `kind` clashed with the JSON class discriminator); strings in all languages; tests and screenshot baselines. Open:
  checking on a device what the picker grant makes readable (`data/common-db.md`, *Copy from phone contacts*) →
  step 14; "Choose from phone contacts" and creating a contact from the search text inside the item form's selection
  list (`features/capture.md`, *Selecting related records*) → with the tasks' contact controls; paging of the contact
  lists → step 14.
- **Phase F, tasks done (2026-12-23, decisions approved the same day):** `tasks.is_done`, `task_contacts` and
  `task_items` in `common.db` v1 (changed in place) with `TaskLinkService`, the record deleter and orphan sweep covering
  them; `:core:forms` with the shared record form (`decisions/0005-shared-record-form-module.md`), to which the staged
  media, the drafts and the related-record controls moved from `:feature:capture`; `:feature:tasks` with list and form
  (`features/tasks.md`); *New contact* and *Choose from phone contacts* in every contact selection list; strings in all
  languages; tests and screenshot baselines. Paging of the task list → step 14.
- **Phase F, item filter form done (2026-12-23, decisions approved the same day):** `RecordQuery.ids`, by which a
  domain's store restricts its list (`decisions/0006-filtering-by-related-records.md`); `ItemFilterService` in
  `:core:data`; the filter form with contacts, categories and task types (`features/records.md`, *Filter form*); strings
  in all languages; tests and screenshot baselines.
- **Phase F, locations done (2026-12-23, decisions approved the same day):** `locations`, `location_coordinates` and four
  link tables in `common.db` v1 (changed in place) with `LocationService` and `LocationLinkService`, covered by the record
  deleter and orphan sweep; `:feature:locations` with list, form and position reading (`features/locations.md`); the
  location permissions declared; locations in the item filter form and in the recovery screen's list of deleted data;
  strings in all languages; tests and screenshot baselines. Reading positions on a device, and paging of the location
  list → step 14.
- **Locations (requested 2026-10-07; specification not finished, continued after phase C):** a `locations` table in
  `common.db` with a name and several photos; several coordinate sets (latitude, longitude) per location in a linked
  table `location_coordinates`; many-to-many links between locations and categories, items, contacts and tasks, with
  full CRUD screens. Coordinates are taken from the device's location by a button: the user chooses precise or
  approximate, and the app collects fixes for up to about 30 seconds while the accuracy improves. Decided: the
  location permissions (`main/approvals.md`, `main/permissions.md`) and Android's `LocationManager` as the source
  (`main/rejections.md`). Still open: where the Locations list lives (phase C), the photo and coordinate limits, and
  whether coordinates can also be typed in.
- **Phase A done:** `:core:media` (pipelines, recorder and player, `RecordAttachments`, picture input and code
  decoding, `MediaJobs`, `AttachmentEditor`, `AudioSession`, photo and audio sections); the record store's change
  signal (`RecordReader.changes`); the shared value formatter `FieldValueText` in `:core:ui`; the Records tab with
  `RecordPagingSource` and `RecordListViewModel` (`features/records.md`). Paging's artifacts were added to the
  dependency verification (approved dependency, first use).
- **Phase B done:** `RecordQuery` with `FilterValue` (incl. not set), `RecordSearch` and the locale;
  `DomainConfig.searchFields`, the first sort option as the default, and checker rules for filter and search field
  types; `SearchFolding` in `:core:model`; the master domain's sort options, `enabled` filter and search over derived
  columns in `domain.db` v1 (changed in place; `decisions/0003-derived-sort-and-search-columns.md`), with the domain
  string topic `list`; the list's search field, sort and filter chips and no-match state (`features/records.md`).

### 9. Export
- **Request:** XLSX/CSV/TXT writers, cell typing per format, formula-injection protection, photo and audio ZIP,
  encrypted ZIP, export log, export screen (`features/export.md`, `main/localization.md` §7).
- **Why at this point:** needs records, photos, audio and the export source.
- **Writers done (2026-12-24):** XLSX, CSV and TXT, the ZIP with photos and clips, its encryption, and the file names in
  `:core:export`, tested with fake sources; the words of an export come through the
  interface `ExportTexts`.
- **Export core done (2026-12-24, phase 9a):** the settings of an export (`ExportSettingsRepository`), its words in the
  export language (`ResourceExportTexts`), the master export source with the record count, and `ExportRunner` with
  progress, cancelling and the free-space check.
- **Export screen done (2026-12-24, phase 9b):** `:feature:export` with the choices, the privacy notice, the password
  entry and the progress panel (`ProgressPanel` in `:core:ui`); Export on the Items list and in its selection bar.
- **Other sections done (2026-12-24, phase 9c):** Export on the Tasks, Contacts, Groups, Categories and Locations lists.

### 10. Sharing
- **Request:** Email/WhatsApp/Telegram/chooser intents, `FileProvider`, SAF save, sharing log, temp-file cleanup
  (`features/sharing.md`).
- **Why at this point:** shares the files created by export.
- **Done (2026-12-24, phase 10a):** the five targets on the export screen, saving, both logs, and the cleanup of the
  shared files when the app is opened.
- **To step 12:** the periodic cleanup of the shared files; sharing a backup. **To step 13:** sharing a diagnostics report.

### 11. Settings and Security page
- **Request:** all settings of `features/settings.md`, Security page with the encryption-law warning, "Allow
  encryption" with its confirmation dialog, storage-encryption enable/disable migration, export and backup
  encryption settings, app lock.
- **Why at this point:** the settings control features that now exist.
- **Carry-over:** see step 8 (the Settings page replaces the placeholder of the Settings section; its setting-name
  filter and the Icon style entry; the value exists since step 8, phase C); see step 7 (the "Diacritic-insensitive
  search" entry; the value exists since step 7); see step 1
  (the App language entry; the mechanism exists since step 6); see step 3 (`PasswordVault`,
  `deleteKeys()`; `EncryptionConsent` is bound since step 6); see step 5 (closing `domain.db` in the encryption
  migration). The Security page reuses `EncryptionLawWarning` and `AllowEncryptionDialog` and adds turning "Allow
  encryption" off (step 6 only turns it on).
- **Settings page done (2026-12-24, phase 11a):** the page with its name filter, the General and Export entries and the
  search entry (`features/settings.md`).
- **Security section done (2026-12-24, phase 11b):** the law warning, "Allow encryption" on and off, the export and backup
  settings and the saved password; the export screen links there.
- **App lock done (2026-12-24, phase 11c):** with device authentication, also before the encrypted-data cleanup.
- **Migration done (2026-12-24, phase 11d):** turning "Encrypt stored data" on and off with existing data.

### 12. Data lifecycle
- **Request:** retention worker and settings, backup and restore (plain or encrypted per "Encrypt backups"),
  delete all data, backup reminder (`data/data-lifecycle.md`).
- **Why at this point:** needs both databases, the services, crypto and sharing.
- **Carry-over:** see step 7 (recent phone countries cleared by "Delete all data"); see step 4 (orphan sweep, task
  retention, log retention, restore action); see step 5 (common
  part of the backup and the restore flow around the domain dump); see step 8 (contact groups: `groups` and
  `contact_groups` in the backup; `task_items` in the backup, the group merge rule of the restore, and the default groups created again after
  "Delete all data", `data/data-lifecycle.md`).
- **Backup done (2026-12-24, phase 12a):** the page "Create backup", plain or encrypted, with sharing and saving.
- **Restore done (2026-12-24, phase 12b):** the page "Restore from backup" with merge and replace.
- **Retention done (2026-12-24, phase 12c):** the settings with their confirmation, and the cleanup of
  records, tasks, logs, shared files and orphans, also while the app is closed.
- **"Delete all data" done (2026-12-24, phase 12d), backup reminder done (phase 12e).**
- **Restore action on the recovery screen done (2026-12-25, phase 12f):** "Delete and restore from backup".

### 13. About section
- **Request:** legal documents rendering, developer contacts, open-source licenses page with trademark notices
  (`about_trademark_qr`), send and clear diagnostics, app version (`features/settings.md`, `main/architecture.md`).
- **Done early (2026-10-04, at the user's request):** the AboutLibraries plugin with the strict licence gate
  (`LicenceGate.kt`).
- **Done early in step 6:** legal assets, `LEGAL_DOCS_VERSION` and the renderer; the About screen shows them with
  `LegalTexts` and `LegalDocumentText`.
- **Phase 13a done (2026-12-25):** the section with the legal documents, developer contacts, app version and copyright.
- **Phase 13b done (2026-12-25):** the open-source licenses page and the SQLCipher edition gate. **Open for the legal
  review:** whether links to licence pages are enough (`main/architecture.md`, *Open-source licenses screen*).
- **Phase 13c done (2026-12-25):** send diagnostics with its preview, clear the diagnostics log.
- **Phase 13d done (2026-12-25):** the build check of the legal texts (`main/legal-texts.md`, *Build check*). The legal
  texts exist in English only; every other language is marked as missing.

### 14. Robustness
- **Request:** performance work, low-storage forecast alert, process-death handling, the check that the app runs
  without Google Play (`main/robustness.md`, *Missing Google Play*), baseline profiles, screenshot coverage
  (`main/robustness.md`, `dev/testing.md`).
- **Carry-over:** see step 7 (`MediaPipelineTest` on a device, Capture tab in pseudolocales, capture UI tests); see
  step 1 (screenshot tests of the shell); see step 3 (recovery screen).
- **Phase 14a done (2026-12-25):** the diagnostics log is encrypted while storage encryption is on.
- **Phase 14b done (2026-12-25):** the low-storage forecast alert.
- **Phase 14c done (2026-12-25):** indexes for the filtered item list; the lists of contacts, tasks and locations work off
  the main thread. The paging carried over for them from step 8 is not needed (`main/robustness.md`, *Performance*).
- **Phase 14d done (2026-12-25):** all screens checked for process death and rotation; now also kept: the restore
  password (rotation only), the question about an already copied contact and the choice between messenger apps. A missing
  camera or file app no longer crashes the app. No code needs Google Play (`main/robustness.md`).
- **Phase 14e partly done (2026-12-25):** screenshot tests of the recovery and migration screens, also in `en-XA`.
- **Phase 14f done (2026-12-24):** the main screens in `en-XA`, Arabic, Hindi and Hindi in Latin script.
- **Phases 14g–14j done (2026-12-25):** Hilt's testing library with the base of the whole-app tests (14g), the tests of
  the app shell (14h), of the item form as a whole (14i) and of the onboarding as a whole (14j; `dev/testing.md`,
  *Whole-app tests*). They found no error in the app.
- **Phase 14k done (2026-12-25):** the setup of the baseline profiles (`main/robustness.md`, *Baseline profiles*). It was
  compiled, but never run, because that needs a device.
- **Open in step 14:** generating the baseline profiles, on the user's device.

### 15. Release readiness
- **Request:** release build and R8 rules, release guards, Google Play checklist preparation, list of open
  `TODO(legal-review)` / `TODO(legal-translation)` items (`main/release.md`).
- **Carry-over:** the release scans as part of the release build (`main/scanning.md`).
- **Phase 15a done (2026-12-24):** the "(debug)" suffix of the app name.
- **Phase 15b done (2026-12-24):** debug logging stripped; the app shrinks without missing classes. Running the shrunk app
  needs a device.
- **Phase 15c done (2026-12-24):** the app review prompt.
- **Phase 15d done (2026-12-24):** the CycloneDX SBOM of every release build.
- **Phase 15e done (2026-12-24):** privacy policy drafts for the attachments of unsaved records and the review card.
- **Phase 15f done (2026-12-24):** release guards checked without a release build; Play checklist completed; the open legal
  items listed for the user. **Open in step 15:** the legal items themselves, and the first release build with its tests
  and scans, on the user's computer.

### 16. Missed items
- **Request:** implement everything that was accidentally missed in steps 1–15.
- **Carry-over:** domains adding their own sections to the main page (`main/ui.md`, *Domain sections and names*;
  renaming the common sections exists since step 8, phase C): done in phase 16f.
- **How:**
  1. Collect the remaining *Carry-over* items of all steps, and compare every document in `claude/`, every ADR and
     `legal/` draft with the code to find requirements that are specified but not implemented.
  2. Present the list to the user (item, source document, affected modules) and wait for approval of the scope.
  3. Implement the approved items, then mark them done here.
- **Phase 16a done (2026-12-24):** list of missed items presented; the user approved 16b–16h on 2026-12-25. Left out:
  baseline profiles, which need a device.
- **Phase 16b done (2026-12-25):** page *Exported and shared files* (`features/sharing.md`, *History page*).
- **Phase 16c done (2026-12-25):** free-space check for photos and audio clips, message for a full storage when a form is
  saved (`main/robustness.md`). The warning about a remembered password without App lock already existed.
- **Phase 16d done (2026-12-25):** indicators without system animations (`features/progress-feedback.md`,
  *Accessibility*), choices with long texts (`features/capture.md`), thumbnails kept in memory (`main/robustness.md`).
- **Phase 16e done (2026-12-25):** calculation results in the item form (`features/capture.md`, *Item form*); master has
  no calculations, so only tests with a sample calculation show them.
- **Phase 16f done (2026-12-25):** own sections and settings of a domain (`decisions/0007-domain-sections-and-settings.md`);
  master uses neither, so only tests with a sample domain show them.
- **Phase 16g done (2026-12-25):** `BrandConfig` and the previews of the main screens (`main/architecture.md`, *Theming &
  branding*, *Coding conventions*); master keeps its look.
- **Phase 16h done (2026-12-25):** the build runs all tests before it creates a release (`main/release.md`, *Tests before a
  release build*); checked without a device only as a dry run.

### 17. Refactoring
- **Request:** refactor everything built in steps 1–16 for cleaner code: duplication, naming, module boundaries,
  overly complex functions, dead code, test structure. No behaviour changes.
- **How (MUST):**
  1. Analyse the code and present a **plan** to the user: each proposed refactoring, the files involved, why it is
     cleaner, and its risk.
  2. **Wait for the user's approval.** Implement only the approved items; anything not approved is not touched.
  3. Behaviour stays the same: all tests, golden files and screenshot baselines pass unchanged, unless the user
     approved a change.
- **Plan approved 2026-12-25; all phases done the same day**, one commit each, except that 17b and 17c share one: 17a shared
  test support (`decisions/0008-shared-test-support-module.md`); 17b and 17c shared frames for the section forms and lists
  (`main/ui.md`, *Section lists*); 17d shared helpers of the form view models; 17e one run for the export and the
  backup; 17f one frame for the selection dialogs; 17g the queries and tables of `common.db` in one file per area; 17h
  unused code removed; 17i the release scans as part of the release build (`main/scanning.md`).
- **Behaviour changes, each approved:** the two fixes in `CHANGELOG.md` (*Fixed*), and the baseline
  `home_pending_section.png` removed with its test. All other baselines passed unchanged.
- **Open in step 17:** the first run of 17i with the real tools, on the user's computer; so far only fakes were used.

### 18. Legal audit
- **Request:** check the finished app and every dependency for possible legal issues, and print the results for the
  user. Run it last, after step 17, so it audits what will ship; repeat it before each release.
- **Why at this point:** legal problems are found in the final code, dependencies and texts, not in plans.
- **How (MUST):**
  1. Collect the evidence from the code, not only from the docs: the release runtime classpath with every
     transitive dependency and its licence (`./gradlew :app:dependencies --configuration releaseRuntimeClasspath`,
     the AboutLibraries data), the merged release manifest, the string resources of every shipped language, the
     legal texts in `legal/`, the store texts, and the domain specification (*Domain lookup*, CLAUDE.md §1).
  2. Check every area below. For each finding note the evidence (file and line, dependency coordinates or manifest
     entry).
  3. Print the report (format below) to the user. Change nothing; offer to fix the findings in a separate task.
- **Areas to check:**
  - **Dependency licences:** every shipped library and asset against the licence policy (`main/architecture.md`):
    allowed, "ask first" (needs a recorded approval), never (GPL, AGPL, LGPL, non-commercial, …). Approved exceptions
    are still within their recorded scope. Attribution and NOTICE duties are met, and the open-source licenses page
    lists every library and asset with its licence text. Licence changes between versions are noticed.
  - **Data transmission and SDKs:** no `INTERNET` permission, no analytics, crash reporting, ads or other SDK that
    sends data, no network code; nothing in the merged manifest that the docs do not justify
    (`main/privacy-legal.md`).
  - **Permissions and Play declarations:** the merged manifest, the requests and the Play declarations match
    `main/permissions.md`; the Data Safety notes match the real behaviour (`main/release.md`).
  - **Privacy policy and terms:** they describe what the app really does: data handled, photos, audio, QR, encryption,
    export and sharing, retention, delete-all, diagnostics, adults only. Placeholders resolve, versions and effective
    dates are consistent, and every open `TODO(legal-review)` and `TODO(legal-translation)` is listed.
  - **Shipped languages:** legal texts and legally relevant notices (`main/localization.md` §8) exist in every
    shipped language or are listed as missing; machine-translated legal texts are flagged.
  - **Encryption and export control:** the encryption inventory is complete and matches the code; the mass-market
    classification and encryption-restricted distribution countries are flagged for the user
    (`main/privacy-legal.md`, *Encryption & export control*).
  - **Trademarks and third-party names:** the app, exports and store listings follow `main/architecture.md`,
    *Third-party names and logos*, and `features/scanned-codes.md`, *Naming and trademark* (the Denso Wave attribution).
  - **Licence gate, NOTICE and SBOM:** the strict licence gate passes without new exceptions, every `NOTICE`
    attribution is on the licenses page, and the release's SBOM matches the release runtime classpath
    (`main/architecture.md`, *Licence enforcement*).
  - **Vulnerabilities:** the vulnerability scan (`main/scanning.md`) and every finding's decision.
  - **Automated gates:** `checkReleaseCompliance` (manifest and banned SDKs), `checkTerms` and dependency
    verification pass on the release build, and nothing was added to their allow-lists without a recorded approval.
  - **Data inventory:** checked as `main/privacy-legal.md`, *Data inventory* requires.
  - **Store graphics, app name, repository:** screenshots show only our app with synthetic data; the domain app's
    name passed a trademark search; the repository was not shared outside the publisher (`dev/git.md`).
  - **Test data and brand assets:** test fixtures, screenshot content and sample data are generated or our own; every
    domain brand asset has its rights recorded in the domain specification.
  - **Code provenance:** the provenance scan (`main/scanning.md`) and every finding's decision.
  - **Codecs and patents:** no bundled audio, video or image codec library; only platform codecs
    (`features/capture.md`).
  - **Content and copyright:** the terms contain the content prohibitions (rights, nudity, pornography, privacy
    violations, illegal content) and the lossy-copy statement; audio keeps artist and copyright tags.
  - **Age and audience:** 18+ confirmation and terms acceptance before use; the Play target audience is 18+ only.
  - **Domain-specific risks:** the domain legal check (personal data, special-category data, minors, regulated
    calculations such as invoicing, tax or payroll), the domain addendum, and the sensitive flags of the domain's
    fields (*Domain lookup*).
  - **Logs and leaks:** the diagnostics allow-list, no user data in logs, file names, intents, backups or clipboard
    (`main/robustness.md`, `features/storage-encryption.md`).
- **Report format** (printed in the conversation):
  1. **Summary:** counts of blockers, issues and items for the lawyer; whether anything blocks a release.
  2. **Findings table:** area, finding, status (✅ OK / ⚠️ issue / ⛔ blocker / ⚖️ needs a lawyer), evidence,
     recommended action.
  3. **Dependencies table:** coordinates, version, licence, policy class (allowed / approved exception / ask /
     never), attribution done (yes/no).
  4. **Open legal markers:** every `TODO(legal-review)` and `TODO(legal-translation)` with its file.
  5. **For the lawyer:** the questions only a lawyer can answer (jurisdictions, wording, consumer law,
     export control), always including:
     - **Copyright in AI-assisted code:** parts of the code are written with Claude Code (recorded by the
       `Co-Authored-By` trailer of each commit) under the user's direction and review. In some jurisdictions purely
       machine-generated material is not protected by copyright: is the publisher's ownership sufficiently
       documented, and do the terms of use need a clause about it?
     - **European Accessibility Act:** does it apply to this business app in the EU markets where it is sold, and
       what would it require beyond the platform defaults?
     - **Age assurance:** do the target markets (e.g., US states with app-store age-verification laws) require more
       than the yes/no 18+ confirmation and the Play target-audience setting?
     - **Repository history:** should the history with the publisher's details (`dev/local-environment.md`) be
       rewritten before the code is ever shared?
     - **AI tool terms:** the terms under which the publisher uses Claude Code (output ownership, indemnity) are filed
       with the audit report.
  6. A note that the audit is a technical check and not legal advice.
