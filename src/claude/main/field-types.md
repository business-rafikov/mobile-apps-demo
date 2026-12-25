# Field types

This file is the **single source of truth** for field types: which types exist, and per type the stored value,
input, validation and export cell type. Other files only refer to it. The general mechanisms it relies on are defined
once elsewhere and are not repeated here: locale-aware parsing, formatting and bidi (`main/localization.md`), export cell
types and how they are written (`features/export.md`), money and rounding (`features/calculations.md`), photos, audio clips and
QR and barcode capture (`features/capture.md`).

`FieldType` (in `:core:model`) is a closed set: a domain uses only the types below. The rules of this file are
implemented once, in `:core:model` (`RecordValidator`, `ScanJson`, `MessengerService`, `MessengerContactNormalizer`,
`FieldExportMapper`; `main/architecture.md`, *Domain contracts*); change this file and that code together. Adding a type, or changing how a
type behaves, is master work (`main/branches.md`). Field types are common logic: they never depend on a particular
domain. A domain only chooses a type and its parameters for each field in its `FieldDefinition`s (`domain/` [*Domain lookup*, CLAUDE.md §1]).
The generated form, list and detail screens (`features/capture.md`) and the export source (`features/export.md`) handle every type the
same way in every domain.

## Types

### Basic types

| Type | Stored value | Input | Validation (besides `required`) | Export cell type (`features/export.md`) |
|---|---|---|---|---|
| `TEXT` | `String`, trimmed | single line, text keyboard; LTR field when the input mask is a code (ID, postal code) | max length (domain-defined), optional input mask | text; string code when the input mask is a code |
| `MULTILINE` | `String`, line breaks kept | multi-line text | max length (domain-defined) | text |
| `NUMBER` | `BigDecimal` with the field's scale | numeric keyboard | scale, min/max, sign; optional unit | number |
| `MONEY` | `BigDecimal` with the currency's fraction digits, or integer minor units | numeric keyboard, currency shown | min/max, sign | money with currency |
| `PERCENT` | `BigDecimal` in percentage points (`19.5` = 19.5 %) | numeric keyboard, `%` shown | min/max (e.g., 0–100), scale | percent |
| `DATE` | `LocalDate` (business date) | date picker | min/max date | date |
| `DATETIME` | `Instant` (event) | date and time pickers | min/max | date-time |
| `CHOICE` | one option key | single selection (dropdown or radio) | key must be a declared option | text: label in the export language (+ key with "Include value keys") |
| `MULTI_CHOICE` | set of option keys; no selection = empty set, never `null` | multiple selection (checkboxes or chips) | keys must be declared options; optional min/max count | one boolean column per declared option (see *Multiple choice* below) |
| `BOOLEAN` | `Boolean?`: Yes, No, or `null` (not set) | three-state control: Yes / No / Not set | none (`required` means Yes or No must be chosen) | boolean |
| `PHONE` | `String` as entered, trimmed, digits stored as ASCII | phone keyboard, LTR field | allowed characters (digits, `+`, spaces, `-`, `()`) | string code |
| `PHONE_E164` | `String` in E.164 (`+4930123456`) | phone input control (*Normalized phone numbers*), LTR; shown in international format | must be a valid number for its region (see *Normalized phone numbers* below) | string code (E.164) |
| `EMAIL` | `String`, trimmed | email keyboard, LTR field | syntactic check only (`local@domain`) | text |
| `PHOTO` | nothing in `domain.db`; photos linked by `recordId` | camera or photo picker | photo count per record (`features/capture.md`) | no cell; photos go into the export ZIP with "Include photos" |
| `AUDIO` | nothing in `domain.db`; audio clips linked by `recordId` | record with the microphone, or pick an audio file | clip count per record, maximum clip duration (`features/capture.md`) | no cell; clips go into the export ZIP with "Include audio" |
| `QR` | scanned-code JSON with format `QR` (`features/scanned-codes.md`) | take a picture with the system camera, or pick an image; decoded on the device (`features/scanned-codes.md`, *Capture and decoding*) | format `QR`; text 1–7089 characters; bytes, if present, 1–2953 | no cell in common code; domain-specific only |
| `BARCODE` | scanned-code JSON with a linear format (`features/scanned-codes.md`) | like `QR` | a linear format the field allows; text 1–256 characters; no bytes | string code (text) + string code (format) |

### Messenger contacts (`MSG_*`)
A messenger contact identifies a person or business on one messaging service. Every `MSG_*` type accepts a **phone
number** or a **username / ID**, wherever that service lets people be found by it.

| Type | Service | Phone number | Username / ID | Username / ID rules | Rules status |
|---|---|---|---|---|---|
| `MSG_WHATSAPP` | WhatsApp | yes | username | 3–35 characters; `a–z`, `0–9`, `.`, `_`; starts with a letter; no `.` at the start or end, no `..`; must not start with `www.` or end with a domain ending such as `.com` | secondary sources (usernames rolled out from July 2026) |
| `MSG_TELEGRAM` | Telegram | yes | username | 4–32 characters (5 for normal usernames, 4 for collectible ones); `a–z`, `0–9`, `_`; starts with a letter | official |
| `MSG_WECHAT` | WeChat | yes | WeChat ID | 6–20 characters; letters, `0–9`, `_`, `-`; starts with a letter or `_` | official help |
| `MSG_FACEBOOK` | Facebook Messenger | no | Facebook username or numeric profile ID | username: 5–50 characters; `a–z`, `0–9`, `.`; at least one letter; no `.` at the start or end. Profile ID: digits only | official help |
| `MSG_SNAPCHAT` | Snapchat | no | username | 3–15 characters; letters, `0–9`, `-`, `_`, `.`; starts with a letter, ends with a letter or digit; must not be a phone number | official help |
| `MSG_ZALO` | Zalo | yes (main identifier) | username (legacy: no new usernames since 2022, existing ones still work) | 6–20 characters; ASCII letters and digits, no spaces or accents; also accept `.` and `_` | secondary sources: validate loosely |
| `MSG_LINE` | LINE | yes | LINE ID | lowercase `a–z`, `0–9`, `.`, `-`, `_`; length not officially documented, accept 1–64 | official (characters only) |
| `MSG_KAKAOTALK` | KakaoTalk | yes | KakaoTalk ID | 4–20 characters; lowercase `a–z`, `0–9`, also accept `.`, `_`, `-` | secondary sources: validate loosely |
| `MSG_VIBER` | Viber | yes (main identifier) | public username | rules not published: 1–64 characters, no spaces | unpublished: validate loosely |
| `MSG_DISCORD` | Discord | no | username | 2–32 characters; `a–z`, `0–9`, `_`, `.`; no `..`; must not contain `@`, `#`, `:`, ```` ``` ```` or `discord`; must not be `everyone` or `here` | official |
| `MSG_SLACK` | Slack | no | workspace + member ID | workspace: the subdomain of `<workspace>.slack.com` (`a–z`, `0–9`, `-`). Member ID: `U` or `W` followed by uppercase letters and digits (e.g., `U012AB345CD`) | official help |
| `MSG_GENERAL` | any other service | yes | username / ID | messenger name (required, 1–50 characters, free text) plus the identifier: 1–64 characters, no line breaks | – |

Rules for all `MSG_*` types:
- **Never stricter than the service.** Validation rejects only input that the service can never accept. Where the
  rules are not officially published ("validate loosely"), only the character set and a sanity length are checked.
  Services change their rules: the table was checked on 2026-10-02; update it (in master) when a service changes.
- **Input:** one LTR text field. For types that accept both, a selector **Phone number / Username** (localized; "ID"
  where the service calls it that) sits next to it. It is preselected from the input (a leading `+` means phone
  number, anything else username) and the user can change it, because some IDs consist of digits only.
  `MSG_SLACK` has two fields (workspace, member ID); `MSG_GENERAL` has a messenger-name field before the identifier.
- **Phone numbers** follow `PHONE_E164` exactly (*Normalized phone numbers* below): entered with the phone input
  control, validated with libphonenumber, stored in E.164, shown in international format.
- **Usernames and IDs:**
  - trimmed; a leading `@` is removed
  - stored lowercase where the service treats them case-insensitively (WhatsApp, Telegram, Messenger, Snapchat,
    LINE, KakaoTalk, Discord); otherwise as entered
  - pasting a profile link extracts the identifier: `wa.me/<digits>` (phone), `t.me/<username>`,
    `m.me/<username>`, `snapchat.com/add/<username>`, `line.me/ti/p/~<id>`, `<workspace>.slack.com/team/<member id>`.
    Other links are rejected with a localized error, never stored as they are.
- **Stored value:** the kind (phone or username), the identifier, plus the workspace for `MSG_SLACK` and the messenger
  name for `MSG_GENERAL`. A phone number always starts with `+` and no username can, so the kind is also clear from
  the identifier alone.
- **Export:** string code. One cell with the identifier (E.164 phone number or username; Slack as
  `<workspace>/<member id>`). `MSG_GENERAL` gets two columns: `<field label>: <"Messenger" in the export language>`
  with the messenger name, then the identifier. TXT shows phone numbers in international format.
- **Sensitive:** messenger contacts are personal data (see *Rules for all types*).
- **Names and logos:** labels may name the service in plain text only; **NEVER** a third-party logo, icon or brand
  styling (`main/architecture.md`, *Third-party names and logos*).

## Scanned codes (`QR`, `BARCODE`)
Capture, stored value (scanned-code JSON), validation, export, privacy and naming of both types:
`features/scanned-codes.md`.

## Multiple choice
- **XLSX and CSV:** one column per declared option, in declaration order, with the header
  `<field label>: <option label>` in the export language. Each cell is a boolean: Yes when the option is selected,
  No otherwise.
- **TXT:** one line per declared option, in the same order: `<field label> – <option label>: Yes|No`.
- "Include value keys" (`main/localization.md` §7) adds no extra columns: every column already stands for one option.
  The column's stable key is `<field id>.<option key>`.

## Normalized phone numbers (`PHONE_E164`)
- Parsing, validation and formatting use libphonenumber (`io.michaelrocks:libphonenumber-android`, `main/approvals.md`), on the
  device, without network access. It sits behind the `PhoneNumbers` contract in `:core:model`, implemented in
  `:core:ui`, so `:core:model` stays pure Kotlin.
- **Default region** for numbers entered without `+`: the field's `defaultRegion` (ISO 3166-1 alpha-2) if the domain
  sets one, otherwise the region of the formatting locale (`main/localization.md`).
- Input is accepted only when libphonenumber reports it as a valid number. Otherwise a localized inline error is
  shown; the input is never stored unnormalized.
- **Display:** international format (`+49 30 123456`) in the UI and in TXT exports. Spreadsheet cells hold the E.164
  value as a string code.

### Phone input control
Used for every `PHONE_E164` field, the `phone` column of contacts (`data/common-db.md`) and messenger contacts of the
kind "phone number" (*Messenger contacts*). Decided 2026-10-05; built in build sequence step 7.
- **Typing:** one LTR text field with the phone keyboard. It accepts digits, `+`, spaces, brackets and dashes, so a
  number can be typed or pasted as written on a business card or website.
- **(a) Valid input:** when the text, read as described above (with `+`: as an international number; without `+`:
  in the default region), is a valid number, it is converted and saved as E.164: `+` and digits only, every formatting
  character removed. Examples: `+7 (906) 329-35-56` → `+79063293556`; `01234 567890` with the default region UK →
  `+441234567890`.
- **(b) Invalid input:** when it is not a valid number, the field shows the localized inline error and offers a
  **country dropdown** next to the text field:
  - every country and region libphonenumber supports, listed with its localized name (in the app language) and its
    calling code (e.g. "Russia +7"), searchable by name and code; preselected with the default region;
  - **Recent block:** above the full list, in a separate block with its own divider, the **5 most recently used**
    countries, most recent first, without duplicates and never more than 5. A country counts as used when a phone
    number of that country is saved in any phone input control (case (a) or (b)). The block is hidden while it is
    empty; the full list below still contains every country, including the recent ones;
  - the text field stays editable, so the user can choose the country and remove unnecessary characters, such as
    a national prefix (`8` in `8 (906) 329-35-56`) or extra digits, until the number is correct;
  - the number is then the chosen calling code followed by the digits of the edited text.
- **Validity in (b) (MUST):** the combined number must still be valid for libphonenumber. Until it is, the inline
  error stays and the value cannot be saved. The stored value is always E.164, so only `+` and digits are saved.
- **Display after saving:** the international format, as for every `PHONE_E164` value.
- **Stored recent list:** only the region codes of the recent block (ISO 3166-1 alpha-2), never a phone number, in the
  DataStore `settings` (`main/privacy-legal.md`, *Data inventory*). It is not exported or shared, and "Delete all
  data" clears it.
- The control never changes the stored format, the export or the messenger rule "a phone number starts with `+`";
  it only changes how the value is entered. The `PhoneNumbers` contract in `:core:model` gains what the dropdown
  needs (supported regions with their calling codes, and validation of a calling code plus national digits).

## Rules for all types
- **Canonical storage, local display:** text, numeric, date and choice values are stored and parsed as `main/localization.md`
  §1 and §6 require; the table above only says which canonical type each field type uses. Exception: `QR` and `BARCODE`
  text is stored exactly as decoded (*Scanned codes* above).
- **Money:** a `MONEY` field uses the **app currency** (Settings → General → Currency, `features/settings.md`) by
  default. A domain may instead give it a fixed currency in the field definition, or take it from a `CHOICE` field
  holding an ISO 4217 code (per-record currency, for multi-currency domains only). Scale and rounding:
  `features/calculations.md`.
- **Option keys and labels:** keys follow `main/localization.md` §1 (stable keys); labels are domain string resources.
- **LTR fields:** the types marked "LTR field" are the ones `main/localization.md` §5 renders left-to-right.
- **Empty values:** an optional field without a value is stored as `null` and exported as an empty cell, never as
  `0`, `false` or an empty string placeholder. Exception: a `BOOLEAN` `null` is exported as "Not set"
  (`features/export.md`, boolean cells).
- **Sensitive data:** the `sensitive` flag is independent of the type. `PHONE`, `PHONE_E164`, `MSG_*`, `EMAIL`, `AUDIO` and
  free text usually hold personal data and trigger the domain legal check (`domain/`). `QR` is always sensitive; `BARCODE` is sensitive when it identifies
  people (*Barcode* above).
