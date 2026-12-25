# Sharing to Email / WhatsApp / Telegram (`:core:share`)

## Mechanics (MUST)
- Expose export files **only** through `FileProvider`, with authority `${applicationId}.fileprovider` (never
  hardcoded, `main/branches.md`). Path config is limited to `cacheDir/export/` and
  the camera's `cacheDir/tmp/` (`features/capture.md`). Never use `file://` URIs.
- Intent: `ACTION_SEND` with:
  - `EXTRA_STREAM` = the content URI
  - `ClipData` containing the URI
  - `FLAG_GRANT_READ_URI_PERMISSION`
  - the correct MIME type
- MIME types:
  - XLSX: `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`
  - CSV: `text/csv` (fallback `text/comma-separated-values` only if a target rejects it)
  - TXT: `text/plain`
  - ZIP: `application/zip`
- **Package visibility:** declare `<queries>` in the manifest for every target package below and for the `mailto:`
  `ACTION_SENDTO` intent. Otherwise detection fails on Android 11+.
- `EXTRA_SUBJECT` / `EXTRA_TEXT` come from string resources in the **export language** (`main/localization.md`), and never
  contain data when export encryption is ON. Decided 2026-12-24: the default subject is the app name and the date; the
  text names the record count and the format, only for an unencrypted file. Only Email gets a subject and a text.

## Targets
The export screen shows **Email**, **WhatsApp**, **Telegram**, and **More…** (system chooser), and
**Save to device** (the Storage Access Framework: the user picks the folder). A target whose app
isn't installed is hidden, with More… offered instead. Targets show plain-text names with generic icons, never the
services' logos (`main/architecture.md`, *Third-party names and logos*).

| Target | How |
|---|---|
| **Email** | `ACTION_SEND` with attachment, subject and body, plus `intent.selector = Intent(ACTION_SENDTO, Uri.parse("mailto:"))`, so only email apps are offered. Use `createChooser` when several exist. Optional default recipient from Settings → `EXTRA_EMAIL`. |
| **WhatsApp** | `ACTION_SEND` + `setPackage`. Check `com.whatsapp`, then `com.whatsapp.w4b` (Business). If both are installed, let the user pick. WhatsApp opens its contact picker with the file attached. Do not rely on unofficial extras to preselect contacts. |
| **Telegram** | `ACTION_SEND` + `setPackage`. Check `org.telegram.messenger`, `org.telegram.messenger.web`, `org.thunderdog.challegram` (Telegram X). Same picking logic. |

- Package names are kept in one place, so they can be updated without changing flow logic: `ShareTarget` (`:core:data`,
  *Target keys* in `data/system-db.md`), from which `ShareTargets.kt` builds the offered targets. A test compares them
  with the manifest's `<queries>`.
- When two apps of one service are installed, a dialog lists them under the names they have on the device.
- Catch `ActivityNotFoundException` and fall back to the system chooser with a localized message.
- Warn when an email attachment exceeds ~20 MB. Messengers compress media, so photos and audio clips are always sent
  inside files, never as media.

## Sharing log (MUST, always kept)
Every time the app hands a file to another app, it writes one entry to the `sharing_log` table in the always-plain `system.db` (`data/system-db.md`), so the
user has a history of what was shared and where. It is mandatory: no setting turns it off, and no domain can disable it.
- **What is logged:** every share of an export file, a backup and a diagnostics report, through any target: Email,
  WhatsApp, WhatsApp Business, Telegram, the system chooser, or saving through SAF. Opening a developer contact
  (`features/developer-contacts.md`) is not file sharing and is not logged.
- **Entry:** date and time, shared item kind (export / backup / diagnostics), target (the app or channel as a stable
  key, including every messenger with its own `MSG_*` field type; *Target keys* in `data/system-db.md`), whether
  the system chooser was used, the package of the receiving app when known, MIME type, file size, encrypted yes/no,
  and for exports the ID of the matching export-log entry (`features/export.md`).
- **Never logged:** file contents, file names, recipients (including the default email recipient), message subject
  or body, passwords, and record data.
- **When:** after `startActivity` succeeds (or the SAF write completes). With the system chooser, record the app the
  user picked via the chooser's `IntentSender` callback. If no app was picked, record the chooser itself, as soon as the
  app is visible again. Android
  cannot report whether the other app actually sent the file, so an entry means "handed to the app", never "delivered".
  If `startActivity` fails, nothing is logged.
- Written by `:core:share` through the common sharing-log service in `:core:data`. `:core:share` never depends on
  any domain schema.
- It follows the same retention, backup and delete-all rules as the export log (`data/data-lifecycle.md`), and like it
  is never encrypted and survives the encrypted-data cleanup (`data/system-db.md`).

## History page
Settings → Data → **Exported and shared files** shows both logs as one read-only list, newest first
(`:feature:settings`, package `history`). Nothing can be changed, deleted or opened there.
- **One entry per hand-over;** it takes the format and record count from its export-log entry. An export without a
  hand-over entry is listed on its own, and a hand-over whose export entry is gone stays without these two facts.
- **Shown:** date and time, format ("Create backup" / "Send diagnostics" for the other kinds), target, record count,
  file size, encrypted yes/no. A pick in the system chooser shows the name the app has on this device, or "Another app"
  when it is unknown, removed or not visible to this app. Package names are never shown.
- A line above the list says that it does not show whether a file arrived.

## Temp-file cleanup
The receiving app reads the URI asynchronously, so **do not delete immediately after `startActivity`**:
- Delete files in `cacheDir/export/` older than **1 hour** when the app is next foregrounded, and in every
  run of the periodic job, also when no other cleanup is due.
- Clear `cacheDir/export/` completely on cold start. This is the first start of a screen, not of the process
  (`ShareCacheCleaner`): Android also starts the process alone, so that the receiving app can read its file.
- The same class clears the photos and recordings an ended process left in `cacheDir/tmp/`, on the same cold start. **Exception:**
  when Android restores a screen after ending the process, they stay, because the camera may be about to return its
  picture. The periodic job deletes them after **1 day**.
- The periodic job is that of the retention cleanup (`data/data-lifecycle.md`, *Retention*).
- When the file is already gone, the export screen says so and shows its choices again.
