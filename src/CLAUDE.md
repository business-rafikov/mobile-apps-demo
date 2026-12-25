# CLAUDE.md — Business Data Capture App (Android)

This file is loaded in every Claude Code session. It holds the rules that always apply and an
index of detailed specifications in `claude/`.
If a request conflicts with a rule marked **MUST** or **NEVER**, stop and ask the user before proceeding.

---

## 1. Repository rules (MUST — read first)

### Working directory
- Claude Code runs from the `src/` directory of this repository. `src/` is the Gradle root
  and contains the entire app, including `claude/` (with the legal texts and the translation glossaries), `store/`,
  `branding/` and `tools/` (developer scripts and the optional git hook), plus the domain properties files `domain.defaults.properties` (local, never committed),
  `domain.defaults.properties.example`, `domain.properties.example` and (in domain branches only) `domain.properties`.
  **All paths in this file are relative to `src/`.**
- **Documentation layout (`claude/`):** `product.md` holds the product summary, `main/` holds the cross-cutting rules (architecture, build logic, approvals and rejections registers, permissions, release scans, branches, field types,
  localization, privacy, legal texts, release, robustness), `data/` the stored data (the `common.db` and `system.db` schemas,
  data lifecycle, SQLite background), `dev/` the developer workflow (local environment of a checkout, git, testing, build sequence, large runs), `features/` the
  specifications of individual features, `legal/` the legal texts (`legal/<lang>/`), `i18n/` the translation glossaries, `decisions/` the ADRs, and `domain/` the domain specification (domain-owned; entry point
  `domain/main.md`). Inside `claude/`, documents refer to each other relative to `claude/` (e.g.,
  `main/localization.md`, `features/export.md`, `domain/`, `decisions/README.md`); all other paths there are
  relative to `src/`.
- **Documentation lives only in `claude/` (MUST):** every rule, specification, procedure and explanation of this
  project goes into a file under `claude/`. Outside `claude/`, a `README.md` is allowed only as a **short pointer**:
  a sentence or two on what the folder holds, and links to the relevant sections in `claude/`. **NEVER** put rules or
  explanations into READMEs or other files outside `claude/`; when one grows beyond a pointer, move its content into
  `claude/` and link it. **Configuration files** (`domain.defaults.properties`, `domain.defaults.properties.example`,
  `domain.properties.example`, `domain.properties`) hold **no documentation at all**: only the keys, their values, plain section headings and a
  header comment that references the relevant documents in `claude/`. Never add explanations, formats or rules as
  comments there. Not affected: `CLAUDE.md` itself, the legal texts in `claude/legal/<lang>/` and the glossaries in `claude/i18n/` (they are content),
  the changelogs, and code comments that explain the code next to them.
- **Product summary (MUST):** what the app is, for whom, its main capabilities and what is out of scope live **only**
  in `claude/product.md`. Every change to this information goes there; **NEVER** repeat or extend it in `CLAUDE.md`,
  other `claude/` documents or READMEs (they link `claude/product.md` instead). Read it at the start of a task that
  needs the product context.
- **Single source of truth (MUST):** every detail of the documentation (rule, value, default, limit, option list,
  required wording, procedure, list) is written in **exactly one place**, its *home*: the document of its area.
  Every other document only links to it (`` `file.md`, *Section* ``), naming the detail in a few words; it **NEVER**
  restates its values, wording, steps or conditions. Homes:
  - setting names, options and defaults → `claude/features/settings.md`; the behaviour a setting controls → the
    feature document;
  - tables, columns and the lifecycle of each table → the schema documents (`claude/data/`, `claude/domain/`);
    procedures (retention, backup, restore, delete all) → `claude/data/data-lifecycle.md`;
  - permissions → `claude/main/permissions.md`; QR and barcodes → `claude/features/scanned-codes.md`; legal-text
    handling → `claude/main/legal-texts.md`; which in-app texts are legally relevant → `claude/main/privacy-legal.md`;
  - approvals and rejected options → their registers (§5); commands → §4; domain-specific details →
    `claude/domain/` only, and common rules never only in domain-owned files.
  `CLAUDE.md` itself holds only one-line summaries of MUST rules with a link to their home (§2) and the rules of this
  section.
- **Recheck on every documentation change (MUST):** whenever a task changes a `.md` file, before finishing: for each
  detail added or changed, search all documents for it (its key terms and values); if it is also written elsewhere,
  keep it only in its home and replace every other occurrence with a link. `checkSourceCompliance` (part of the quick
  check and the pre-commit hook) also fails when two documents in `claude/` share a prose passage of 12 or more words;
  it cannot see paraphrases, so the manual recheck stays required.
- **Exhaustive documentation (MUST):** `CLAUDE.md` and `claude/` together describe the **whole** project at the
  **business and architecture level**, so completely that it could be re-implemented from them alone, without any
  source file:
  - **Business level:** every feature, screen, user-visible behaviour, rule, setting, limit, calculation, data that
    is stored, exported or shared, legal and privacy behaviour, and every domain rule (`claude/domain/`).
  - **Architecture level:** every module and its responsibility, module boundaries and dependencies, the domain
    contracts, data schemas, storage, encryption and key handling, build and branch model, the chosen libraries,
    and every significant decision (ADRs, the approvals register and the rejections register).
  - **Not documented:** code-level detail (class internals, signatures, private helpers, regexes, string keys and
    texts, test cases). The code is the reference for that; never copy it into the docs.

  **Every change to the repository updates these documents in the same task** whenever it adds or changes anything
  at these two levels, in the existing document of its area. A task that leaves such a change undocumented is not
  done (§6).
- **Domain rules live only in `claude/domain/` (MUST):** every domain-specific rule or specification (fields,
  calculations, export profiles, QR formats, domain settings, legal notes, …) goes into `claude/domain/`, in
  `main.md` or in further files there, which `main.md` links. **NEVER** put domain-specific rules into `CLAUDE.md`,
  `claude/main/`, `claude/features/` or the common ADRs (`claude/decisions/`); those hold only common rules.
- **Domain lookup (MUST):** the domain specification is the **whole `claude/domain/` folder**, not one file. Every
  reference to `domain/` or `claude/domain/` (in this file, in `claude/`, in ADRs and in code comments) means that
  folder and is resolved like this whenever domain information is needed (fields, calculations, limits, export
  profiles, settings, QR formats, legal notes, …):
  1. Read `claude/domain/main.md`, the entry point.
  2. Read the files in `claude/domain/` that `main.md` links for the topic.
  3. If the information is still missing, search all other files in `claude/domain/`.
  4. If it is not there, it is not specified: ask the user. Never guess, and never take it from another domain, from
     `claude/main/` or `claude/features/`, or from existing domain code.
- **Configuration and domain documentation sync (MUST):** documentation is updated in the same task as the change
  it describes:
  - a change to `domain.defaults.properties.example` or `domain.properties.example` (master) → the key reference in
    `claude/main/branches.md` (*Domain properties files*) and every `claude/` document that describes the key;
  - a change to `domain.properties` (domain branch) → the domain properties section in `claude/domain/`;
  - a change to a domain module `domain/<id>/` → the domain specification in `claude/domain/`.

  Details: `claude/main/branches.md`, *Keeping the documentation in sync*.
- **NEVER** create, modify, move or delete files outside `src/`. If a change outside `src/` seems necessary, stop
  and ask.
- **Reading is limited to this list (NEVER read outside it):** NEVER read, search or list any file or directory
  outside the paths below (Read tool, `cat`, `grep`, `find`, `ls` and the like). Paths starting with `./` are
  relative to the repository root (the parent of `src/`). If anything else seems necessary, stop and ask the user,
  naming the exact path and the reason. Programs started by approved commands (`./gradlew`, `git`, `python3`) may
  read what they need themselves.
  - `./src/`: the project (read and write).
  - `./.git/`: only through `git` commands (`claude/dev/git.md`), never opened directly.
  - `/tmp/claude-<user id>/`: Claude Code's scratchpad (read and write).
  - `~/.claude/projects/`: only the folders of this repository's sessions: memory (read and write), session
    transcripts and saved tool outputs (read only).
  - The Android SDK directory named by `sdk.dir` in `./src/local.properties` (usually `~/Android/Sdk/`): read only.
  - `~/.gradle/`: Gradle caches and wrapper, read only.
  - **NEVER** read `./notes/`, not even for context.

### Local environment check (MUST, every session)
- At the start of **every** session, before working on the first request, check the manually created local files
  and local settings listed in `claude/dev/local-environment.md` (*Session check*) and show the user a warning for
  each problem found: the file or setting, what is wrong, and how to fix it. Then continue with the request.
- Check only presence and keys; **never** print the values of these files. The check never creates or edits them; it
  only warns (creating `domain.defaults.properties` follows `claude/dev/local-environment.md`). Exception: when the
  pre-commit hook is not enabled, propose enabling it and enable it on the user's yes; in a cloud session, enable it
  without asking (`claude/dev/git.md`, *Pre-commit hook*).

### Branches
- Each domain app lives in its own domain branch. Functionality common to all
  domains lives in `master`. See `claude/main/branches.md` for what a domain branch may change and for the
  branch names (*Branch names*).
- **Cloud sessions (MUST):** Claude Code works on its own task branch, commits and pushes only that branch, and
  opens a pull request for the user's review; it **NEVER** merges. → `claude/dev/git.md` (*Cloud sessions*)
- **Terminology (MUST):** "domain" names everything specific to one specialization of the app (domain branch, domain
  app, domain module, domain properties, domain-owned). **NEVER** use "business" for these concepts in code, files or
  docs; it only describes the real world (business users, business records) and product names.
  → `claude/main/branches.md`, *Terminology*.

---

## 2. Non-negotiable rules (summary — details in the linked files)

- **NEVER** copy code from external repositories, articles or answers verbatim. If an implementation is adapted from
  a known source, name the source and its licence and ask the user before including it.
  → `claude/main/architecture.md` (*Code provenance*)
- **NEVER** use code or resources from decompiled or reverse-engineered apps, proprietary or leaked sources, not even
  as a reference for an adaptation. → `claude/main/architecture.md` (*Code provenance*)
- **NEVER** use downloaded files, real personal data or copyrighted media as test fixtures, screenshot content or
  sample data; generate them or use our own. → `claude/main/architecture.md` (*Code provenance*)
- **NEVER** bypass, disable or weaken a compliance check (manifest gate, banned SDKs, licence gate, term check,
  dependency verification, exact decimals) or add to its allow-lists without the user's approval.
  → `claude/main/privacy-legal.md`, `claude/main/architecture.md`
- **NEVER** add the `INTERNET` permission (`claude/main/permissions.md`), or any SDK that transmits data (analytics, crash reporting,
  ads), without explicit user approval. → `claude/main/privacy-legal.md`
- **NEVER** log or leak user data: logs, file names, intent text, backups, caches, clipboard.
  → `claude/main/privacy-legal.md`, `claude/features/storage-encryption.md`
- **NEVER** use `Float`/`Double` for money or exact quantities. → `claude/features/calculations.md`
- **NEVER** implement custom cryptography, and never use `androidx.security:security-crypto`
  (deprecated). → `claude/features/storage-encryption.md`
- **NEVER** use any SQLCipher edition other than the open-source **Community Edition**
  (`net.zetetic:sqlcipher-android` from Maven Central): no Commercial, Enterprise or FIPS edition and no
  Zetetic-supplied binary. → `claude/features/storage-encryption.md` (*SQLCipher edition*); gate:
  `claude/main/privacy-legal.md` (*SQLCipher edition gate*)
- **NEVER** hardcode user-facing text or use locale-unsafe formatting or parsing. → `claude/main/localization.md`
- **NEVER** add a dependency without asking the user first. → `claude/main/architecture.md`
- **NEVER** implement any step of the master build sequence (or part of one) without a direct command from the user
  naming that step, or an approved large-run plan naming it (`claude/dev/large-run.md`); finishing a step never
  authorizes the next. The sequence only builds the initial master version;
  once it is complete, no work follows it. → `claude/dev/build-sequence.md`
- **NEVER** use third-party logos, icons or brand styling; service names only as plain text, never implying
  endorsement. → `claude/main/architecture.md`
- **NEVER** write "QR code" anywhere (text, strings, keys, docs); use "QR" only. Exceptions: the Denso Wave
  trademark attribution and text stating this rule. → `claude/features/scanned-codes.md`
- **NEVER** bundle an audio, video or image codec library (e.g., FFmpeg, FDK-AAC, libopus). Use only platform codecs.
  → `claude/features/capture.md`
- **NEVER** request storage or media permissions. Use the system photo picker, `FileProvider` and SAF.
  → `claude/main/permissions.md`
- **NEVER** read, create or modify signing keystores or `keystore.properties`. → `claude/main/release.md`
- **NEVER** write publisher details into `COPYRIGHT`: it is a template with placeholders, filled from the domain
  properties into `app/build/legal/COPYRIGHT` on every build. → `claude/main/architecture.md` (*Copyright notice*)
- **MUST** strip EXIF from every stored photo, and strip metadata from every stored audio clip, except artist and
  copyright. → `claude/features/capture.md`
- **MUST** sanitize every exported cell against formula injection. → `claude/features/export.md`
- **MUST** pass all tests before every release build: the quick check, the screenshot verification and the
  instrumented tests. A request for a release build is also the explicit request to run the instrumented tests; without
  a device or emulator, or with any failing test, no release build is made. → `claude/main/release.md`
  (*Tests before a release build*), `claude/dev/testing.md`
- **MUST** compile the affected modules and tell the user to run Android Studio's "Sync Project with Gradle Files"
  at the end of every task that changes Gradle files, the version catalog, `build-logic/` or the module or source-set
  layout; Claude Code cannot run the sync itself. → `claude/dev/local-environment.md` (*Android Studio Gradle sync*)
- **MUST** run the release scans (vulnerabilities and provenance) before every release build, after checking that
  every scan tool is installed; a missing tool is reported to the user to install, never installed by Claude Code.
  → `claude/main/scanning.md`

---

## 3. Documentation index — read the relevant file BEFORE working on that area

| File | Read when working on |
|---|---|
| `claude/product.md` | Product summary: what the app is, for whom, main capabilities, out of scope |
| `claude/dev/initial-local-deployment.md` | Manual steps after cloning the repository to a new computer |
| `claude/dev/local-environment.md` | Local environment of a checkout: local, untracked files (`domain.defaults.properties`), session check, cloud sessions; when Android Studio needs a Gradle sync |
| `claude/dev/git.md` | Git (single source of all git rules; read before running any git command other than the read-only ones): branches, allowed commands, staging, deleting files, commit message prefixes |
| `claude/dev/build-sequence.md` | The one-time 18-step sequence for building the initial master version: step status and carry-over items |
| `claude/dev/large-run.md` | Large runs ("Continue build sequence" without a step, "large run", "night session"): planning with all questions first, unattended work, stopping |
| `claude/main/architecture.md` | Tech stack, modules, coding conventions, dependencies, theming/branding |
| `claude/main/approvals.md` | Approvals register: every user approval (dependencies, licence and gate exceptions, permissions, tools, local settings) |
| `claude/main/rejections.md` | Rejections register: rejected options with their reasons; read before proposing an alternative |
| `claude/main/build-logic.md` | Gradle build structure: `build-logic/`, the `bdm.*` convention plugins, the settings plugin, adding or changing build configuration |
| `claude/main/branches.md` | Anything touching branch boundaries, DB schema/migrations, versioning, applicationId |
| `claude/data/common-db.md` | The `common.db` schema (photo and audio metadata, follows storage encryption) and the shared schema conventions |
| `claude/data/system-db.md` | The always-plain `system.db` schema: terms acceptance, export log, sharing log, target keys |
| `claude/data/data-lifecycle.md` | Retention, backup/restore, delete-all |
| `claude/data/sqlite.md` | Background: SQLite storage classes and type affinity, why the schemas use only `TEXT`/`INTEGER`/`REAL`/`BLOB` |
| `claude/main/permissions.md` | Android permissions: forbidden, declared, runtime requests, enforcement |
| `claude/main/scanning.md` | Release scans: vulnerability and provenance scans, tool check, findings, scan record |
| `claude/main/privacy-legal.md` | Data transmission, SDKs, manifest gate, logging, data inventory, onboarding/18+, legal texts, privacy notices |
| `claude/features/capture.md` | Camera, photo picker, image processing, audio recording and picking, forms and input |
| `claude/features/records.md` | Items section: record list, edit, delete, selecting several records |
| `claude/features/contacts.md` | Contacts and Groups sections: lists, contact form, phone-contact copy, groups, an item's related contacts |
| `claude/features/tasks.md` | Tasks section: task list, form, assignee, related contacts and records |
| `claude/features/locations.md` | Locations section: list, form, coordinates from the device, links to other records |
| `claude/features/categories.md` | Categories section: category tree list, form, delete, an item's categories |
| `claude/features/scanned-codes.md` | QR and barcodes: capture, stored JSON, QR and barcode rules, export, privacy, the "QR" naming rule and trademark attribution |
| `claude/features/storage-encryption.md` | Room/SQLCipher, keys, encryption toggle and migration, leak prevention |
| `claude/features/calculations.md` | Domain calculations, money, rounding |
| `claude/features/export.md` | XLSX/CSV/TXT writers, encrypted ZIP, export passwords |
| `claude/features/sharing.md` | Email/WhatsApp/Telegram intents, FileProvider, temp files |
| `claude/features/progress-feedback.md` | Loading, busy and progress indicators; duration thresholds; double-activation guard; cancelling and blocking long operations |
| `claude/features/app-review.md` | App review prompt: Google Play In-App Review requests and their timing |
| `claude/features/developer-contacts.md` | Developer Contacts page (WhatsApp/Telegram/email links from the domain properties) |
| `claude/features/settings.md` | Any setting (full list with defaults) |
| `claude/main/localization.md` | Strings, languages, RTL, number/date formatting, export language |
| `claude/main/ui.md` | UI structure: main page and its sections, section lists (filter, export, add new), update forms, icons and the icon style |
| `claude/main/robustness.md` | Performance, large data sets, storage-full handling, process death, local diagnostics log |
| `claude/domain/` | The domain (whole folder; entry point `main.md`, *Domain lookup* in §1): fields, calculations, export profiles |
| `claude/main/field-types.md` | Field types (`FieldType`): stored value, input, validation, export cell type |
| `claude/dev/testing.md` | Writing or running tests |
| `claude/main/release.md` | Versioning, changelogs, signing, Google Play checklist |
| `claude/decisions/` | Architectural decision records: read before changing a decided approach |
| `claude/main/legal-texts.md` | Legal texts (`claude/legal/<lang>/`): placeholders, versioning, acceptance, rendering |

When a task spans several areas, read every relevant file. Keep these files accurate. If an implementation
decision changes what a file says, update the file in the same task and tell the user.

**ADR index (loaded into every session):** the import below brings the list of all ADRs with their status into
context, so every session knows which decisions exist. The ADRs themselves are still read only when relevant. Keep
the README's index table up to date whenever an ADR is added or superseded.

@claude/decisions/README.md

---

## 4. Commands

Run all commands from `src/`. Keep this list accurate as the build evolves.

| Purpose | Command |
|---|---|
| Debug build | `./gradlew assembleDebug` |
| Unit tests (all modules) | `./gradlew testDebugUnitTest` |
| Unit tests (one module) | `./gradlew :core:model:test` (substitute module; Android modules: `:<module>:testDebugUnitTest`) |
| Coverage report | `./gradlew koverHtmlReport` |
| Android lint | `./gradlew lintDebug` |
| Static analysis | `./gradlew detekt` |
| Formatting check / fix | `./gradlew ktlintCheck` / `./gradlew ktlintFormat` |
| String resource layout check | `./gradlew checkStringResources` (also run by the root `testDebugUnitTest`) |
| Exact-decimal check | `./gradlew checkDecimalSafety` (also run by the root `testDebugUnitTest`) |
| Third-party term check | `./gradlew checkTerms` (also run by the root `testDebugUnitTest`) |
| Release compliance (merged manifest, banned SDKs) | `./gradlew :app:checkReleaseCompliance` (also run by the root `testDebugUnitTest` and before release artifacts) |
| Repository compliance (publisher details, secrets, logging, wrapper jar, data inventory, schema documentation, duplicated documentation) | `./gradlew checkSourceCompliance` (also run by the root `testDebugUnitTest`; needs git) |
| Licence gate | `./gradlew :app:prepareLibraryDefinitionsRelease` (also run by the root `testDebugUnitTest` and by every app build) |
| Dependency verification metadata and keys | `tools/update-dependency-verification.sh`, only after an approved dependency or Gradle change (`claude/main/architecture.md`, *Dependency policy*) |
| Screenshot tests verify / record | `./gradlew verifyRoborazziDebug` / `./gradlew recordRoborazziDebug` |
| Room schema export | Runs as part of the build (`core/data/schemas/` for `common.db` and `system.db`, `domain/<id>/schemas/` for `domain.db`) |
| Instrumented tests | `./gradlew connectedDebugAndroidTest` (**requires a device or emulator: run only when the user explicitly asks, or as part of a requested release build; never ask, suggest or remind**) |
| Baseline profiles | `./gradlew :app:generateBaselineProfile` (**requires a device**, same rule as the instrumented tests; `claude/main/robustness.md`, *Baseline profiles*) |
| Release scans (vulnerabilities, provenance) | Commands and tool check: `claude/main/scanning.md` (before every release build) |
| Release build | `./gradlew bundleRelease` (**only when the user asks**, requires the user's local signing config; all tests and the release scans first, §2) |

**Quick check** (run after every change): `./gradlew ktlintCheck detekt lintDebug testDebugUnitTest`.

Recording screenshot baselines changes golden files. Do it only when the user asks or when a UI
change is intended, and list the updated images.

---

## 5. How to work

- **Plan first** for changes that touch more than one module, the DB schema, encryption, export formats,
  or branch boundaries. Present a short plan (files, approach, risks) and wait for approval.
  Small, single-module changes may proceed directly. Large unattended runs follow `claude/dev/large-run.md`.
- **Small, focused changes.** No drive-by refactors or reformatting of unrelated code. Suggest refactors separately.
- **Ask when requirements are ambiguous** instead of guessing, especially for legal, privacy,
  calculation or data-deletion behaviour.
- **Decision records:** when making a significant architectural choice (storage approach, format decision,
  branch-model change), add a short record to `claude/decisions/` using the template in
  `claude/decisions/README.md`.
- **Approvals and rejections registers (MUST):** every approval the user gives (dependency, licence or gate exception,
  permission, tool, local setting) goes **only** into `claude/main/approvals.md`, and every rejected option goes
  **only** into `claude/main/rejections.md`, in the same task. **NEVER** record them in ADRs; an ADR may only refer to
  their entries. Before proposing an alternative to a documented approach, check `claude/main/rejections.md`.
- **Changelog:** add user-visible changes to the correct changelog (`claude/main/release.md`).
- **Translations and release notes (automatic, no request needed):** every string added or changed is translated in
  the same task into all required languages (common languages in master, `supportedLanguages` in a domain
  branch; `claude/main/localization.md` §10.1). In a domain branch, Play "What's new" texts are regenerated
  from the changelogs and translated whenever a changelog changes (`claude/main/release.md`). Legal texts are
  never machine-translated.
- **End of task:** summarise what changed, anything the user must do manually (e.g., legal review,
  Play Console updates), changed files, and a suggested commit message.

---

## 6. Definition of done (every change)

1. The quick check (§4) passes. Instrumented tests are written or updated when affected, but run only when the
   user explicitly asks (`claude/dev/testing.md`).
2. No new permissions, network access or data-transmitting dependencies without user approval.
3. No sensitive data in logs, file names, intent text, backups or caches.
4. Settings changes match `claude/features/settings.md`.
5. The change respects branch boundaries (`claude/main/branches.md`). DB schema changes follow the
   database ownership rules (`common.db` and `system.db` in master, `domain.db` in the domain) and include migration tests.
6. Localization rules are respected: no hardcoded user-facing text, no locale-unsafe formatting or
   parsing, and the layout works in RTL and pseudolocales. Every new or changed string is translated into
   all required languages (`claude/main/localization.md` §10.1).
7. If behaviour touching data, export, encryption, retention or diagnostics changed: the legal texts,
   the encryption inventory (`claude/main/privacy-legal.md`, *Encryption & export control*) and the Data Safety
   notes are updated as needed, and the user is told.
8. The changelog is updated for user-visible changes. The relevant `claude/` documents and ADRs are updated,
   including the domain properties key reference and `claude/domain/` (§1, *Configuration and domain
   documentation sync*).
9. Every detail of the changed documentation has a single home (§1, *Single source of truth*, *Recheck on every
   documentation change*).
10. The documentation is still exhaustive (§1, *Exhaustive documentation*): every business-level and
   architecture-level change of the task is described in `claude/`, without code-level detail.
