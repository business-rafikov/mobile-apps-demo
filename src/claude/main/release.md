# Versioning, changelogs, signing & release

## Version numbers
- **Common version** (master-owned): `version.properties` → `commonMajor`, `commonMinor`, `commonPatch`.
  Semantic versioning for common functionality. Bumped only in master, and only when the user asks.
- **Domain revision** (domain-owned): `domain.properties` → `domainRevision` (0–999). Bumped in the domain
  branch for domain-only releases. May reset to 0 when the common version increases.
- Computed by build-logic (never hand-edited in module build files):
  ```
  versionName = "<commonMajor>.<commonMinor>.<commonPatch>-<domainId>.<domainRevision>"
                e.g. 1.4.2-acme.3   (master: 1.4.2-master.0)
  versionCode = commonMajor * 10_000_000 + commonMinor * 100_000 + commonPatch * 1_000 + domainRevision
                e.g. 1.4.2-acme.3 → 10_402_003
  ```
  Limits: minor ≤ 99, patch ≤ 99, revision ≤ 999, and the result stays below Google Play's maximum versionCode.
  The build fails if any limit is exceeded.
- Each domain app is a separate app (`applicationId`, `main/branches.md`), so versionCodes only need to increase
  within one domain app.
- Never bump versions unless the user asks. Remind the user when a change is release-worthy.

## Changelogs
Keep a Changelog format (`## [Unreleased]` → `### Added / Changed / Fixed / Removed / Security`).
- **`CHANGELOG.md`** (master-owned): common changes. Updated in master.
- **`CHANGELOG_DOMAIN.md`** (domain-owned): domain-specific changes. Updated in the domain branch.
- Add an entry for every user-visible change, in the same task. Keep entries in plain language (they feed release notes).

## Google Play "What's new" (release notes) (MUST)
Claude Code generates the Play "What's new" texts automatically from the changelogs, in every language of the
domain app. The user does not need to ask.
- **Files:** `store/<lang>/release_notes.txt` (domain-owned), one per language in `supportedLanguages`, where
  `<lang>` is the same tag as in `supportedLanguages`. In Play Console the user pastes each file into the matching
  language.
- **Source:** the `## [Unreleased]` sections of `CHANGELOG.md` (common changes merged from master) and
  `CHANGELOG_DOMAIN.md` (domain changes). Once released, the version's sections.
- **When:** in a domain branch, at the end of every task that changes either changelog, and whenever `CHANGELOG.md`
  has changed since the release notes were last generated (e.g., after the user merged master). In master there is no
  `store/` folder and no release notes.
- **Content:**
  - only user-visible changes, rewritten as short, friendly sentences for users. No internal terms, module names,
    ticket numbers or technical details.
  - most important first: new features, then improvements, then fixes. Merge related entries.
  - at most **500 characters** per language (Google Play limit). If the text is too long, keep the most important
    items and end with a general line (e.g., "Plus smaller improvements and fixes.").
  - plain text, one item per line starting with "• ". No Markdown.
  - if no user-visible change exists, use a short generic text ("Performance improvements and bug fixes.").
- **Translation:** write the English text first, then translate it into every other language in `supportedLanguages`
  per `main/localization.md` section 10.1. Each translation also respects the 500-character limit (count in characters,
  not bytes).
- Tell the user at the end of the task that the release notes changed, so they are pasted into Play Console.

## Signing (MUST)
- Signing configs come from the user's local, **untracked** `keystore.properties` (listed in `.gitignore`), one upload key
  per domain app. Play App Signing is used.
- **NEVER** read, create, modify or print `keystore.properties` or keystore files. Never commit or hardcode
  passwords or key aliases. Release builds only run when the user asks.
- Debug builds use the default debug keystore.

## Release build configuration
- R8 minification + resource shrinking (`optimization { enable = true }` in `bdm.android.application`). The libraries
  bring their own keep rules; our rules are in `app/src/main/keepRules/` (today only the stripping of debug logging). A
  library that needs a rule of ours gets its own file there. Whether the shrunk app works is shown by the instrumented
  tests and the manual QA; without a device only the shrinking itself can be checked (`:app:minifyReleaseWithR8`).
- **Mapping files:** R8 renames classes, so the error entries of a release's diagnostics report (`main/robustness.md`)
  are readable only with the mapping files of exactly that release.
- Debug logging stripped. `debuggable=false`. `localeFilters` from `domain.properties`.
- Baseline profiles included (`main/robustness.md`).

## Tests before a release build (MUST)
- Every release build (`bundleRelease`, `assembleRelease` and the other release artifact tasks) is made only after
  **all tests pass** on the same working tree:
  - the quick check (CLAUDE.md §4): ktlint, detekt, Android lint, all unit tests and every gate;
  - the screenshot verification (`./gradlew verifyRoborazziDebug`);
  - the instrumented tests on a device or emulator (`./gradlew connectedDebugAndroidTest`), including the migration
    tests from every released schema (`dev/testing.md`).
- When the user asks Claude Code for a release build, that request is also the explicit request to run the
  instrumented tests (`dev/testing.md`, *Instrumented tests*). Claude Code runs all of the above first. If no device or
  emulator is connected, or any test fails, it makes no release build and reports why.
- **The build enforces this:** the release artifact tasks depend on these tests in every module, so one command runs them
  all and creates the files only if every one passes; without a device or emulator the instrumented tests fail, and with
  them the build. It also refuses to start with a task left out (`-x`) or with arguments that limit the instrumented
  tests.
- Shrinking alone (`:app:minifyReleaseWithR8`) creates no release and needs no tests.

## Release scans (MUST)
Vulnerability and provenance scans run in every release build, with a tool check first; the build stops while a finding
has no decision of the user, and writes the scan record: `main/scanning.md`.

## Google Play release checklist (the user performs it; Claude Code prepares texts on request)
- [ ] All tests passed before the release build (*Tests before a release build*).
- [ ] Release scans done, every finding decided and the scan record archived (`main/scanning.md`).
- [ ] libphonenumber updated to its latest version (it carries the numbering metadata, which changes several times a
      year; `main/field-types.md`).
- [ ] Target API meets the current Google Play requirement.
- [ ] The local `domain.defaults.properties` holds the publisher's real details and matches the template
  (`dev/local-environment.md`).
- [ ] Version bumped (`version.properties` and/or `domainRevision`). Changelogs updated, and release notes generated
      and translated for every language in `supportedLanguages` (≤ 500 characters each).
- [ ] Store listing follows the trademark rules (`main/architecture.md`, *Third-party names and logos*) and contains
      the Denso Wave attribution (`features/scanned-codes.md`, *Naming and trademark*).
- [ ] Privacy policy (common + domain addendum) published at public URLs per language and linked in Play Console
      and in-app.
- [ ] **Data Safety form:** no data collected or shared by the developer (processing is on-device; sharing is
      user-initiated to apps the user chooses; the diagnostics log is sent only manually by the user). Photos, audio
      recordings, contacts, tasks and locations stay on the device and are not collected. Encryption of stored
      data, exported files and backups is optional (off by default; usable only after the user turns on "Allow
      encryption"), and the user can delete data. Verify against Google's current definitions before submitting.
- [ ] **SDK data practices:** the Data Safety answers match Google's published data-practices entry (Google Play SDK
      Index) for every proprietary SDK in the app, currently the In-App Review library (`features/app-review.md`).
- [ ] Content rating questionnaire. Target audience **18+ only**.
- [ ] Permissions and the Play permission declarations match `main/permissions.md`; merged manifest checked.
- [ ] Encryption inventory up to date (`main/privacy-legal.md`, *Encryption & export control*). Distribution countries
      checked for encryption restrictions.
- [ ] Legal audit run (`dev/build-sequence.md`, step 18) and its blockers resolved or accepted by the user.
- [ ] Licence gate passed in the release build; `NOTICE` attributions shown; CycloneDX SBOM of this release
      (`app/build/outputs/sbom/release/bom.json`) archived by the user (`main/architecture.md`, *Licence enforcement*).
- [ ] R8's mapping files of this release (`app/build/outputs/mapping/release/`) archived by the user (*Release
      build configuration*).
- [ ] Rights of every domain brand asset recorded in the domain specification (`domain/main.md`).
- [ ] First release of a domain app: trademark search for its app name in the target markets done and recorded
      (`domain/main.md`).
- [ ] Store screenshots and graphics show only our app with synthetic data; no third-party apps, icons or logos
      (`main/architecture.md`, *Third-party names and logos*).
- [ ] Data inventory checked (`main/privacy-legal.md`, *Data inventory*).
- [ ] The repository has not been shared outside the publisher, or the history decision is made (`dev/git.md`).
- [ ] Third-party licences reviewed against the licence policy (`main/architecture.md`); OSS licenses screen complete,
      including manual entries for assets.
- [ ] `TODO(legal-review)` and `TODO(legal-translation)` markers resolved for the shipped languages. All of them:
      `git grep -n "TODO(legal"` (texts, string resources, `COPYRIGHT` and `claude/`).
- [ ] Migration tests passed from every released schema. Upgrade tested from the previous release.
- [ ] Manual QA completed (`dev/testing.md`).
- [ ] Store listing and screenshots updated for each language (`store/<lang>/`).
