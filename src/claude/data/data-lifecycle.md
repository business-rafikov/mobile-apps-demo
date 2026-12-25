# Data lifecycle: retention, backup & deletion

## Retention
- Settings → Data → **"Keep records for"** (values and default: `features/settings.md`).
- Retention is based on each record's retention date. By default this equals the creation date. The domain may map it
  to a business date field (`DomainConfig.retentionDateField`, `domain/` [*Domain lookup*, CLAUDE.md §1]).
- Settings → Data → **"Delete expired records"** (`features/settings.md`) sets how often the cleanup runs.
- **When it runs:** whenever the app becomes visible and the last successful cleanup is longer ago than the chosen
  interval (or lies in the future, after a wrong clock), and right after a confirmed setting change. A run that failed (also because the encryption keys cannot be used now)
  or was skipped, because another long operation was running, is made up the next time.
- **While the app stays closed,** a job of the platform's `JobScheduler` (`main/architecture.md`, *Background work*)
  checks every 12 hours, without conditions such as charging. The system chooses the exact time, so two checks can be a day
  apart; the job therefore already cleans up when the interval ends within the next day. It does nothing while the
  next app start still has to delete all data, change the storage encryption or show the key recovery, and while the databases may be damaged (`main/robustness.md`, *Damaged databases*). A cleanup that
  the system stops is repeated at the next check. Code: `BackgroundCleanup` and `CleanupJobService` in `:app`.
- **What it does:** the cleanup asks the domain's record store to
  delete expired items. The domain returns the deleted item IDs, and the common services delete their photos, audio
  clips, category and contact links and drafts (`main/branches.md`, `data/common-db.md`). Then the orphan sweep runs, also when records are kept
  forever, and files left over from sharing are removed. After 500 or more deleted records and tasks, `VACUUM` gives the
  space back.
- Years are calendar years. The custom period is 1 to 36,500 days. A stored period that cannot be read counts as
  "Forever", so nothing is deleted by mistake.
- **Tasks** take part only while **"Delete expired tasks"** (`features/settings.md`) is on: then tasks whose creation
  time is older than "Keep records for" are deleted in the same cleanup, with their photos, audio clips, contact
  links and drafts. Which tables the cleanup touches, and which it never touches: the *Lifecycle* tables of
  `data/common-db.md` and `data/system-db.md`.
  - The job is the same for every interval, so a changed interval needs no re-scheduling. It is not kept across a
    restart of the device; it is scheduled again when the app is opened (decided 2026-12-24).
  - Because of the interval, an expired record can remain on the device for up to one interval after its retention
    period ends, or longer after a restart of the device or a force stop until the app is opened. The privacy policy says so (`legal/<lang>/privacy_policy.md`).
  - Shortening "Keep records for" runs the cleanup immediately after confirmation, whatever the interval.
- **Before shortening retention:**
  1. Show how many records (and, with "Delete expired tasks" on, tasks) will be deleted immediately (the cleanup
     runs right after confirmation).
  2. Require confirmation.
  3. Show a notice that tax and accounting laws in many countries require keeping business records for several years,
     and that the user is responsible for compliance. Keep it neutral; no country-specific periods (`main/localization.md`).
  4. Offer to create a backup first.
  - Nothing is asked when no more records expire than before (a longer period, "Forever"). While another long operation
    runs, a message says so and the setting stays. If the cleanup fails, the setting is kept, and the dialog says so
    and offers another try.
- **Turning on "Delete expired tasks"** follows the same steps as shortening retention (count of tasks deleted
  immediately, confirmation, legal notice, backup offer), then runs the cleanup.
- The logs have their own retention: export and sharing logs (`data/system-db.md`, *Lifecycle*), diagnostics log
  (`main/robustness.md`).

## Backup & restore
Data is local-only and businesses may have legal record-keeping duties, so a backup is the only protection against device loss.
- Settings → Data → **"Create backup"** opens a page of its own (`:feature:export`, operation in `:core:export`):
  - It says what a backup contains and whether it will be protected, with a link to the Security page.
  - **Content:** a ZIP containing a **portable dump** (JSON; never the raw SQLite/SQLCipher files) with two parts, each with its
    own schema version: the common tables marked "included" in the *Lifecycle* tables of `data/common-db.md` and
    `data/system-db.md`, and the domain data (the items, written by the domain's record store), plus the photos and
    audio clips. Settings and drafts are not part of it.
  - **Encryption:** the setting **"Encrypt backups"** (`features/settings.md`; available only while "Allow
    encryption" is on, `features/storage-encryption.md`, *Security page*). When on, the ZIP is AES-256 password-protected (zip4j); the password follows the export password rules
    (`features/export.md`, *Export and sharing encryption*), but is asked for every backup and never remembered. When off, or while encryption is not allowed, the
    backup is a plain ZIP.
  - **Files in the ZIP,** in this order: `manifest.json` (domain ID, both schema versions, time of creation), the
    photos in `photos/` and the clips in `audio/`, `items.json` (domain data), `common.json` (common tables). The
    photos and clips come first, so that the dump lists exactly those that are in the archive: one that was deleted
    or whose file is missing while the backup runs is left out together with its row.
  - Photos and audio clips are streamed and decrypted directly into the archive.
  - The finished file is shared via the share targets (`features/sharing.md`) or saved through the Storage Access Framework
    (`ACTION_CREATE_DOCUMENT`, no storage permission). The subject of an email is that of an export; the body is empty.
  - File name: `features/export.md`, *File naming*.
- **"Restore from backup"**, also a page of its own:
  1. SAF picker for any file type, because some storage apps do not know ZIP files. The picked file is copied into the
     share cache (an encrypted backup stays encrypted there), because reading a ZIP needs random access. The copy is
     deleted after the restore, when the page is left, and at the next start.
     Copying stops with the storage-full message before it would use up the free space.
  2. Password prompt, only for an encrypted backup; a wrong password can be corrected. Decryption always works, also while "Allow encryption" is off.
  3. Check everything before anything is changed: the domain ID, both schema versions, every value of the common dump,
     and that all listed photos and clips are there; each is looked up as it is read, so that a made-up list cannot
     fill the memory. Refuse a damaged file, one that is only partly encrypted (someone
     without the password may have exchanged parts of it), one whose content is larger than it says or whose JSON is nested deeper
     than any backup needs, one with impossible sizes, one with impossible times (before 1800 or after 2200), a backup from a different domain
     app or a newer schema, with a clear message.
  4. Show when the backup was created, and choose merge ("Add to existing data", preselected) or replace.
     - **Merge** matches rows by `id`. For **items** (the domain data), the version with the later `updated_at` is
       kept; on a tie, the existing item stays. A restored row whose other **unique** value already belongs to a different
       existing row is still imported, but without that value; the existing row keeps it. Today this applies only to
       `contacts.device_contact_key` (`data/common-db.md`, *Copy from phone contacts*): the restored contact loses
       its link to the phone contact. The restore never fails because of such a conflict, and the result summary
       states how many links were dropped (a count only, no names).
     - **Times in the future:** a time when something happened (created, changed, taken, exported, shared) that is
       after the moment of the restore counts as that moment, in both modes. Otherwise a wrong clock or a changed backup
       could make a row win against every later change. It is not limited while the device's own clock is evidently
       wrong (before 2026). Deadlines may be in the future.
     - **Common rows** (decided 2026-12-24): contacts, tasks and locations follow the same rule as items. Rows without
       a change time (groups, categories, coordinates, photos, audio clips, log entries) stay as they are on the device.
       Links are united: a link that either side has exists afterwards. Photos and clips that only the backup has come
       after the existing ones of their record.
     - **Contact groups** (`data/common-db.md`, *`groups`*): a restored group whose `id` is not on the device but whose
       type and name equal an existing group's is merged into that group, with its memberships. This keeps the default
       groups of two devices from appearing twice.
     - **Categories** keep their two levels: a restored subcategory whose parent has become a subcategory on the device
       is imported as a main category.
     - **Replace** deletes the items and all common rows that a backup contains, then imports. Settings, the terms
       acceptance and drafts of new records, with their photos and clips, stay.
  5. Confirm, then import. The files are written first; then the rows, in one transaction per database that are nested, so
     that an error in any part leaves all databases unchanged and removes the new files. One invalid
     item refuses the whole backup. The three commits follow directly one after the other; if the process ends exactly
     between them, only some parts are restored, and restoring the same backup again completes it.
  6. Photos and audio clips are re-encrypted according to the current storage-encryption setting. Before that,
     each file must have the structure of its type, and all metadata that `features/capture.md` forbids is removed
     again (EXIF, XMP, comments, tags, creation times), because a backup can be made or changed outside the app. The
     picture and the sound are kept bit for bit (`RestoredMedia` in `:core:data`). A file of another type refuses
     the whole backup.
  7. Afterwards the files no longer used are deleted and the orphan sweep runs (links to items that neither side has).
  - A restore is not resumed after process death: before the import nothing has changed, and the user starts it again.
- **Backup reminder:** a dismissible banner inside the app when no backup was made within the interval
  (`features/settings.md`), shown on the main page with "Create backup" and "Not now". It counts from the latest of: the
  last backup in the sharing log, the last closed reminder, and the first start; a backup still counts after its log
  entry was deleted. Closing it starts the interval again. No system notification, so no notification permission
  (decided 2026-12-24).

## Delete all data
Settings → Data → **"Delete all data"**:
1. Double confirmation, plus device authentication when "Allow encryption" is on. A phone without a screen lock cannot
   authenticate; there the confirmations are enough (decided 2026-12-24).
2. Wipes every table whose *Lifecycle* row says "wiped" (`data/common-db.md`, `data/system-db.md`) and the domain
   items (`domain.db`), with the photo and audio files; and all other local data: the storage usage history and its
   last-check date (`main/robustness.md`), the export cache, the diagnostics log (`main/robustness.md`), the saved
   export password and the keys (`features/storage-encryption.md`).
3. Resets every setting to its default (`features/settings.md`), except the app language.
4. Files that the user saved or sent are not touched, and the terms acceptance stays (`data/system-db.md`, *Lifecycle*).

**How it runs:** the confirmed request is stored and the app restarts; the deletion runs at that start, before any
database is opened, in the order database and attachment files, logs, keys and saved password, temporary files, settings,
diagnostics log. The request is removed last, so an interrupted deletion is repeated at the next start. If a file cannot
be deleted, a screen says so and offers another try; the app does not open before the deletion is complete.
**Code:** `StoredDataWipe` in `:core:data`, `DataWipe` in `:app`.
