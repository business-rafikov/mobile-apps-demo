# Scanned codes (QR and barcodes)

The field types `QR` and `BARCODE` (`main/field-types.md`): the app reads one code from a picture, on the device,
and stores only its format, decoded text and, for some QRs, its byte content. This file is the only place for their
capture, stored value, rules, export, privacy and naming.

## Capture and decoding
- **Capture (no permission):** the system camera (`ActivityResultContracts.TakePicture`) into `cacheDir/tmp/`, or the
  system photo picker (`PickVisualMedia`). **NEVER** declare `CAMERA` for reading codes and never use a live in-app
  scanner.
- **Decoding:** on the device with ZXing `core` (`ScanDecoder` / `ScanImageReader` in `:core:media`), off the
  main thread, from a downsampled image (long edge about 2048 px, `main/robustness.md`). A `QR` field looks for QRs
  only (`decodeQr`); a `BARCODE` field looks only for the linear formats it allows (`decodeBarcode`,
  `FieldConstraints.barcodeFormats`). Light codes on dark backgrounds are retried inverted; barcodes are also tried
  rotated. Nothing is sent anywhere, and no Google Play services or ML Kit scanner is used.
- **The image is never stored:** it is decoded in memory only, the temp file is deleted right after decoding, and the
  picture is never attached to the record as a photo. No EXIF handling is needed because nothing is kept.
- **Results:** exactly one code found → it becomes the field value. No code, several different codes, or an
  unreadable code (damaged, failed check digit) → a localized message and the value stays unchanged. Several copies
  of the same code count as one.
- **Limitations note (MUST):** the screen where the user takes or picks the picture always shows a short note on what
  the on-device reader cannot do, in `strings_capture.xml`. Update the notes whenever the decoder changes.
  - `QR` (`capture_qr_tips_title` / `capture_qr_tips_body`): one QR per picture; the whole QR with its light border
    in the picture; sharp, well lit, not too small, photographed from the front; no reflections, creases or curved
    surfaces; damaged or heavily styled QRs (large logos, low contrast), Micro QR, rectangular QR, QRs split across
    linked codes and other barcode types cannot be read.
  - `BARCODE` (`capture_barcode_tips_title` / `capture_barcode_tips_body`): one barcode per picture; the whole
    barcode with its light margins in the picture; bars sharp and in focus, picture taken straight on, close enough
    that the bars fill much of the width; no reflections or curved surfaces; damaged, cut-off or very small barcodes,
    stacked barcodes and 2D codes cannot be read.
- The decoded content is never logged, not even its length, format or kind (`main/privacy-legal.md`).

## Stored value
Both types store one code read from a picture, in the same JSON shape (`ScanJson` and `FieldValue.Scan` in
`:core:model`):

A linear barcode:

```json
{"format": "EAN_13", "text": "4006381333931"}
```

A QR whose content is not plain UTF-8 text:

```json
{"format": "QR", "text": "…", "bytes": "<Base64>"}
```

- **`format` (required):** the symbology, one `ScanFormat` name: `QR` for a `QR` field; for a `BARCODE` field one of
  the linear formats `EAN_8`, `EAN_13`, `UPC_A`, `UPC_E`, `CODE_39`, `CODE_93`, `CODE_128`, `ITF`, `CODABAR`,
  `GS1_DATABAR`, `GS1_DATABAR_EXPANDED`. The names are stable (stored and exported) and never change. The matrix
  format is named `QR`, never `QR_CODE` (*Naming and trademark*); ZXing's
  own format names are used only inside `ScanDecoder`.
- **`text` (required):** the decoded text, kept **exactly as decoded**: not trimmed, not NFC-normalized (an exception
  to `main/localization.md` §1, because the bytes may matter, e.g., for payment or login codes).
- **`bytes` (optional, Base64):** the QR's byte-mode content, joined across its byte-mode segments. Stored **only
  when it holds more than the text**, i.e., when it is not exactly the UTF-8 encoding of `text` (binary content,
  another character set, or a QR mixing byte mode with other modes). Never present for linear formats: they carry
  ASCII or Latin-1 only, so `text` already holds every byte. It is never the codewords ZXing calls "raw bytes".
- **Nothing else** is ever added to the JSON in common code: no detected kind, no parsed fields, no image. Decoding
  rejects any other key, an unknown format and invalid Base64.
- **Storage:** a domain stores the JSON string in a `TEXT` column of `domain.db` and in backups.
- **Input:** read-only. The user takes or picks a picture, and the decoded code replaces the value; it can be cleared
  or read again, never typed or edited. The text is shown as plain, bidi-isolated text (`main/localization.md` §5).
- **Content is never logged:** `FieldValue.Scan.toString()` shows only the format and lengths
  (`main/privacy-legal.md`).

## QR
- **Name:** the type is called `QR` (*Naming and trademark*).
- **Stored value:** a scanned code with format `QR` (*Stored value*); text up to 7089 characters, bytes up to
  2953 (the QR maximum, version 40, level L).
- **Parsing is domain-specific (MUST):** common code **NEVER** interprets QR content: it does not detect URLs,
  Wi-Fi, contacts, payments or any other format, and it never opens, joins, dials, pays or acts on anything in it.
  A domain that needs the content parses `text` (and `bytes`, when present) in its own module, documents the formats
  in `domain/`, and shows
  parsed values to the user for confirmation before using them (like OCR, `features/capture.md`).
- **Export is domain-specific (MUST):** common code exports no column for a `QR` field. A domain that wants QR
  content in exports defines its own columns with `DomainExportColumn` in its export profiles (`features/export.md`)
  and documents them in `domain/`.
- **Always sensitive (MUST):** QR content can hold secrets such as Wi-Fi passwords, login tokens or payment data. A
  `QR` field must have `sensitive = true` (`DomainConfigChecker` enforces it). Its content is never logged
  (`main/privacy-legal.md`).

## Barcode
- **What it is:** one linear (1D) barcode, such as a product number (EAN, UPC), a shipping or item label (Code 128,
  Code 39, ITF) or a GS1 DataBar. Stacked and 2D codes other than `QR` (PDF417, Data Matrix, Aztec) are not supported.
- **Stored value:** a scanned code with a linear format (*Stored value*); text 1–256 characters (a sanity
  limit: real barcodes hold far less), never `bytes`.
- **Allowed formats:** all linear formats by default. A domain may restrict a field with
  `FieldConstraints.barcodeFormats` (a non-empty set of linear formats, e.g., `{EAN_13, UPC_A}`); the decoder then
  looks only for those formats, and the validator rejects others (`BARCODE_FORMAT_NOT_ALLOWED`).
  `DomainConfigChecker` rejects an empty set, a non-linear format, or `barcodeFormats` on any other type
  (`INVALID_BARCODE_FORMATS`).
- **Validation:** check digits and symbology rules are verified by the decoder; a value that is not a valid scanned
  code (wrong format, empty or too long text, bytes present) is rejected with `INVALID_BARCODE`.
- **Interpretation:** common code does not interpret barcode content (no product lookup, no GS1 element parsing,
  never anything online). A domain that needs it parses `text` in its own module and documents it in `domain/`.
- **Export (common):** two string-code columns: `<field label>` with the text, and `<field label>: Format` (header
  `ColumnHeader.BarcodeFormat`, "Format" in the export language) with the format name, e.g., `EAN_13`. Column keys:
  `<field id>` and `<field id>.format`. Both cells are empty when there is no value. Formula-injection
  sanitizing applies as to every cell (`features/export.md`).
- **Sensitive:** chosen per field with the `sensitive` flag, like `TEXT`. Most linear barcodes hold product or item
  numbers; a domain marks the field sensitive when its barcodes identify people (membership cards, patient
  wristbands).

## Privacy
- **QR:** the picture taken or picked to read a QR is never stored; only the decoded text is kept, in a field that is
  always sensitive. QR content is never logged and never acted on (no opening links, joining networks or paying)
  by common code (*QR*, *Capture and decoding*).
- **Barcodes:** read the same way as QRs; the picture is never stored, only the format and text. Barcode content is
  never logged and never looked up online by common code (*Barcode*).

## Naming and trademark (MUST)
- **NEVER** use the term "QR code" (any capitalization or translation of it) in user-facing text, store listings,
  legal texts, exports, string keys, identifiers or docs. Use "QR" only (type `QR`, e.g., "Reading a QR").
  "QR Code" is a registered trademark of DENSO WAVE INCORPORATED.
  The **only** exceptions are the attribution sentence below, text that states this rule (this section, CLAUDE.md
  and translator comments warning against it), and ZXing's own API names inside `ScanDecoder`.
  **Enforced** by `./gradlew checkTerms` (part of the quick check): a line may use the term only if it contains the
  Denso Wave attribution or the word "never" (a rule statement); ZXing's names are allowed only in `ScanDecoder` and
  its test (`build-logic/settings-plugin/.../compliance/TermCompliance.kt`).
  - **All supported languages (MUST):** the check also covers the term's translations in every translated file, and
    **every language in the build's `supportedLanguages`** must have an entry, so a domain branch is checked in all
    of its languages (master: its own list). Decided and implemented 2026-10-05.
    - **Forbidden terms per language:** build-logic keeps, per primary language, the ways that language writes the
      term (e.g., `code QR`, `código QR`, `QR-код`, `QRコード`, `QR码`, `QR 코드`, `رمز QR`), matched
      case-insensitively with any separator, and the approved wording with "QR" only. The list covers every language
      of the *Common languages* list (`main/localization.md` §2) and the most common other languages.
    - **Missing language fails:** a language in `supportedLanguages` without an entry fails the check, so a new
      language cannot ship unchecked. Adding the entry is master work, together with adding the language to the
      *Common languages* list; never in a domain branch (`main/branches.md`).
    - **Scope:** the files of each language: string resources (`values-<lang>…/`, `values-b+<lang>…/`), legal texts
      (`legal/<lang>/`), store listings and release notes (`store/<lang>/`). The English term is still checked in
      every file.
    - **Allowed lines** stay as above: the translated Denso Wave attribution (it keeps the Latin "DENSO WAVE") and
      lines that state the rule. Rule statements are written in English, so the "never" exception needs no
      translation.
- **Trademark attribution (MUST):** "QR Code is a registered trademark of DENSO WAVE INCORPORATED." appears on
  Settings → About → Open-source licenses (`about_trademark_qr` in `strings_about.xml`) and in every store listing
  (`main/release.md`). `TODO(legal-review)`: wording and placement.
