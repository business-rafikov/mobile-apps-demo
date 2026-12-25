# Initial local deployment

Steps the user does **manually**, once, after cloning the repository to a computer. Git does not clone these local
files and settings. What each local file is for: `dev/local-environment.md`, *Local, untracked files*.

## 1. Create `domain.defaults.properties`
Do this before step 2: the hook runs Gradle, which fails without this file.
- **If an older checkout exists:** copy its `src/domain.defaults.properties` into the new `src/`.
- **Otherwise:**
  1. Copy the template: `cp domain.defaults.properties.example domain.defaults.properties` (in `src/`).
  2. Replace the sample values with the publisher's real details: `supportEmail`, the `legal*` keys,
     `developerWhatsapp` (empty = no WhatsApp contact) and `developerTelegram`. Keep the identity keys (`domainId`,
     `applicationId`, `appShortName`, `domainModule`) and `requiredForRelease` exactly as in the template. Meaning and
     format of every key: `main/branches.md`, *Key reference*.

To check the result, run `./gradlew assembleDebug` from `src/` (the Gradle root). Running Gradle from `build-logic/`
alone may use a different JVM and fail.

## 2. Install the pre-commit hook
The hook script is part of the repository; only the git setting that enables it is missing in a new clone. From the
repository root (the parent of `src/`):

```
git config core.hooksPath src/tools/git-hooks
```

What the hook checks: `dev/git.md`, *Pre-commit hook*.
