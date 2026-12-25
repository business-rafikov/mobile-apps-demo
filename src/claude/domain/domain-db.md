# Domain database schema

The schema of the **domain database** (file `domain.db`): owned by the active domain module, versioned and migrated
only there (`main/branches.md`, *Databases across branches*; `data/common-db.md`). Every domain has exactly one table, `items`;
all common data (photos, audio clips, contacts, tasks, categories, item categories, drafts) is in `common.db`
(`data/common-db.md`). Linked from `domain/main.md`.

In a domain branch, the user replaces the `items` columns below with the domain's own; the fixed columns (*Fixed
columns*) stay in every domain.

Keeping this file in sync with the domain's entity and its automatic check work as for `data/common-db.md`; the domain
bumps its own version (`main/branches.md`, *Databases across branches*).

## Conventions
- Types, names, IDs, time, booleans, enumerations, money and bounded strings follow `data/common-db.md`,
  *Conventions*.
- One column per field of the domain's `DomainConfig` that stores a value (`main/field-types.md`; `FieldId` = column
  name). `PHOTO` and `AUDIO` fields have no column: their files are linked from `common.db` by `owner_table = items`
  and the item's `id`. `QR` and `BARCODE` columns hold the scanned-code JSON (`features/scanned-codes.md`, *Stored value*).
- An item is the domain's record: forms, lists, exports and retention work on items (`RecordStore`, `main/architecture.md`, *Domain contracts*).

## `items`

### Fixed columns (every domain)
| Column | Kotlin type | SQLite | Null | Description |
|---|---|---|---|---|
| `id` | UUID `String(36)` | `TEXT` | no | Primary key; links photos, audio clips, category links and drafts in `common.db` |
| `created_at` | `Instant` | `INTEGER` | no | When the item was created; retention date unless the domain names a date field |
| `updated_at` | `Instant` | `INTEGER` | no | Last change |

### Master domain columns
| Column (field id) | Field type | Kotlin type | SQLite | Null | Rules |
|---|---|---|---|---|---|
| `title` | `TEXT` | `String(120)` | `TEXT` | no | Required, max 120 characters |
| `description` | `MULTILINE` | `String(10000)` | `TEXT` | yes | Long description; sensitive |
| `rate` | `PERCENT` | `BigDecimal` | `TEXT` | yes | Percentage points, 0–100, at most 2 fraction digits |
| `enabled` | `BOOLEAN` | `Boolean?` | `INTEGER` | yes | Yes / No / Not set (`null`) |
| `phone` | `PHONE_E164` | E.164 `String(16)` | `TEXT` | yes | Sensitive; default region from the formatting locale |
| `reference_qr` | `QR` | scanned-code JSON | `TEXT` | yes | Always sensitive; never parsed in master (export: `domain/main.md`, *Export profiles*) |
| `barcode` | `BARCODE` | scanned-code JSON | `TEXT` | yes | All linear formats; not sensitive |
| *(`photos`)* | `PHOTO` | – | – | – | No column: 0–10 photos per item in `common.db` |
| *(`voice_notes`)* | `AUDIO` | – | – | – | No column: 0–3 clips per item, at most 2 minutes each, in `common.db`; sensitive |


### Derived columns (master domain)
Filled by the record store from the title and description on every save and restore (`decisions/0003-derived-sort-and-search-columns.md`);
never part of the backup dump and never shown or exported.

| Column | Kotlin type | SQLite | Null | Rules |
|---|---|---|---|---|
| `title_collation` | `ByteArray` | `BLOB` | no | ICU collation key of `title` for the locale in `title_collation_locale`; orders the title sort |
| `title_collation_locale` | BCP-47 tag `String` | `TEXT` | no | The locale the key was made for; keys of another locale are rebuilt before a title-sorted list loads |
| `title_search` | `String` | `TEXT` | no | `title` folded for search (`features/records.md`, *Search, sort and filters*) |
| `title_search_plain` | `String` | `TEXT` | no | The same, also without diacritics |
| `description_search` | `String?` | `TEXT` | yes | `description` folded for search |
| `description_search_plain` | `String?` | `TEXT` | yes | The same, also without diacritics |

- **Indexes:** `(created_at, id)` (default order, oldest first, retention); `(title_collation, id)` (title sort);
  `(enabled, created_at, id)` and `(enabled, title_collation, id)` (the same orders behind the filter), so no page of
  the list sorts the table. The search columns are matched anywhere in the text, which no index can serve; the search scans
  the rows the other conditions leave.
- Category links of an item: `item_categories` in `common.db`; related contacts: `item_contacts` in `common.db`.

## Versioning & migrations
- Master domain: version **1** in `:domain:master` (`MasterDatabase`, schema
  `domain/master/schemas/…MasterDatabase/1.json`). Until the first release, the same in-place rule as for `common.db`
  applies (`data/common-db.md`, *Versioning & migrations*).
- A domain starts at version 1 and bumps only in its own module, with manual migrations and migration tests
  (`main/branches.md`).
