# Local environment of a checkout

What a checkout of this repository needs on a computer before it builds, and the files that exist only locally.

## Local, untracked files
| File (in `src/`) | Content | Created from | Committed |
|---|---|---|---|
| `domain.defaults.properties` | Defaults of every domain property, with the publisher's real details (support email, legal company details, developer contacts) | `domain.defaults.properties.example` | **Never** (`.gitignore`) |
| `local.properties` | Android SDK path | Android Studio, automatically | Never |
| `keystore.properties` | Release signing config (`main/release.md`) | The user, manually | Never. Claude Code never reads, creates or modifies it (CLAUDE.md §2) |

## Setting up a new checkout
The manual steps after cloning: `dev/initial-local-deployment.md`.

Claude Code may create `domain.defaults.properties` from the template when the user asks, but never invents the
publisher's details: it asks the user for them.

## Session check (Claude Code, every session)
At the start of every session Claude Code checks the following and warns the user about each problem (CLAUDE.md §1,
*Local environment check*). It never prints values and never fixes anything without being asked.

| Check | Warning when | Fix |
|---|---|---|
| `domain.defaults.properties` exists | Missing | Create it (`dev/initial-local-deployment.md`) |
| Its keys equal the keys of `domain.defaults.properties.example` | Keys missing or extra (name them) | Add or remove the keys; values from the publisher |
| Its `requiredForRelease` equals the template's | Different | Copy the template's value |
| Its values for `supportEmail`, `legalCompanyName`, `legalCompanyAddress`, `legalGoverningLaw`, `legalCourts`, `legalLiabilityCap` and `developerTelegram` differ from the template's `acme` samples | Still a sample value (name the keys) | Fill in the publisher's real details |
| `local.properties` exists, or `ANDROID_HOME` / `ANDROID_SDK_ROOT` is set | Neither | Open the project once in Android Studio, or set `sdk.dir` |
| The pre-commit hook is enabled: `git config --get core.hooksPath` is `src/tools/git-hooks` | Not set or different | Enable it as described in `dev/git.md`, *Pre-commit hook* |

`keystore.properties` is not checked: Claude Code never reads it, and it is needed only for release builds, which the
user runs (`main/release.md`).

When a new manually created file or local setting is introduced, add it to *Local, untracked files* and to this table.

## Cloud sessions (MUST)
A cloud session (`dev/git.md`, *Sessions*) starts from a fresh clone without the local files above, the Android SDK or
the pre-commit hook. It builds and checks like a local checkout, with a fallback when that is not possible.
Approved by the user on 2026-12-23 (`main/approvals.md`).

### Setup
`tools/cloud-setup.sh` prepares the container. It:
1. installs the JDK the Gradle daemon asks for (`gradle/gradle-daemon-jvm.properties`) from the Ubuntu package archive;
2. installs the init script for the Maven Central mirror (*Maven Central mirror*);
3. creates `domain.defaults.properties` as a plain copy of `domain.defaults.properties.example`, with its `acme`
   sample values. The publisher's real details never reach the cloud; debug builds accept the sample values;
4. installs the Android SDK (command-line tools with a pinned checksum, the platform and build-tools the build uses),
   which accepts Google's SDK licence, and points `sdk.dir` in `local.properties` at it;
5. only if everything before succeeded, enables the pre-commit hook in the clone (`dev/git.md`, *Pre-commit hook*).

It never overwrites an existing local file, skips finished steps when run again, refuses to run outside a cloud
container, and on failure names the failed step and exits with an error.

**When it runs:**
- **Before Claude Code starts:** the user puts this line into the setup script of the cloud environment. It does nothing
  in other repositories, and a failure does not stop the session (*Fallback* below):

  ```
  [ ! -f mobile-apps/src/tools/cloud-setup.sh ] || CLAUDE_CODE_REMOTE=true bash mobile-apps/src/tools/cloud-setup.sh || true
  ```
- **By Claude Code**, without asking, when the session check finds the SDK, `domain.defaults.properties` or the hook
  missing.

**Network access:** the user configures it. Besides the default package registries, the environment must allow
`dl.google.com` (Android SDK). When the Gradle, JDK or SDK versions change, the versions pinned in the script are
checked in the same task.

### Maven Central mirror
Maven Central limits the request rate of cloud containers: it answers part of the requests with "not found" or "too many
requests" for files that exist, which fails the build. Approved by the user on 2026-12-23 (`main/approvals.md`), cloud
containers therefore download Maven Central's artifacts from Google's mirror of it
(`maven-central.storage-download.googleapis.com`):
- The init script `tools/maven-central-mirror.init.gradle.kts` replaces Maven Central's address and puts the mirror
  before the Gradle Plugin Portal. `tools/cloud-setup.sh` copies it to `~/.gradle/init.d/`, so every Gradle run in the
  container uses it, including the pre-commit hook.
- The script also points Robolectric at the mirror. Robolectric downloads its Android runtime for the tests itself, so
  Gradle's dependency verification does not cover that file, with or without the mirror.
- Never on the user's computer and never for release builds. The settings files keep naming Maven Central.
- For everything Gradle downloads, dependency verification stays fully on, so a file that differs from the verified one fails the build.

### Session check and checks in the cloud
- The *Session check* runs with these differences: sample values in `domain.defaults.properties` are expected and not
  warned about; a missing hook is handled by `dev/git.md`, *Pre-commit hook*; a missing SDK means the fallback below.
- **Full mode** (SDK installed): the quick check (CLAUDE.md §4) runs before every commit and pull request, as locally.
- **Fallback** (setup failed, e.g., the SDK download was blocked): Claude Code tells the user, works without building,
  and the pull request names every check that did not run. The user runs them locally before merging.
- Never in a cloud session: release builds, release scans, instrumented tests, and
  anything that needs the publisher's real details or the signing configuration. Screenshot verification runs in
  full mode; when it fails only because of rendering differences, the pull request says so.
- **Recording baselines** is allowed in full mode (`main/approvals.md`), by the rules of `dev/testing.md`, *Screenshot
  tests*; the pull request lists every recorded image.

## Android Studio Gradle sync (MUST)
Android Studio analyses the code with the project model from its last Gradle sync. A sync is an action in the running
IDE; Claude Code cannot start it, so it prepares the project and tells the user.
- **When a sync is needed:** a task changed any of: a `build.gradle.kts` or `settings.gradle.kts`, the version
  catalog (`gradle/libs.versions.toml`), `build-logic/`, `gradle.properties`, the Gradle wrapper, the domain properties
  files, or the module or source-set layout (a new or removed module, or a new source set such as `src/androidTest/`
  or `src/test/` in a module that had none).
- **Before finishing such a task**, Claude Code:
  1. compiles the affected modules including their unit and instrumented test sources (e.g.,
     `./gradlew :<module>:compileDebugUnitTestKotlin :<module>:assembleDebugAndroidTest`), so the code that Room,
     Hilt and KSP generate exists when the IDE indexes it;
  2. tells the user in the end-of-task summary (CLAUDE.md §5): **"Sync Project with Gradle Files"** is needed, with the
     changed files that require it.
- A task that changes none of these needs no sync and says nothing about it.

## Build checks
- **File missing:** the build fails and names the template to copy.
- **Keys out of sync:** the local file must define exactly the keys of the template. When master adds, removes or
  renames a key, the build fails with one message per key (e.g., *"'x' is missing from domain.defaults.properties:
  copy it from domain.defaults.properties.example and set your value"*). Update the local file accordingly.
- **Release guard:** `requiredForRelease` must equal the template's value, so a local file cannot weaken the release
  guard. The guard also stops a release build while a publisher detail is still a sample (`main/branches.md`, *Domain
  properties files*).
- All other validation is the same as for the committed files (`main/branches.md`, *Domain properties files*).

## Domain branches
A domain branch uses the same local `domain.defaults.properties`. Its committed `domain.properties` overrides the
values (`main/branches.md`). A computer that builds several domain branches needs only one local defaults file.

## Notes
- Releases are built only on a computer whose `domain.defaults.properties` holds the publisher's real details
  (release checklist in `main/release.md`).
- Commits made before the file became local (up to `0e79538`) still contain the publisher's details in
  `business.defaults.properties` and `domain.defaults.properties`. Removing them would need a history rewrite,
  which only the user can decide on. Until then the repository is never shared outside the publisher
  (`dev/git.md`, *Sharing the repository*).
