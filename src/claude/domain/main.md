# Domain specification

> **Ownership:** the `domain/` folder is **domain-owned** (`main/branches.md`). This file is its entry point, not
> the whole specification: domain information is looked up here first, then in the files this page links, then in
> all other files of `domain/` (*Domain lookup*, CLAUDE.md §1). Link every further domain file from here.
> - In `master` it describes the **master domain** and the rules every domain must follow.
> - In a domain branch, the user replaces the *Domain specification* section with the real domain.
>   Keep the *Rules for every domain* section unchanged (it is common).
> - **All domain-specific rules live in `domain/` only** (CLAUDE.md §1): in this file, or in further files in this
>   folder (for example one for the QR formats the domain parses) that this file links. Never in `main/`, `features/` or the common ADRs.

## Rules for every domain (common — do not change in domain branches)
A domain is a module `domain/<domainId>/` (`:domain:<domainId>`). It owns its items (its records), the **domain
database** (`domain.db`) with its one table `items`, migrations and calculations (`main/branches.md`, `data/common-db.md`), and
provides a Hilt-bound `DomainConfig`. Contacts, tasks, categories, item categories, drafts, photos and audio clips are
common (`data/common-db.md`); a domain never redefines them.
- **`fields: List<FieldDefinition>`**, each with:
  - `id` (stable key), label (string resource)
  - `type`: one of the common field types (`main/field-types.md`)
  - `required`, validation rules, input mask, unit or currency
  - `sensitive` flag (e.g., personal data)
  - export flag and default column order
  - participation in calculations
- **`calculations: List<Calculation>`**: `id`, label, input field IDs, pure function implemented in the domain module,
  output type, rounding (`features/calculations.md`).
- **`exportProfiles`**: fields and calculations per format (XLSX / CSV / TXT), order, header labels, summary sheet
  content (`features/export.md`). The domain implements the export-source contract that turns its records into typed rows;
  `:core:export` never reads domain data itself (`features/export.md`, *Module boundary*).
- **`retentionDateField`**: which date drives retention (default: `createdAt`, `data/data-lifecycle.md`).
- **Record store:** the domain implements the record-store contract from `:core:model` over its `items` table, used
  by common code: list and page items (also restricted to a given set of item IDs of any size, `decisions/0006-filtering-by-related-records.md`), load and save, delete by IDs, count and delete expired (before a date), delete all, list
  existing item IDs (orphan sweep), backup dump and restore (`data/data-lifecycle.md`). Drafts are common
  (`data/common-db.md`, `drafts`).
- **Photos per record (MUST be stated):** every record can have several photos. The domain specification states the
  minimum (default 0) and maximum number of photos per record, and `DomainConfig` implements them (`features/capture.md`).
- **Audio clips per record (MUST be stated when the domain has an `AUDIO` field):** the minimum (default 0) and
  maximum number of clips per record and the maximum clip duration, implemented in `DomainConfig` (`features/capture.md`).
- **Limits:** max photo size and quality (`features/capture.md`).
- **Optional:** domain settings (listed in this file), list sort options (the first is the default order), filters
  (only on `BOOLEAN` or `CHOICE` fields) and search fields (`TEXT`, `MULTILINE` or `EMAIL`), which the record store
  implements (`features/records.md`, *Search, sort and filters*), the domain's names of common sections and of the New
  item button and its own sections (`main/ui.md`, *Domain sections and names*; strings in the domain's own files), its
  own look (`BrandConfig`, `main/architecture.md`, *Theming & branding*), OCR (Tesseract, only if the domain requires it:
  fields filled by OCR and languages, `features/capture.md`), non-Gregorian calendar display.
- **Database (MUST):** the domain database `domain.db` holds only the `items` table, described in
  `domain/domain-db.md`, with its own entity, DAO, integer version, migrations and schemas in `domain/<id>/schemas/`
  (`main/branches.md`). Every item has a UUID `id`, which links it to its photos, audio clips, categories and draft in
  `common.db`.
- **Opening `domain.db` (MUST):** the domain opens it lazily through `:core:data`'s `DatabaseOpener` (file `domain.db`),
  so it follows the storage encryption together with `common.db`, and registers a `DomainDatabaseHandle` in the Hilt
  set of `:core:data`, so common code can check whether it is damaged (`main/robustness.md`, *Damaged databases*), close it before deleting
  or migrating its files, and compact it after many deletes
  (`features/storage-encryption.md`, *Encrypted-data cleanup*). A domain module therefore depends on `:core:data` and
  applies `bdm.android.room` (`main/build-logic.md`).
- **Record-store checks:** before writing (save and restore), the store checks every record with the field rules of
  `:core:model` (`main/field-types.md`) and rejects fields it does not store. Whether a phone number is valid for its
  region is checked by the form before saving; the store checks only the E.164 syntax.
- All labels are string resources in the domain module (`domain/<id>/src/main/res/values[-<lang>]/`), in the domain
  topic files `strings_domain_<topic>.xml`, with keys prefixed `domain_` and translations per `main/localization.md`
  (section 4). A domain never adds strings to `core/l10n/` or overrides a common string.
- Forms, list and detail screens, and exporters are **generated from `DomainConfig`**. Common code never references
  domain field names.
- **Tests:** every calculation has unit tests with worked examples supplied by the user. The domain has export golden
  files, record-store contract tests, plus migration tests for every committed `domain.db` schema.
- **Legal check (MUST):** when defining or changing a domain, check whether it introduces personal data,
  special-category data (health, biometrics, etc.), data about minors, or regulated calculations (VAT/fiscal
  invoicing, payroll, financial advice). If so, **stop and flag the legal implications to the user** before
  implementing. Update `legal/<lang>/domain_addendum.md` drafts accordingly.
- **QR content (MUST):** common code stores `QR` fields as scanned-code JSON only (format, text and, for some QRs,
  bytes) and never parses or exports them. A domain
  that needs QR content parses it in its own module, lists the supported formats in its specification below, asks
  the user to confirm parsed values, and exports it only through its own `DomainExportColumn`s
  (`features/scanned-codes.md`, *QR*; `features/export.md`).
- **Barcode content:** common code stores and exports `BARCODE` fields (text and format) but never interprets them.
  A domain that parses barcode content (GS1 elements, internal item codes) does it in its own module and documents
  it here. The domain states the allowed formats of each `BARCODE` field (`barcodeFormats`, default all linear) and
  whether it is sensitive (`features/scanned-codes.md`, *Barcode*).
- **Brand assets:** the records the rule in `main/architecture.md` (*Code provenance*, *Brand assets of domain apps*)
  requires: each asset with its owner and licence, and the trademark search of the app name. Master: the master
  domain layer holds only the sample app name (our own text) and there is no `BrandConfig` of its own; the placeholder launcher icon is our own resource in
  `branding/res/`.
- If the domain needs something the common code cannot express (a new field type, a new export option), that is
  master work (`main/branches.md`). Propose it to the user.
- **Documentation sync (MUST):** every change to the domain module (`domain/<id>/`) or to `domain.properties`
  updates this specification in the same task, so it always describes what the module and the configuration implement
  (`main/branches.md`, *Keeping the documentation in sync*).

## Domain specification

### Master domain (`:domain:master`)
Used to exercise all common features. Never modified in domain branches.

- **Items:** the fields and columns of `items` are in `domain/domain-db.md` (*Master domain columns*): `title`,
  `description`, `rate`, `enabled`, `phone`, `photos`, `voice_notes`, `reference_qr`, `barcode`, in this form order.
- **Field rules** (photo and audio limits, QR and barcode handling, sensitivity): the *Rules* column of the master
  domain columns in `domain/domain-db.md`.
- **Calculations:** none.
- **Export profiles:** XLSX, CSV and TXT export every field with a value column, in form order (`reference_qr` has no
  common columns). Summary: the number of records.
- **Retention date:** the item's creation time (`retentionDateField` = none).
- **List:** shows `title` and `enabled`, keyset-paged with `id` as the tie-breaker. Sort options: *Newest first*
  (`newest`, by `created_at`, the default), *Oldest first* (`oldest`) and *Title A–Z* (`title`, the ICU collation of the
  formatting locale). Filter: `enabled` (Yes, No, Not set). Search: in `title` and `description`. The derived columns
  that serve them: `domain/domain-db.md`, *Derived columns*. The record store rejects other sort options, filters and
  filter values, and a page key of another order.
- **Backup dump** (the domain part of a backup, `data/data-lifecycle.md`), dump version **1**: one UTF-8 JSON object
  `{"items": [ … ]}`, written and read as a stream (platform `JsonWriter` / `JsonReader`), oldest item first. Each
  item has the keys `id`, `created_at` and `updated_at` (epoch milliseconds), `title`, and, only when set,
  `description`, `rate` (plain decimal text), `enabled` (boolean), `phone` (E.164), `reference_qr` and `barcode` (the
  stored scanned-code JSON as a string). Unknown keys, wrong types, duplicate ids and any value that breaks the field
  rules refuse the whole dump (while merging, an id listed again much later is only merged again). Limits of the two times: `data/data-lifecycle.md`, *Backup & restore*. A new dump version keeps a reader for every older one.
- **Domain settings:** none.
- **Section names:** none renamed; the master domain uses the common names (Items, New item, …).

Domain properties: master has no `domain.properties`, so the master domain runs on the defaults in
`domain.defaults.properties` (`main/branches.md`, *Key reference*). No overrides.

### Domain branch: TO BE DEFINED BY THE USER
Replace the master domain section above (in the domain branch only) with:
- purpose and users of this domain app
- `domainId`, supported languages (mirrored in `domain.properties`). Claude Code translates all domain strings,
  store texts and release notes into these languages automatically (`main/localization.md` §10.1, `main/release.md`)
- **Domain properties (MUST):** every key overridden in `domain.properties`, with its value and why it
  differs from the default. Kept in sync with `domain.properties` in the same task as every change to it
  (`main/branches.md`, *Keeping the documentation in sync*)
- the `items` columns in `domain/domain-db.md` (replacing *Master domain columns*), choice option keys and labels
- number of photos per record: minimum and maximum
- if the domain has an `AUDIO` field: number of clips per record (minimum and maximum) and maximum clip duration
- if the domain has a `QR` field: the QR formats it parses, how parsed values are used and confirmed, and its QR
  export columns, if any
- if the domain has a `BARCODE` field: its allowed formats, whether it is sensitive, and any parsing of its content
- calculation formulas, rounding policy and worked examples
- export profiles per format, with example output
- retention date field, domain settings, filters/sorting
- legal notes from the legal check above
