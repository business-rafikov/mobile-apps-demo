# Rejections register (MUST)

Options that were considered and rejected, with the reason, so that they are not proposed again without a new
reason. Read the area's entries before proposing an alternative to a documented approach; if a rejected option comes
up again, name the entry and what has changed since.

- **Add** a row in the same task as the rejection (CLAUDE.md §5): the option, why it was rejected, the date and what
  was chosen instead. One or two lines; no history.
- **Revisit** only with a new reason; if the user then accepts the option, mark the row "reversed <date>" and document
  the new approach where it belongs.
- Approvals and the reasoning of larger decisions are kept elsewhere (CLAUDE.md §5). Entries dated before 2026-10-05
  come from the merged ADRs (`decisions/README.md`).

## Build, tooling and compliance
| Rejected | Why | Date | Instead |
|---|---|---|---|
| `buildSrc` for shared build logic | Any change invalidates the whole build; cannot provide settings plugins | 2026-09-30 | `main/build-logic.md` |
| Precompiled script plugins | Typed helpers are harder to share; slower to compile | 2026-09-30 | `main/build-logic.md` |
| detekt 1.23.8 (stable) | Its bundled Kotlin compiler cannot parse the JDK 25 version string of the daemon | 2026-09-30 | detekt 2.0 pre-release (`main/approvals.md`) |
| Running the Gradle daemon on JDK 21 for detekt 1.x | Rejected by the user | 2026-09-30 | detekt 2.0 pre-release |
| Koin or manual DI | The architecture specifies Hilt | 2026-09-30 | Hilt |
| Detekt `ForbiddenMethodCall` / `ForbiddenImport` as gates | Needs type resolution, which the quick check's detekt task lacks | 2026-10-04 | Own gates in build-logic (`main/privacy-legal.md`) |
| Compliance only through the legal audit before release | Finds problems late | 2026-10-04 | Build gates in every quick check |
| External scanning services in everyday builds | Would send code or metadata off the machine | 2026-10-04; release builds excepted by the user 2026-12-25 | Release scans, only as part of the release artifact tasks (`main/scanning.md`) |
| Checksums without signatures for dependency verification | A checksum only proves the artifact did not change after recording | 2026-10-04 | PGP signatures plus SHA-256 (`main/architecture.md`) |
| Filling the tracked `COPYRIGHT` file in place on build | Would put publisher details into a committable file (gate and local-defaults rule) | 2026-10-05 | Template plus generated copy in `app/build/legal/` (`main/architecture.md`, *Copyright notice*) |
| Release tests limited to device-free tests | The user wants all tests, including instrumented ones, before a release build | 2026-10-05 | `main/release.md`, *Tests before a release build* |
| WorkManager, for any background work (exports and all others: 2026-12-24) | Its job data is stored unencrypted, and its manifest brings `ACCESS_NETWORK_STATE`, which the app must never have, and further permissions | 2026-12-24 | Long operations inside the app process with a stored state (`features/export.md`, `features/storage-encryption.md`, `data/data-lifecycle.md`); periodic cleanups with the platform's `JobScheduler`, without a new permission |
| Gradle's test fixtures (`testFixtures`) for shared fakes | Each module would publish its own set, and the fakes need several modules at once | 2026-12-25 | `:core:testing` (`decisions/0008-shared-test-support-module.md`) |

## Branches, configuration and terminology
| Rejected | Why | Date | Instead |
|---|---|---|---|
| One database with a composite version (`COMMON * 1000 + DOMAIN`) and a common record envelope | Domains share almost no schema; needs a master-owned migration factory | 2026-09-30 | Separate databases (`main/branches.md`, *Databases across branches*) |
| A single shared schema version counter | Guaranteed merge conflicts and ambiguous migrations | 2026-09-30 | Separate databases |
| Reserved version ranges per branch | Ranges eventually collide | 2026-09-30 | Separate databases |
| Room auto-migrations | Harder to review; not usable for every case | 2026-09-30 | Manual SQL migrations |
| One shared domain properties file | Merge conflicts whenever master adds a key | 2026-09-30 | Defaults plus overrides (`main/branches.md`, *Domain properties files*) |
| Gradle product flavours per domain in master | Master would know every domain; domain code would leak into master | 2026-09-30 | Domain branches |
| Environment variables or untracked config only | Not reproducible, easy to lose | 2026-09-30 | Local defaults file with a committed template |
| Committing the defaults file with the publisher's details | Puts personal data into git | 2026-10-02 | Local `domain.defaults.properties` (`dev/local-environment.md`) |
| A local file without a committed template | New keys from master would go unnoticed | 2026-10-02 | `domain.defaults.properties.example` |
| A third layer holding only the personal keys | More complex merge for little gain | 2026-10-02 | Two-file merge |
| "Business" as the term for app specializations | Collides with the real-world meaning and the product name | 2026-10-02 | "Domain" (`main/branches.md`, *Terminology*) |
| Naming the generated properties object `DomainConfig` | Already the domain contract | 2026-10-02 | `DomainProperties` |
| Slash branch names (`domain/<id>`, `domain/<id>/<task>`) | The user chose one hyphen scheme for domain and task branches; git cannot hold both `domain/<id>` and a branch below it | 2026-12-23 | `domain-<domainId>` and task branches (`main/branches.md`, *Branch names*) |
| Hyphens or a free name in the domain part of branch names | Rejected by the user | 2026-12-23 | The `domainId` (`main/branches.md`, *Branch names*) |
| Including the base task branch's name in a task branch created from it | Rejected by the user: names stay in the standard form | 2026-12-23 | Standard task branch name; the pull request shows the base (`main/branches.md`, *Branch names*) |
| Claude Code merging its own task branches | Rejected by the user: every change is reviewed | 2026-12-23 | Pull request for the user's review (`dev/git.md`, *Cloud sessions*) |

## Data and storage
| Rejected | Why | Date | Instead |
|---|---|---|---|
| One database owned entirely by each domain, with common tables copied into it | Every branch would reimplement common storage; master fixes would not reach branches | 2026-09-30 | `common.db` + `domain.db` |
| A shared calculation engine (`:core:calc`) | Calculations differ per domain | 2026-09-30 | Per-domain calculations (`features/calculations.md`) |
| Terms acceptance and logs in `common.db` | Lost or asked again after every encrypted-data cleanup | 2026-10-02 | Always-plain `system.db` (`data/system-db.md`) |
| DataStore for the logs | Needs queries, a foreign key and retention deletes | 2026-10-02 | Room in `system.db` |
| Attaching a plain database to the encrypted one | Not supported by Room's one-file-per-database model | 2026-10-02 | Separate `system.db` |
| Contacts and tasks in each domain database | Repeated schema and rules per branch, drift | 2026-10-04 | `common.db` (`data/common-db.md`) |
| Items in `common.db` as key-value rows | Loses typed columns, indexes and domain migrations | 2026-10-04 | `domain.db` `items` |
| Drafts per database | Two draft mechanisms for one form framework | 2026-10-04 | `common.db` `drafts` |
| Per-record currency as the default | More input, mixed currencies in one export | 2026-10-04 | App currency (`features/settings.md`) |
| `task_contacts` replacing the single assignee | The user keeps one assignee plus related contacts | 2026-10-05 | `data/common-db.md`, *`task_contacts`* |
| Roles on contact links (fixed list or free text) | Not needed now; can be added with a migration | 2026-10-05 | Plain links |
| Automatic sync with phone contacts (`READ_CONTACTS`) | Sensitive permission, conflicts between app and phone edits | 2026-10-05 | Pick and copy (`data/common-db.md`, *Copy from phone contacts*) |
| Live link to phone contacts without a copy | Breaks exports, backups and encryption; needs `READ_CONTACTS` | 2026-10-05 | Pick and copy |
| Proto DataStore for settings | Needs protobuf tooling; Preferences DataStore is enough | 2026-09-30 | Preferences DataStore |
| Record search by paging through all records and matching in Kotlin | Too slow at 100,000 records and breaks keyset paging | 2026-10-07 | Folded search columns in the domain database (build sequence step 8, phase B) |
| Attaching `common.db` to `domain.db` to filter items by related records | Ties every domain's queries to the common schema; both files may be encrypted with their own keys | 2026-12-23 | Item IDs in the list query (`decisions/0006-filtering-by-related-records.md`) |
| Dropping unrelated items after a page was loaded | Pages of uneven size, up to reading every item for one match | 2026-12-23 | Item IDs in the list query |
| Sort columns and paging for contacts, tasks and locations | Not necessary: 10,000 entries are sorted and filtered fast enough in memory | 2026-12-25 | Whole lists, off the main thread (`main/robustness.md`, *Performance*) |
| Paging types (`PagingSource`) in the domain contracts | Ties every domain and the pure module to Paging | 2026-10-02 | Own keyset paging (`main/architecture.md`, *Domain contracts*) |
| Contracts without coroutines (callbacks, blocking sequences) | Adapters everywhere for streaming | 2026-10-02 | `Flow` / `suspend` |
| Typed record classes per domain in the contracts | Common code would need generics or reflection per domain | 2026-10-02 | Generic field values |
| Merge restore of items: the backup's version always wins | Can overwrite a newer edit made on the device | 2026-10-06 | Later `updated_at` wins (`data/data-lifecycle.md`) |
| Merge restore of items: the existing version always wins | Can keep an older version than the backup's | 2026-10-06 | Later `updated_at` wins |
| Activity-scoped ViewModels without `hilt-navigation-compose` | Every screen's ViewModel would live as long as the activity | 2026-10-06 | `hiltViewModel()` (`main/approvals.md`) |
| Onboarding without the language screen until step 11 | Breaks the MUST that it is the first onboarding screen | 2026-10-06 | AppCompat pulled forward (`main/localization.md` §3) |
| Onboarding encryption notice without its button until step 11 | Onboarding would differ from its specification | 2026-10-06 | "Allow encryption" pulled forward (`features/storage-encryption.md`) |
| kotlinx-serialization-json for the backup dump | Approved only for scanned-code JSON; the platform streaming API needs no new approval | 2026-10-06 | Platform `JsonWriter` / `JsonReader` (`domain/main.md`, *Backup dump*) |
| Thumbnail files in app-private storage | Further copies of user photos to encrypt, delete and count; the user chose memory only | 2026-12-25 | Thumbnails in memory (`main/robustness.md`) |

## Encryption and keys
| Rejected | Why | Date | Instead |
|---|---|---|---|
| Encryption on by default (storage and exports) | Binds data to the device, a password for every export, blocks screenshots; too much friction for a default | 2026-09-30 | Off by default (`features/storage-encryption.md`) |
| Different defaults for storage and export encryption | The user wants both off | 2026-09-30 | Both off |
| An encryption toggle on the export screen | Spreads security settings over two places | 2026-09-30 | Security page only |
| Backups always encrypted | Encryption without an explicit, confirmed opt-in | 2026-10-02 | "Allow encryption" plus "Encrypt backups" |
| Consent dialog on the first encryption setting instead of a master switch | No single, visible point of consent | 2026-10-02 | "Allow encryption" |
| Repeating the full legal warning in the confirmation dialog | The user chose a short dialog referring to the warning shown above | 2026-10-02 | `features/storage-encryption.md`, *Allow encryption* |
| Tink `AndroidKeysetManager` | Keeps keysets in `SharedPreferences` and may silently create new or unencrypted keysets, hiding key problems | 2026-10-02 | Own wrapped keyset files (`features/storage-encryption.md`) |
| `androidx.security:security-crypto` | Deprecated | 2026-09-30 | Tink + Keystore |
| One keyset for every purpose | Separate keys limit misuse | 2026-10-02 | Data key, files keyset, secrets keyset |
| Resetting data automatically when keys are lost | Deleting data must always be the user's choice | 2026-10-02 | Recovery screen with double confirmation |
| Blocking the app until reinstall after lost keys | Data is lost anyway, with a worse experience | 2026-10-02 | Encrypted-data cleanup |
| Deleting only unreadable rows | Impossible with SQLCipher (whole file encrypted) | 2026-10-02 | Delete all encrypted data |
| Binding the keys to the screen lock or biometrics | Removing the screen lock would destroy the keys; the user keeps keys independent | 2026-10-05 | `features/storage-encryption.md`, *Key management* |
| SQLCipher's legacy `android-database-sqlcipher` | Deprecated | 2026-09-30 | `sqlcipher-android` |
| SQLCipher Commercial, Enterprise or FIPS editions | Proprietary per-product licences; binaries bypass verification and the licence gate; no FIPS requirement | 2026-10-05 | Community Edition only |

## Capture and field types
| Rejected | Why | Date | Instead |
|---|---|---|---|
| One generic attachments table and service for photos and audio | Changes the photo design; the user chose separate services | 2026-10-02 | `photos`, `audio` |
| One "Include attachments" export setting | Audio can be large; users choose separately | 2026-10-02 | "Include photos", "Include audio" |
| Picking audio only (no `RECORD_AUDIO`) | Users would have to record in another app | 2026-10-02 | Record and pick |
| Media3 Transformer for re-encoding | New dependency; platform `MediaCodec` / `MediaMuxer` is enough | 2026-10-02 | Platform codecs |
| Opus instead of AAC | Platform encoding needs API 29; Apple devices cannot play Ogg/Opus; bundled libopus is forbidden | 2026-10-02 | AAC-LC `.m4a` |
| Stripping all audio tags including artist and copyright | Removing copyright management information can conflict with copyright law (e.g., DMCA §1202) | 2026-10-02 | Keep artist and copyright (`features/capture.md`) |
| Bundled codec libraries (FFmpeg, FDK-AAC, libopus, LAME, Media3 decoders) | Patent licensing would fall on the app; FFmpeg's LGPL/GPL is forbidden | 2026-10-02 | Platform codecs only |
| Google's original `libphonenumber` (`com.googlecode.libphonenumber:libphonenumber`) | Loads metadata through Java resources: slow and memory-hungry on Android | 2026-10-02 | `libphonenumber-android` |
| Own phone validation rules | Incomplete and quickly outdated | 2026-10-02 | libphonenumber |
| Storing phone numbers as digits only, without `+` | Schema, export and messenger rules depend on E.164 | 2026-10-05 | E.164 |
| Saving phone numbers that libphonenumber rejects | Stored numbers must be real and dialable | 2026-10-05 | Phone input control, case (b) (`main/field-types.md`) |
| Live scanner with CameraX | Needs the `CAMERA` permission and more libraries | 2026-10-02 | Photo + ZXing |
| Google Play services Fused Location Provider (`play-services-location`) for the locations' coordinates | A banned SDK and a new dependency, uses Google's network location service and needs Google Play services on the device | 2026-10-07 | Android's `LocationManager` (build sequence step 8, *Locations*) |
| Typing a location's coordinates | Not needed | 2026-12-23 | Coordinates only from the device's button |
| A currency dialog in the task form when no currency is set | The currency is chosen at the first launch, so it is always present | 2026-12-23 | Onboarding (`main/privacy-legal.md`) |
| Copying the item form into the tasks and locations features | The same behaviour maintained three times | 2026-12-23 | `:core:forms` (`decisions/0005-shared-record-form-module.md`) |
| Moving the Item form's state holder into the shared record form too | Codes and the domain's record store would complicate the common form | 2026-12-23 | The Item form uses the shared parts only |
| Google code scanner (Play services / ML Kit) | Proprietary terms, sends usage metrics, needs Google Play services | 2026-10-02 | ZXing |
| Parsing common QR formats in common code | Interpreting QR content is domain-specific | 2026-10-02 | Raw text, domain parsing |
| A separate staging folder for photos and clips of unsaved records | A second storage area that encryption, the encryption migration, cleanup, delete-all and the encrypted-data cleanup would all have to cover | 2026-10-07 | Stored by the services under the new record's ID, kept by its draft (`decisions/0001-attachments-before-the-record.md`) |
| Record editing as a route of `:feature:capture`, with thumbnails and playback for the detail screen moved to `:core:ui` | Splits the media code over two modules and makes `:core:ui` depend on `:core:data` | 2026-10-07 | `:core:media` (`decisions/0002-shared-media-module.md`) |
| `androidx.exifinterface` for reading the photo orientation | New dependency; only the orientation is read, which the platform `ExifInterface` (API 26+) reads correctly; re-encoding drops all other EXIF. Rejected by the user; the lint warning stays visible | 2026-10-07 | Platform `ExifInterface` |
| Raw QR text without JSON, `{"raw": …}`, a BLOB, bytes only, always bytes | Ambiguous symbology, lossy text, unreadable backups or redundant data | 2026-10-02 | Scanned-code JSON (`features/scanned-codes.md`, *Stored value*) |

## UI, navigation, localization and branding
| Rejected | Why | Date | Instead |
|---|---|---|---|
| Contacts, tasks and categories reached only from a menu on the Records tab or from Settings → Data | The user wants every section reachable directly from the main page | 2026-10-07 | The main page with all sections (`main/ui.md`) |
| A `country_languages` table in `system.db` for the languages of each country | Fixed reference data; a bundled file needs no schema change, seeding or refresh | 2026-10-07 | The language catalog (`main/localization.md` §2, *Language catalog*) |
| Language data in Kotlin constants (target list in the build logic, groups and countries in `:core:ui`), or group ids repeated in every language entry | The same list in several places drifts apart | 2026-10-07 | The language catalog: `languages.json` and `language_groups.json` (`main/localization.md` §2, *Language catalog*) |
| "Not reviewed by a native speaker" comments in translated files | The user relies on Claude Code's translations | 2026-10-07 | No marking (`main/localization.md` §10.1) |
| Baoulé, Temne, Mende, Susu, Fang, Mooré, Nuer, Makhuwa, Kanuri, Sidamo and Wolaytta as target languages | Claude Code cannot translate them reliably, and the strings include legally relevant texts that ship without review | 2026-10-09 | Removed from the target languages (`main/localization.md` §2) |
| Tày, Nùng, Muong, Maguindanao, Maranao, Tausug, Kadazandusun, Iban, Buginese, Makassarese, Sasak, Tigre, Sukuma, Edo, Tiv, Ibibio, Urhobo, Nupe, Maasai, Kurukh, Khandeshi and Gondi (with their Latin variants) as planned target languages | Claude Code cannot translate them reliably, and the strings include legally relevant texts that ship without review | 2026-10-17 | Removed from the planned additions (`main/localization.md` §2) |
| K'iche', Yucatec Maya, Mapudungun, Kaqchikel, Q'eqchi', Zapotec, Mixtec, Otomi, Garifuna, Miskito, Wayuu, Tachelhit, Tarifit, Kimbundu, Lozi, Ovambo, Herero, Kalenjin, Comorian, Mandinka, Soninke, Tamasheq, Dzongkha, Shan, Karen, Khasi, Hokkien and Hakka as target languages | Same reason | 2026-10-17 | Not planned (`main/localization.md` §2) |
| Cham, Santali, Manipuri, Bodo, Tulu (with their Latin variants) and Zazaki as planned target languages | Same reason: Claude Code's drafts were not reliable enough | 2026-10-17 | Removed from the planned additions (`main/localization.md` §2) |
| Arabic dialect variants (Darija, Egyptian, Sudanese …) as separate languages | One Modern Standard Arabic option is read in every Arabic-speaking region | 2026-10-07 | One Arabic option (`main/localization.md` §2) |
| App-bundle language splits with Play Core's on-demand language download | Needs the Play Core library and a network download before a chosen language works; without it the in-app language picker falls back to English | 2026-10-07 | Language splits off (`main/localization.md` §3) |
| A small bottom navigation bar (3–4 tabs such as Home, Items, Add item, Settings) next to the main page | Two ways to navigate, takes screen height on every screen, only 3–5 tabs fit while domains may add sections | 2026-10-07 | Main page with a New item shortcut and a Home icon (`main/ui.md`, *Navigation*) |
| Main page without bottom bar and without shortcuts | A new item would always take two taps | 2026-10-07 | Same |
| String navigation routes | Hand-parsed arguments, typos fail at runtime | 2026-10-01 | `@Serializable` routes |
| Navigation 3 | Navigation Compose 2.x is the documented, stable choice | 2026-09-30 | Navigation Compose |
| Strings in each module, one file per screen or module, or one large `strings.xml` | Scattered, merge conflicts, hard to translate | 2026-09-30 | `:core:l10n` and domain folders, one file per topic (`main/localization.md`) |
| One shared `branding/` folder edited by master and branches | Merge conflicts on every master change | 2026-10-02 | Three branding layers (`main/branches.md`) |
| Brand resources in the domain modules' own `res/` | Library resources lose to `:app`; priority depends on dependency order | 2026-10-02 | Branding layers |
| Product flavours or build-type source sets as branding layers | Renames every task and multiplies variants | 2026-10-02 | Generated merged resource folder |
| Copying whole files per branding layer | A layer would repeat a file to change one string | 2026-10-02 | Merge per resource |
| Keeping template images and code with an Apache-2.0 attribution | Ships images that are not ours | 2026-10-04 | Own placeholder icon |
| Placeholder icon in the master domain layer | New domain branches would start without an icon | 2026-10-04 | Icon in `branding/res/` |
| Progress notifications for long operations (`POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`) | Need two further permissions; the user chose progress inside the app | 2026-12-25 | Progress on the operation's own screen (`features/progress-feedback.md`) |
| Screens of domain sections in `DomainConfig` | Would make the pure-Kotlin `:core:model` depend on Compose | 2026-12-25 | Screens bound with Hilt (`decisions/0007-domain-sections-and-settings.md`) |
| Settings screens built by the domain | Different look, no search by name, own storage to reset with "Delete all data" | 2026-12-25 | Declared settings on the common page (same ADR) |

## Licences and app review
| Rejected | Why | Date | Instead |
|---|---|---|---|
| Google `oss-licenses-plugin` | Proprietary runtime library; screen does not follow the app theme | 2026-09-30 | AboutLibraries |
| In-house licence collection | Hand-maintained texts go out of date | 2026-09-30 | AboutLibraries |
| A general licence exception for all build and test tools | The user approved JUnit 4 alone | 2026-09-30 | `main/approvals.md` |
| Own rating box with stars that opens the Play listing | Double rating for the user; the user chose Google's card | 2026-10-05 | Google Play In-App Review (`features/app-review.md`) |
| Own rating box storing the rating locally | The rating would never reach Google Play | 2026-10-05 | Google's card |
| Recording review requests in `system.db` and an own spacing schedule | Google decides; nothing to store | 2026-10-05 | Once per app run, in memory |
| Excluding the two Google Play services modules from the review library | The library calls them; the app would crash | 2026-10-05 | Narrow banned-SDK exception (`main/approvals.md`) |
| Downloading licence texts for the open-source licenses page (SQLCipher and its bundled components, Protocol Buffers) | The user prefers links | 2026-12-25 | Links that open outside the app (`main/architecture.md`, *Open-source licenses screen*) |
