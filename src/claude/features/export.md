# Export formats (`:core:export`)

The user selects records (single, multiple, filtered, or all) and the format, then a share target (`features/sharing.md`).
Whether the file is encrypted is set on Settings → Security (*Export and sharing encryption* below). Which fields and calculations appear, and in what order, comes from the domain's
**export profiles** (`domain/` [*Domain lookup*, CLAUDE.md §1]). Language and number formatting of exports: `main/localization.md` (Export localization).

The lists of the other sections (tasks, contacts, groups, categories, locations; `main/ui.md`) are exported the same
way as items: the same formats, settings, encryption and share targets, always with every record the list shows (only
Items has a selection mode). Their columns are master-owned (*Columns of the common sections* below), not the domain's.

## Columns of the common sections
Every column in this order, in every format; linked records appear by their names, sorted and separated by "; ". Never
exported: internal IDs, the last-changed time and the link to a phone contact. There are no summary rows.

| Section | Columns |
|---|---|
| Tasks | description, details, type, severity, done, deadline, cost with its currency, assignee, contacts, items, locations, created |
| Contacts | name, phone, one column per messenger (the general messenger: its name and its value), groups, created |
| Groups | name, type, contacts |
| Categories | name, parent category (empty for a top-level category) |
| Locations | name, latitude, longitude, accuracy in metres and time measured of the newest coordinates, contacts, categories, created |

- **Items linked to a task** are named by the value of the first list field, like in the item selection list; an item
  without that value is left out.
- Photos can be added for tasks and locations, audio clips for tasks; the other sections have no attachments.
- Code: `ListExportSource` (`:core:model`) and one export class per feature module, which hands the listed records to
  `ExportController`; linked names are read while the export runs.

Exports of large record sets are streamed. Never build the whole file in memory (`main/robustness.md`).

## Module boundary (MUST)
`:core:export` implements **only common export functionality** and has **no dependency on any data schema**. The
only data links it knows about are that a record may have **linked photos** and **linked audio clips**.
- **Never** in `:core:export`: domain modules, domain entities or DAOs, `domain.db` or `common.db` tables, SQL,
  domain field IDs or names, calculation logic, or `if`/`when` branches for a particular domain or field.
- **Input:** a domain-neutral export source (a contract in `:core:model`), implemented by the active domain from its
  export profiles (`domain/`). It streams:
  - the column definitions: stable key, localized header label, and cell type (text, number, money with currency,
    percent, date, date-time, boolean, or string code for values that must keep leading zeros or `+`). Which cell
    type a field gets is defined by its field type (`main/field-types.md`)
  - one row of typed values per record, in column order, plus the record's `recordId`
  - optional summary rows (values already calculated by the domain) for the `Summary` sheet and the TXT summary
- **Photos and audio:** for "Include photos" and "Include audio", `:core:export` takes the `recordId`s from the rows
  and gets the linked photos from the common photo service and the linked clips from the common audio service
  (`features/capture.md`, `main/branches.md`). This is its only use of stored data.
- **Owned by `:core:export`:** the XLSX, CSV and TXT writers, cell typing and formatting per export locale,
  formula-injection protection, BOM, delimiters and line endings, streaming, file naming, photo and audio ZIP packaging,
  encrypted ZIP, the "verify results" footer, and writing the export log. All of this is the same for every domain.
- **Owned by the domain:** which records, fields and calculations appear, their order, header labels and summary
  values, and turning its models into typed rows. A domain may add its own columns with `DomainExportColumn`
  (`ExportItem.Domain`) for content common code never interprets, such as parsed `QR` content. `:core:export` writes
  them like any other column; column keys must be unique per profile (`DomainConfigChecker`).
- **`QR` fields:** common code exports nothing for them (`features/scanned-codes.md`, *QR*). QR content in exports is
  domain-specific and documented in `domain/`.
- **`BARCODE` fields:** two string-code columns, the text and the format name (`features/scanned-codes.md`, *Barcode*).
  The format column's header is `<field label>: Format`, with "Format" in the export language
  (`ColumnHeader.BarcodeFormat`).
- A domain adds no export formats of its own; a new format or cell type is master work (`main/branches.md`).
- Tests of `:core:export` use fake export sources, never a real domain (`dev/testing.md`).

## Spreadsheet
- **XLSX** (default spreadsheet format):
  - number and money → numeric cells with number format; money shows its ISO currency code. Spreadsheet apps calculate
    with about 15 significant digits; the file itself holds every digit
  - percent → numeric cell holding the fraction (stored percentage points ÷ 100, so `19.5` is written as `0.195`) with
    a percent number format matching the field's scale (`0%`, `0.0%`, `0.00%`, …). The spreadsheet app then shows
    "19.5 %" in the reader's locale, and formulas and charts work with the real value.
  - date and date-time → date cells in the built-in formats, which every reader sees in their own locale; dates before
    1 March 1900, which spreadsheets number wrongly, are ISO text
  - boolean → text cell "Yes", "No" or "Not set" (for `null`) in the export language
  - string code → **string cells**
  - header row bold and frozen; sheets run from right to left for RTL export languages
  - text longer than a cell can hold (32,767 characters) ends with "…"
  - second sheet `Summary` with calculation results, the generation time and the "verify results" note
- **CSV:**
  - UTF-8 **with BOM**, RFC 4180 quoting, `\r\n` line endings
  - delimiter configurable (`,` / `;` / tab); default per locale (`main/localization.md`)
  - money → the amount; the column right after it holds the ISO currency code, with the header `<field label>: Currency`
    ("Currency" in the export language)
  - percent → the stored percentage points as a plain number (`19.5`), without a `%` sign
  - boolean → "Yes", "No" or "Not set" in the export language; with the Machine (ISO) format region
    (`main/localization.md` §7): `true`, `false` or an empty value
- **Value keys** ("Include value keys", all formats): the added column stands right after its choice column and has the
  stable column key as its header.
- **Formula-injection protection (MUST, both formats):** any cell value starting with `=`, `+`, `-`, `@`, tab or CR:
  - in CSV, is prefixed with `'`
  - in XLSX, is written as an inline string, never as a formula
  - genuine numbers (number, money, percent) are exempt: they stay numeric cells in XLSX and get no prefix in CSV, also
    when negative (decided 2026-12-23)
- **Photos and audio:** not embedded by default. Settings "Include photos" and "Include audio" (independent, both
  off by default): photos and audio clips are packed into a ZIP next to the data file (the ZIP is then the shared
  file), in the folders `photos/` and `audio/`. They are decrypted into the ZIP stream, never to plaintext temp
  files. Their names are the number of the record in the data file and a running number, e.g. `photos/12-1.jpg`.

## Text
- **TXT**, UTF-8, human-readable, one record per block:
  - `Label: value` lines; percent with ICU percent formatting (`19,5 %`), boolean as "Yes", "No" or "Not set" in
    the export language
  - an empty value as "Not set"; further lines of a text are indented, so they never look like another field
  - a separator line between records
  - a calculation summary
  - the generation timestamp
  - the "verify results" footer
- RTL export languages: bidi handling per `main/localization.md`.
- Option: a short, non-sensitive summary in the message body (`EXTRA_TEXT`). **Never** put record data in the
  message body when export encryption is ON.

## Export screen
- Opened by Export on a section list or, for items, in the selection bar (`main/ui.md`, *Section lists*). It first shows
  how many records will be exported.
- **Choices for this export only:** Format, Include photos and Include audio, starting from the saved defaults
  (`features/settings.md`); every other export setting is changed only in Settings (decided 2026-12-24). A switch is
  shown only when the section can have photos or clips.
- One line says whether the file will be protected, with a link to Settings (*Export and sharing encryption*).
- **Create file** shows the pre-export notice when it applies (`main/privacy-legal.md`, *In-app notices*), then the
  progress panel with Cancel (`features/progress-feedback.md`), then the finished file with its format, its size and
  the share targets (`features/sharing.md`, *Targets*).
- While an export runs, Export on a list opens the running one instead of a new one.
- After the app was restarted there is nothing to export any more, so the screen closes.

## Running an export
- One export at a time, in a coroutine of the app process (`ExportRunner` in `:core:export`), so it goes on when the
  user leaves the screen. When Android ends the process, the export ends with it: the partial file is removed on the
  next start (`features/sharing.md`, *Temp-file cleanup*) and the user starts it again (decided 2026-12-24).
- **Free space:** before writing, the size is estimated from the number of records and the bytes of the included photos
  and clips. With too little space nothing is written, and the message names how much to free.
- The file gets its final name only when it is complete; a failed or cancelled export leaves nothing behind. The
  password array is cleared when the export ends.
- What to export (the section and its current filter or selection) is kept in memory only, never stored.

## File naming
`<appShortName>_<yyyyMMdd-HHmmss>_<n>records.<ext>`: ASCII only, `Locale.ROOT` formatting, no personal data,
no translated words (`main/localization.md`). `appShortName` comes from `domain.properties`. A backup has `backup.zip`
instead of `<n>records.<ext>`.

## Export and sharing encryption
- Controlled by the setting **"Encrypt exported and shared files"** (`features/settings.md`; available only while
  "Allow encryption" is on, `features/storage-encryption.md`, *Security page*). The export screen shows one line with the
  current state ("Files will be password-protected" / "Files will not be protected") and a link to the Security page.
- When ON, every export file that leaves the app, through any share target or saved via SAF (`features/sharing.md`), is an
  **AES-256 encrypted ZIP** (zip4j) containing the data file (and photos and audio clips if included). ZIP entry names are ASCII
  only, with the UTF-8 flag set.
- Not affected by this setting: backups have their own setting, "Encrypt backups" (`data/data-lifecycle.md`); diagnostics reports are never
  encrypted, because they contain no user data and the user previews them before sending (`main/robustness.md`).
- While it is **off**, the export screen's state line also says that the file can be read by anyone who gets it,
  including the messaging or email service, and links to the Security page to turn protection on. Turning it off
  after it was on shows the same warning.
- **Password** (asked on the export screen for every encrypted export):
  - minimum 8 characters, strength indicator, show/hide toggle, generator; typed once, because it can be shown
  - generated passwords have 16 characters, without ones that look alike (`0`/`O`, `1`/`l`/`I`)
  - **"Remember export password"** (`features/settings.md`): when on, the password used for the next export is kept
    in the password vault (`features/storage-encryption.md`, *Implementation (`:core:crypto`)*) and pre-filled next
    time; **"Forget saved password"** deletes it.
  - if App lock is off and a password is remembered, show a one-line warning that anyone with access to the
    unlocked phone can export using it
- **User guidance** (localized, shown when encryption is ON):
  - send the password through a **different channel** than the file
  - the recipient needs a tool supporting AES ZIP (e.g., 7-Zip, WinRAR, Keka); the built-in ZIP support of
    Windows Explorer and macOS Archive Utility may not open it
- **NEVER** include the password in the share intent, file name, message body or logs.

## Export log (always kept)
The export log is **mandatory**: every completed export writes one entry. There is no setting to turn it off, and no
domain can disable it.
- Entry: date, format, record count, target and encrypted yes/no, in the `export_log` table of the always-plain `system.db` (`data/system-db.md`). No contents
  and no recipients.
- Written by `:core:export` through the common export-log service when the file has been handed to the share target
  or saved. Cancelled or failed exports are not logged.
- One file has one entry, also when it is shared several times (`SharedExports`): the entry names the first target.
- It follows the retention rules (`data/data-lifecycle.md`). It is never encrypted and survives the encrypted-data
  cleanup (`data/system-db.md`).
- Each time the export file is handed to another app, the sharing log adds an entry that points to this export-log
  entry (`features/sharing.md`, *Sharing log*).
