# `system.db` schema

The schema of the system database: master-owned, in `:core:data`, shared by every domain. Its tables and columns are
documented only here; keeping this file in sync and its automatic check work as for `data/common-db.md`.

## Purpose and rules (MUST)
- `system.db` holds common data that **has no reason to be encrypted** and must **survive encryption changes and the
  encrypted-data cleanup** (`features/storage-encryption.md`): the terms acceptance, the export log and the sharing
  log. None of them contains record data, file contents, file names, recipients, message text or passwords.
- **Always plain SQLite (MUST):** never opened with SQLCipher, never part of the enable/disable encryption migration,
  never deleted by the encrypted-data cleanup. It exists because SQLCipher encrypts a whole database file, so
  encrypted and plain tables cannot share one database (`data/sqlite.md`).
- **NEVER** put record data, attachment metadata, secrets or anything else that "Encrypt stored data" is meant to
  protect into `system.db`; that belongs in `common.db` (`data/common-db.md`) or `domain.db` (`domain/`). Adding a
  table here needs the same check: no user content, and a reason it must survive the cleanup.
- Domains never read or write it; they use no `system.db` table.

## Conventions
- **Room**, database class `SystemDatabase`, file `system.db`, in `:core:data`, opened by `OpenedSystemDatabase`
  (never by `DatabaseOpener.open`, which may add SQLCipher). Entities and DAOs are internal; other modules use the
  services `TermsAcceptanceStore`, `ExportLogStore` and `SharingLogStore`.
- Types, names, IDs, time, booleans, enumerations and bounded strings follow `data/common-db.md`, *Conventions*.

## Tables

### `terms_acceptance`
Every acceptance of the legal documents in onboarding (`main/privacy-legal.md`, *Adults only*;
`main/legal-texts.md`, *Versioning & acceptance*). The latest row is the current acceptance; older rows are kept as
the history of what the user accepted and when.

| Column | Kotlin type | SQLite | Null | Description |
|---|---|---|---|---|
| `id` | `Long` | `INTEGER` | no | Primary key, auto-increment |
| `accepted_at` | `Instant` | `INTEGER` | no | When the user accepted |
| `docs_version` | `String(100)` | `TEXT` | no | The accepted `LEGAL_DOCS_VERSION`, e.g. `terms=1.0;privacy=1.0;addendum=1.2` |
| `language` | BCP-47 `String(35)` | `TEXT` | no | Tag of the language the documents were shown in |
| `is_adult_confirmed` | `Boolean` | `INTEGER` | no | The user confirmed being 18 or older (yes/no attestation, never a date of birth); always `true` in stored rows |

- **Re-acceptance:** `main/legal-texts.md`, *Versioning & acceptance* (compared with the latest row's `docs_version`).
- Lifecycle (kept by "Delete all data" and the encrypted-data cleanup, so the user never accepts again just because of
  them): *Lifecycle* below.

### `export_log`
One entry per completed export (`features/export.md`, *Export log*). Mandatory; no setting or domain disables it.

| Column | Kotlin type | SQLite | Null | Description |
|---|---|---|---|---|
| `id` | UUID `String(36)` | `TEXT` | no | Primary key |
| `exported_at` | `Instant` | `INTEGER` | no | When the file was handed to the target or saved |
| `format` | `ExportFormat` enum | `TEXT` | no | `XLSX`, `CSV` or `TXT` |
| `record_count` | `Int` (≥ 1) | `INTEGER` | no | Number of exported records |
| `target` | `ShareTarget` enum | `TEXT` | no | Target key (*Target keys*) |
| `is_encrypted` | `Boolean` | `INTEGER` | no | The file was an encrypted ZIP |

- **Indexes:** `exported_at` (retention cleanup, newest-first lists).
- Cancelled or failed exports are not logged. No contents, file names or recipients.

### `sharing_log`
One entry per hand-over of a file to another app (`features/sharing.md`, *Sharing log*). Mandatory.

| Column | Kotlin type | SQLite | Null | Description |
|---|---|---|---|---|
| `id` | UUID `String(36)` | `TEXT` | no | Primary key |
| `shared_at` | `Instant` | `INTEGER` | no | When `startActivity` succeeded or the SAF write completed |
| `item_kind` | `SharedItemKind` enum | `TEXT` | no | `export`, `backup` or `diagnostics`; unknown keys read back as `other` (never written) |
| `target` | `ShareTarget` enum | `TEXT` | no | Target key (*Target keys*) |
| `is_via_chooser` | `Boolean` | `INTEGER` | no | The file went through the system chooser (then `target` is the app picked there, or `chooser` when unknown) |
| `target_package` | `String(255)` | `TEXT` | yes | Package of the receiving app when known (direct target or chooser callback); `null` otherwise |
| `mime_type` | `String(127)` | `TEXT` | no | MIME type of the shared file |
| `size_bytes` | `Long` (≥ 0) | `INTEGER` | no | File size in bytes |
| `is_encrypted` | `Boolean` | `INTEGER` | no | The shared file was encrypted |
| `export_id` | UUID `String(36)` | `TEXT` | yes | For `item_kind = export`: the matching `export_log.id`; `null` otherwise |

- **Foreign key:** `export_id` → `export_log(id)`, `ON DELETE SET NULL` (the only foreign key; both tables are in `system.db`).
- **Indexes:** `shared_at`; `export_id`.
- An entry means "handed to the app", never "delivered". Never logged: contents, file names, recipients, subject or
  body, passwords, record data.

### Target keys
Stable keys of the `ShareTarget` enum for `export_log.target` and `sharing_log.target`: the app or channel the file
went to. Direct targets of `features/sharing.md` write their own key. A pick in the system chooser writes the key of
the picked app when its package is one of the packages below, otherwise `chooser`; `sharing_log.is_via_chooser`
records that the chooser was used. The messenger keys cover every service with its own `MSG_*` field type
(`main/field-types.md`), except `MSG_GENERAL`, which has no fixed app. Unknown keys read back as `other`.

| Key | Target | Recognized packages |
|---|---|---|
| `email` | Email intent | – (the email app is in `target_package` when known) |
| `whatsapp` | WhatsApp | `com.whatsapp` |
| `whatsapp_business` | WhatsApp Business | `com.whatsapp.w4b` |
| `telegram` | Telegram | `org.telegram.messenger`, `org.telegram.messenger.web`, `org.thunderdog.challegram` (Telegram X) |
| `wechat` | WeChat | `com.tencent.mm` |
| `facebook_messenger` | Facebook Messenger | `com.facebook.orca` |
| `snapchat` | Snapchat | `com.snapchat.android` |
| `zalo` | Zalo | `com.zing.zalo` |
| `line` | LINE | `jp.naver.line.android` |
| `kakaotalk` | KakaoTalk | `com.kakao.talk` |
| `viber` | Viber | `com.viber.voip` |
| `discord` | Discord | `com.discord` |
| `slack` | Slack | `com.Slack` |
| `chooser` | System chooser, picked app unknown or not reported | – |
| `saf` | Saved through the Storage Access Framework | – |
| `other` | Fallback for unknown keys only; never written | – |

- Service names appear only as plain text, never with logos (`main/architecture.md`). Check the package list when a
  service changes its app; adding a key or package is a schema-compatible change (no schema change: the column
  is `TEXT`), but it updates this table.

## Implementation (`:core:data`)
- `ShareTarget` and `SharedItemKind` hold the stable keys; `ShareTarget.forChooserPick(package)` maps a chooser pick to
  its key.
- Before writing, `Validation` applies the checks of the `common.db` services (`data/common-db.md`, *Services*) and
  also checks package-name syntax, positive record counts, `export_id` only for exports, and that `other` is never
  written.

## Lifecycle
| Table | Retention cleanup | "Delete all data" | Backup | Restore | Encrypted-data cleanup |
|---|---|---|---|---|---|
| `terms_acceptance` | never | **kept** | not included | not touched | **kept** |
| `export_log`, `sharing_log` | entries older than the record retention period, in the same cleanup run | wiped | included (common part) | merged (by `id`) or replaced | **kept** |

Sources: `data/data-lifecycle.md` (retention, backup, delete all), `features/storage-encryption.md` (*Encrypted-data
cleanup*).

## Versioning & migrations
- Current version: **1**, implemented in `:core:data` (`SystemDatabase`, schema
  `core/data/schemas/…SystemDatabase/1.json`).
- Versioned, migrated, exported and backed up like `common.db` (`data/common-db.md`, *Versioning & migrations*).
