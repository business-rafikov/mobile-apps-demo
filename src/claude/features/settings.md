# Settings (complete list)

Any new setting must be added here with its default. Settings are stored in DataStore (`:core:settings`).
Secrets are stored encrypted (`features/storage-encryption.md`).

**Implemented (build sequence steps 11 and 12):** the Settings page with every setting of General, Security, Export and
Data ("Diacritic-insensitive search" is shown as "Search ignores accents"); the other entries come with the steps of
`dev/build-sequence.md`. How the page works: `main/ui.md`, *Settings section*. Code: `:feature:settings`.

| Section | Setting | Default | Spec |
|---|---|---|---|
| General | App language (also selected on the first onboarding screen) | System default | `main/localization.md` |
| General | Region format (numbers/dates; a country, also selected on the second onboarding screen) | System default | `main/localization.md` |
| General | Theme: System / Light / Dark | System | `main/architecture.md` |
| General | Currency (ISO 4217; all money values in the app) | Currency of the system region | this file, *Currency* |
| General | Icon style: Multicolored / Black and white | Multicolored | `main/ui.md`, *Icons* |
| Security | Allow encryption | Off | `features/storage-encryption.md`, *Allow encryption* |
| Security | Encrypt stored data | Off | `features/storage-encryption.md` |
| Security | Encrypt exported and shared files | Off | `features/export.md` |
| Security | Encrypt backups | On (once encryption is allowed) | `data/data-lifecycle.md` |
| Security | Remember export password / Forget saved password | Off | `features/export.md` |
| Security | App lock | Off | `features/storage-encryption.md`, *App lock* |
| Security | Auto-lock after: Immediately / 1 / 5 / 15 / 30 minutes | 1 min | `features/storage-encryption.md`, *App lock* |
| Export | Default format: XLSX / CSV / TXT | XLSX | `features/export.md` |
| Export | CSV delimiter | Locale-based | `features/export.md`, `main/localization.md` |
| Export | Include photos | Off | `features/export.md` |
| Export | Include audio | Off | `features/export.md` |
| Export | Export language | Same as app | `main/localization.md` |
| Export | Export format region: Same as app / explicit / Machine (ISO) | Same as app | `main/localization.md` |
| Export | Include value keys column | Off | `main/localization.md` |
| Export | Default email recipient / subject template | Empty / localized default | `features/sharing.md` |
| Export | Show pre-export privacy notice | On | `main/privacy-legal.md` |
| Data | Keep records for: Forever / 30 days / 90 days / 1 year / 2 years / 5 years / 10 years / custom (days) | Forever | `data/data-lifecycle.md` |
| Data | Delete expired records: Daily / Weekly / Every 2 weeks / Monthly (30 days) | Weekly | `data/data-lifecycle.md` |
| Data | Delete expired tasks | Off | `data/data-lifecycle.md` |
| Data | Backup reminder: Off / 7 / 30 / 90 days without a backup | 30 days | `data/data-lifecycle.md` |
| Data | Create backup / Restore / Delete all data | – | `data/data-lifecycle.md` |
| Data | Exported and shared files (separate page) | – | `features/sharing.md`, *History page* |
| Data | Diacritic-insensitive search | On | `main/localization.md` |
| About | Privacy policy, Terms of use, domain addendum | – | `main/privacy-legal.md` |
| About | Developer contacts (WhatsApp, Telegram, email) | – | `features/developer-contacts.md` |
| About | Open-source licenses (separate page) | – | `main/architecture.md` |
| About | Send diagnostics / Clear diagnostics log | – | `main/robustness.md` |
| About | App version (versionName) | – | `main/release.md` |
| About | Copyright notice "© <year> [COMPANY_NAME]. All rights reserved." | – | `main/architecture.md` (*Copyright notice*) |

**Email** (Export): the subject is used as entered, without placeholders; while it is empty, the page shows the default
subject of the day. Clearing a field returns to its default. The recipient is not checked.

**Currency** (`data/common-db.md`):
- One currency for the whole app. Every `MONEY` field, money calculation result and task cost uses it, and the UI
  shows it with every financial value (symbol and placement per the formatting locale, fraction digits from the
  currency, `main/localization.md` §6). Exports write it as the cell's currency (`features/export.md`).
- **Chosen at first launch** (`main/localization.md` §3, *Onboarding country and currency*), so it is always present.
  Until then, the currency of the system region is used (the first system locale with a region that has a currency, read
  from the system locale list, not the app language).
- The list shows every ISO 4217 currency in use today with its localized name and code, without withdrawn currencies,
  precious metals and test codes.
- **Changing it never converts stored amounts.** Before every change, a confirmation says that the
  amounts stay the same numbers and are only shown in the new currency.
- A domain may still give a field its own fixed or per-record currency (`main/field-types.md`); those fields ignore
  the setting.

The Security section is the only place for encryption settings (`features/storage-encryption.md`, *Security page*).
Which settings "Delete all data" resets: `data/data-lifecycle.md`, *Delete all data*.

## Unreadable settings
Settings that cannot be read never count as "protection is off".
- **The file cannot be read now** (an error of the storage): reading is tried again every few seconds until it works.
  Until then:
  - the app is locked at its start and after the default auto-lock time, and its windows are secret, as with App lock on.
    A device without a screen lock is not locked out
  - no export and no backup can be created; their pages say why
  - all other settings, such as theme, currency and "Keep records for", have their defaults, so nothing expires
- **The file is damaged:** it can never be read again, so the defaults replace it, but with App lock on. After
  unlocking, a message says that the settings were reset and asks the user to check them; it comes back at every
  start until the user has confirmed it. The stored data stays as it is, encrypted or not; turning on "Encrypt
  stored data" again only brings the setting in line with it. This also holds when the reset happens before the
  settings follow a finished change of the encryption.
- **A setting that cannot be saved** keeps its old value, with a message (`main/robustness.md`, *Low storage & I/O
  errors*). An onboarding step whose answer cannot be saved stays open, so the user can try again.

## Domain settings
A domain may add settings in its own settings section (declared in `DomainConfig`), shown before About with the title
the domain gives it. A setting is on/off or one of several options, has a default, is found by the page's search and is
stored with the common settings. Domain settings are listed in `domain/` [*Domain lookup*, CLAUDE.md §1], not here.
