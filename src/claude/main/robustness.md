# Robustness, performance & local diagnostics

## Performance
- **Record lists:** Paging 3 with Room `PagingSource`. Never load all records into memory. Design for ≥ 100,000 records
  and ≥ 10,000 photos and ≥ 2,000 audio clips per install.
- **Lists of the other sections** (contacts, groups, tasks, locations, categories) are read whole: they are designed for
  up to about 10,000 entries. The long ones (contacts, tasks, locations) sort and filter off the main thread, and
  typing in the filter does not sort again. Measured 2026-12-25 on the development computer (not a phone) with 10,000
  generated contacts: 14 ms to sort by name, 10 ms per filter run. Sort columns and paging for `common.db` were
  therefore not added; they are the next step if a list feels slow on a real device.
- DB queries: index every column used for filtering, sorting or retention (`retentionDate`, `createdAt`, domain filter
  fields). Check query plans for new list and filter queries.
- **Images:**
  - Decode with downsampling (`BitmapFactory.Options.inSampleSize` / `ImageDecoder` target size).
  - Decoded thumbnails are kept in memory only (LRU, a sixteenth of the app's memory) and never written to files.
    They are dropped when a form deletes their photo or record, and all of them as soon as the app is not visible.
  - Never hold full-resolution bitmaps.
- **Exports and backups** are streamed (records via paged queries, photos and audio clips via streams) directly into the output
  file or ZIP. Memory use must stay flat regardless of the record count.
- All I/O, crypto, export, image and audio work runs off the main thread. Backup, restore, the encryption migration
  and exports run inside the app process (`main/architecture.md`, *Background work*). Their progress bar and cancelling, and the busy indicator of shorter
  actions: `features/progress-feedback.md`.
- Watch for jank: no heavy work in composition. Use stable keys in lazy lists.

### Baseline profiles
A baseline profile lists the code Android compiles at installation, so that the first starts are already fast.
- **Covered:** the start up to the main page, and opening and scrolling the Items list. The start also orders the code
  files of the release (startup profile).
- **Generator:** the module `:baselineprofile`, a separate test app that is never shipped (`decisions/0009-baseline-profile-generator.md`).
  It passes the onboarding of a fresh installation, adds 20 sample items and then drives the app, found by its texts in
  the device's language.
- **Generating:** `./gradlew :app:generateBaselineProfile` with a connected device or emulator with **Android 13 or
  later**. It is run by the user, or by Claude Code only on request like the instrumented tests (`dev/testing.md`). Repeat
  it before a release when the start, the main page or the Items list changed much.
- **Result:** text files in `app/src/release/generated/baselineProfiles/`, which are committed. The release build only
  reads them and never needs the generator; without them it contains the profiles of the libraries alone.
- **Only in master:** the generator uses master's item form and texts. Domain branches inherit the files, because the
  common code has the same names there; code of the domain module is not in the profile.
- **Separate app on the device:** the driven build has the applicationId suffix `.profile`, so it never replaces or removes
  an installed release app and its data.
- **No network access:** the benchmark library asks for `INTERNET` in the generator's own app, only to read performance
  traces; the generator's manifest removes it.

## Low storage & I/O errors
- Before photo capture, audio recording or import, export, backup, restore and encryption migration, check free space
  (`StorageManager.getAllocatableBytes`). Estimate the requirement; the encryption migration needs about 2× the data size.
- On insufficient space: stop cleanly, delete partial output, and show a localized message with the needed amount and a
  hint to free space. Never leave half-written files or DB states.
- **Photos and audio clips:** the camera, a recording and a picked file start only with 30 MB free: enough for the
  camera's picture or the longest recording, its processed copy and the stored file. A finished recording is always
  processed. A picked file that is larger than the free space fails like a full storage.
- **Saving a form** on a full storage says that the storage is full instead of the general message; the entries stay.
- **Photos and clips:** an action whose data or files fail (adding, moving, removing) ends with a message; a photo that
  cannot be read has an empty thumbnail, and a clip that cannot be read is not played.
- **Files chosen in another app:** any error of that app counts as a file that cannot be read or written. A picked clip
  is processed only up to its maximum duration, whatever its header says, and not at all when the platform's codec stops
  answering.
- **Drafts:** a draft that cannot be read now stays offered; only a damaged one is deleted. An existing record that
  cannot be read completely is not opened for editing, so that saving never loses the unread part.
- **The diagnostics log itself:** an entry that cannot be written is lost; recording an error never ends the app.
- **Small writes after the user's action is done** (deleting the draft of a saved or discarded form, the entry of the
  sharing log) never close the app or undo the action when they fail; the failure is only recorded.
- Write files atomically: write to `*.tmp`, `fsync`, then rename.
- Handle `SQLiteFullException`, `IOException` and the cryptographic exceptions explicitly, each with a user message and a diagnostics entry.
  Only the diagnostics entry is needed for a value the app stores for itself and simply asks for or computes again
  (recent countries, the backup reminder's time, a closed notice).
- The platform's photo encoder does not pass on the error of the file it writes to; `PhotoProcessor` does, so that a
  full storage is recognized there too.

### Damaged databases (MUST)
- **A damaged database is never deleted on its own.** The platform's default is to delete it and to create an empty one;
  the app keeps `common.db` and `domain.db`, encrypted or not, until the user decides. `system.db` holds nothing the
  user entered and keeps the platform's default, so that the app can open.
- **Check at every app start** (`StoredDataCheck` in `:core:data`), after the keys and an encryption change and before
  the app shows any data: both databases are opened. Reading a large one completely would take too long, so that is
  done only while damage is suspected: once a database reported damaged content, or such an error ended the app, an
  empty mark file (`noBackupFilesDir/databases_damaged`) stays until a complete check finds both databases intact.
- **Screen instead of the app:** it says that the data is damaged and nothing was deleted, and offers *Close app* and
  *Delete all data* (`data/data-lifecycle.md`), after a confirmation and the device authentication; a backup can be
  restored afterwards. While the databases still open, *OK* opens the app, so that the user can export or back up what
  is left.
- **While damage is suspected, no cleanup runs by itself:** a record that cannot be found could cost its photos.

### Low-storage forecast alert (MUST)
The app warns the user **before** storage runs out, based on how fast the app's own data has been growing.
- **Usage history:** once per calendar day (on the first app start of the day, and in the background job of the
  retention cleanup, `data/data-lifecycle.md`), store one sample:
  - the date
  - the app's data size in bytes: databases plus `filesDir` (photos, audio clips); caches are not counted
  - the device's total and free bytes of the app's data volume
    (`StorageStatsManager.getTotalBytes` / `getFreeBytes` for `StorageManager.UUID_DEFAULT`)

  Keep the last 30 samples (dates after today come from a wrong clock and are dropped) in DataStore (`:core:settings`). Samples contain sizes only: no file names, paths or
  record data.
- **Growth rate:** the app's average daily growth over the samples of the last 7 days:
  `(newest app size − oldest app size) / days between them`. At least two samples on different days are needed;
  with fewer, no forecast is made. A negative result (data was deleted) counts as 0.
- **Forecast:** `projected used = (total − free now) + daily growth rate × 1 day`. The alert condition is
  `projected used > 95% of total`, i.e., at the current pace the device would be more than 95% full within the next
  24 hours. Because the growth rate is never negative, this also covers a device that is already more than 95% full.
  Compute with `Long` byte counts, and only the final comparison as a ratio.
- **Check:** when the app comes to the foreground, at most once per calendar day (device time zone). Inject a
  `Clock` for tests.
- **Alert:**
  - an in-app **closable card** at the top of the main page, above the backup reminder (`main/ui.md`), not a system notification and not a
    blocking dialog
  - localized text in `strings_data.xml` (`main/localization.md`): storage is almost full; at the current pace the device
    may run out of space soon; free up space, or create a backup and delete old records or shorten
    "Keep records for". Show the free space formatted per locale (`Formatter.formatShortFileSize`).
  - actions: **Open storage settings** (`Settings.ACTION_INTERNAL_STORAGE_SETTINGS`), **Data settings** (Settings →
    Data; the page opens at that section), and a **close (×)** button with a content description
  - shown **at most once per calendar day**. Closing hides it for the rest of the day. If the condition is still
    true the next day, it is shown again. The date of the last check is kept in DataStore.
- No data leaves the device. The diagnostics log records only the event code `storage.forecast.alert`, with no sizes.
  When the system cannot tell the sizes, no forecast is made and only an error code is recorded.
- **Tests (`dev/testing.md`):** unit tests for the growth rate and forecast (no history, one sample, samples on the same
  day, negative growth, exactly 95%, just above and below), and for the once-per-day rule with a fake `Clock`
  (shown, closed, next day, condition gone). A screenshot test of the banner (light/dark, RTL, largest font scale).

## Missing Google Play (MUST)
The app runs fully on devices without Google Play services or the Play Store app, or with them disabled, outdated
or updating (devices without Google services, custom ROMs, sideloaded and debug installs, emulators without Google
APIs). Requested 2026-10-07.
- **Never crash or hang:** the app never requires Google Play services or the Play Store at start or for any core
  function. Every call that depends on them (today only the review card, `features/app-review.md`; any later one
  needs an approved dependency first, `main/privacy-legal.md`) is guarded: missing classes or services, failed or
  never-completing tasks, `ActivityNotFoundException`, `SecurityException` and every other exception from them are
  caught, with a timeout where the call can wait. Neither the app nor the device may freeze or crash.
- **Actions the user starts:** when a feature the user opens or taps cannot work because Google Play is missing,
  disabled or outdated, the app shows a localized error that explains it: the feature needs Google Play on this
  device, Google Play is not available or not up to date, and everything else in the app keeps working. The
  message offers no download or update dialog of its own (that would need further Google libraries). Nothing else
  is affected.
- **Automatic requests stay silent:** a request the app makes on its own, without a user action, shows no message
  when Google Play is unavailable and is simply skipped (the review card: `features/app-review.md`).
- **Diagnostics:** an event code only (e.g. `play.unavailable`, *Local diagnostics log*), never the exception text.
- **State (2026-12-24):** only the review card uses Google Play, and only with automatic requests; no action of the user
  needs it yet, so the error message above does not exist yet.
- **Tests (`dev/testing.md`):** unit tests with a fake that reports Google Play as missing, disabled, outdated, failing
  and never answering: no exception escapes, the user-started action shows the error, the automatic request stays
  silent.

## Missing apps and system pages
Every button that opens another app works without that app: when the device has no camera app, no app to choose files or
no app for a link, or the only one does not let other apps open it, a short message says so. A page of the system settings that the device lacks is replaced by the first
page of the system settings.

## Process death & configuration changes
- Every screen survives process death, rotation, language change and theme change without data loss:
  `SavedStateHandle` for UI state, drafts table for form input (`features/capture.md`), persisted state for the encryption migration.
  Exports, backups and restores start over (`features/export.md`, *Running an export*; `data/data-lifecycle.md`).
- Typed passwords are kept in memory only: they survive a rotation, but after process death they are asked again.
- Open confirmations of a deletion or of an encryption change may close after process death; nothing happens without them.
- Background jobs are idempotent and resumable.
- Test with "Don't keep activities" and `adb shell am kill` scenarios (`dev/testing.md`).

## Local diagnostics log (`:core:diagnostics`)
There is no crash reporting SDK (`main/privacy-legal.md`), so field problems are diagnosed through a **local, privacy-safe** log that the user may send manually.

- **What is recorded:**
  - uncaught exceptions (via a default `UncaughtExceptionHandler` that writes the entry and then delegates to the previous handler)
  - handled errors reported through `Diagnostics.report(error, context)`
  - key lifecycle events (app start, migration start/end/failure, failures of background jobs)
- **Entry content (allow-list only):**
  - timestamp (UTC)
  - app `versionName` / `versionCode`, `domainId`
  - Android API level, device manufacturer/model
  - app language and region code
  - storage-encryption on/off
  - exception class name and **stack frames**
  - a developer-defined error code and a non-sensitive context tag (e.g., `export.xlsx.write`)
- **NEVER recorded:**
  - exception messages (these may contain user input)
  - record contents, field values, file names, paths with user data
  - passwords, keys
  - email or phone recipients
  - photos, audio clips
  - free text of any kind
- **Storage:** a ring buffer capped at ~512 KB, or entries older than 30 days are dropped. Encrypted when storage
  encryption is ON. Excluded from backup.
  - **Following the encryption:** turning storage encryption on or off converts the log. It is encrypted as a whole with
    the app's key for secrets (Tink AEAD, `features/storage-encryption.md`).
  - **While the keys cannot be used** (not loaded yet at the app start, damaged or lost), new entries wait in a small
    unencrypted file of at most 64 KB (`main/approvals.md`); they move into the encrypted log as soon as the keys work.
    Without this, the errors that explain a key problem would be lost.
  - An encrypted log that cannot be decrypted is dropped. The log never checks the keys itself, because a failed check
    is recorded in the log again.
- **Send diagnostics** (Settings → About) opens a page of its own (`:feature:export`, because it uses the same sharing
  as exports):
  1. It shows a preview of exactly what will be sent, or that the log is empty.
  2. The buttons above it hand the same text over as a TXT file via the share targets (`features/sharing.md`). The
     default email recipient is the support address from `domain.properties`.
  - The report groups the entries by app version and device; its text is English in every app language, because only
    the developer reads it (`main/approvals.md`). The page around it is translated.
- **Clear diagnostics log** is available alongside it, after a confirmation ("Delete all data": `data/data-lifecycle.md`).
- The privacy policy describes this log (`main/privacy-legal.md`).
- Adding any new recorded field requires updating this allow-list and the privacy policy.
- **Implementation:** `Diagnostics` (`report(error, code, contextTag)`, `event(code)`). Codes and context tags are
  constants matching `[a-z0-9_]+(\.[a-z0-9_]+)*` (max. 64 characters); any other value is stored as `invalid`, so free
  text can never enter the log. Stack frames are recorded as class, method, file name and line only, for the
  exception and up to 4 causes, never via `Throwable.toString()`. `:app` supplies the environment fields
  (`DiagnosticsEnvironmentProvider`), installs the crash handler and records `app.start` in `Application.onCreate`.
  Entries are stored one per line in `noBackupFilesDir/diagnostics/`, rewritten atomically. The storage-encryption
  flag comes from the way the log is stored; it is recorded as off while that is not known yet.
