# Local storage & encryption

## Security page (single place for all encryption settings)
Settings → **Security** is the only place where encryption is configured: no other screen has an encryption toggle;
screens that depend on it (export, backup) show the current state and link here. It holds "Allow encryption",
"Encrypt stored data", "Encrypt exported and shared files" (behaviour: `features/export.md`), "Encrypt backups"
(`data/data-lifecycle.md`), "Remember export password" / "Forget saved password" (`features/export.md`), and App lock
with "Auto-lock after" (*App lock*). Their order and defaults: `features/settings.md`.

The four encryption settings below "Allow encryption" are available only while it is on (*Allow encryption*). App
lock is not encryption and is always available.

### Legal warning about encryption laws (MUST)
The Security page shows a **warning alert** above the two encryption settings. It is always visible, cannot be
closed, and uses the Material warning style (warning icon, `MaterialTheme` error/warning container colours, never
colour alone). The localized text (`strings_security.xml`) says, in neutral words:
- in some countries, the law can require a person to decrypt data or hand over passwords or keys when authorities
  demand it, and refusing **or being unable** to do so (e.g., a forgotten password) can be punished, **including with
  imprisonment**
- the user must check the laws that apply to them before turning on encryption of stored data, exported files or
  backups
- the app does not give legal advice

Rules:
- The same warning is shown in the onboarding notice before its **Turn on encryption** button. The full text appears
  only on these two screens, always above the control that turns encryption on, so the confirmation dialog of
  *Allow encryption* (below) can refer to it briefly.
- Name no countries and cite no laws (`main/localization.md`, section 8: region-related legal hints stay neutral) unless
  the user supplies verified content.
- It is legally relevant text (`main/privacy-legal.md`, *In-app notices*). Its final wording is part of the legal
  review (`TODO(legal-review)`).
- Screenshot tests cover the Security page with the alert (light/dark, RTL, largest font scale).

## Allow encryption (master switch, MUST)
No encryption happens anywhere in the app until the user has turned on Settings → Security → **"Allow encryption"**
and confirmed its legal consequences.
- **While Off:** nothing is encrypted. Stored data, exported and shared files, and **backups** are written
  unencrypted; no keys are generated and no export password is remembered. "Encrypt stored data", "Encrypt exported
  and shared files", "Encrypt backups" and "Remember export password" are shown disabled, with a localized hint to
  turn on "Allow encryption" first.
- **Turning it On** always opens a short **confirmation dialog** (never skipped, also from onboarding). The full
  legal text is not repeated in it: it is the warning shown above the switch on the Security page (and in the
  onboarding notice).
  - title "Turn on encryption?"
  - one required checkbox: *"I understand the legal consequences shown earlier."*
  - buttons **Turn on** (enabled only while the checkbox is ticked) and **Cancel** (nothing changes)
  - the texts live in `strings_security.xml` and are legally relevant (`main/privacy-legal.md`, *In-app notices*;
    `TODO(legal-review)`: final wording)
  - on confirmation, the date of the confirmation is stored locally with the settings (never sent anywhere).
  - the dialog and the warning about encryption laws are shared components of `:core:ui`
    (`AllowEncryptionDialog`, `EncryptionLawWarning`), used by onboarding and the Security page.
  - `:core:settings` implements `EncryptionConsent` with this setting, so `:core:crypto` refuses to create keys while
    it is off.
- **While On:** the four encryption settings become available with their defaults (`features/settings.md`). Turning
  one of them on needs no second dialog.
- **Turning it Off** requires device authentication and a confirmation that lists the consequences. It then runs the
  storage-encryption disable migration if stored data is encrypted, turns off export and backup encryption, forgets
  the saved export password and deletes the keys. Turning it on again shows the dialog again.
- **Decryption is never blocked:** restoring an encrypted backup works while "Allow encryption" is off (the user
  enters its password), so nobody is locked out of their own data. The restored data is stored unencrypted.

## Storage encryption: "Encrypt stored data"
The user first turns on "Allow encryption" and confirms the dialog (*Allow encryption*), then turns on the settings
they want on the Security page.
- **First launch:** data is stored unencrypted in app-private storage. No keys are generated until the user turns
  encryption on.
- **Onboarding notice** (localized, after the terms, `main/privacy-legal.md`): a short, non-blocking screen saying that
  data is stored unencrypted by default, and that turning on encryption **before** entering sensitive data is
  recommended, because deleting plaintext from flash storage is not a guaranteed secure wipe. It also shows the legal
  warning about encryption laws (above). Buttons: **Turn on encryption** and **Not now**. **Turn on encryption**
  opens the confirmation dialog of *Allow encryption*; when confirmed, it turns on "Allow encryption" and "Encrypt
  stored data". No migration is needed: no data exists yet, so the keys are generated and everything is created
  encrypted (`EmptyStorageEncryption` in `:core:data`). If a database or attachment file already exists, only "Allow
  encryption" is turned on and storage stays unencrypted until the Security page runs the migration. If the keys
  cannot be created, storage stays unencrypted and a diagnostics code (`onboarding.encryption.keys_failed`) is
  recorded.
- The explanation on the Security page says:
  - encrypted data is bound to this device and cannot be recovered after a device reset or app uninstall unless a
    backup was made (`data/data-lifecycle.md`)
  - enabling encryption before entering sensitive data is recommended (same reason as above)
- Turning it **on** runs the enable migration below (when data exists). Turning it **off** shows a warning, requires
  device authentication and runs the disable migration.

## Key management (MUST)
- Generate a random 256-bit **data key**. Protect it with a **Keystore-backed master key** (AES-GCM, non-exportable,
  `setIsStrongBoxBacked(true)` when available (API 28+), with a fallback to the normal Keystore).
- The master key is **not bound to user authentication or biometrics**, so removing or changing the screen lock or
  enrolling biometrics does not invalidate it. It becomes unusable only when the app's data is deleted (uninstall,
  clearing storage, factory reset) or the secure hardware or system fails. Binding it would be a new ADR.
- DB passphrase = the data key bytes, passed to SQLCipher via Room's `SupportSQLiteOpenHelper.Factory`. The same key
  protects both databases (`common.db` and `domain.db`, `main/branches.md`). The factory lives in `:core:data`, and the domain
  module opens `domain.db` with it.
- File encryption (photos, audio clips): Tink `StreamingAead` (AES256_GCM_HKDF_4KB), keyset wrapped by the Keystore
  master key.
- Secrets in DataStore (e.g., the remembered export password, `features/export.md`): Tink AEAD with a Keystore-wrapped keyset.
- **NEVER** hardcode keys or derive them from constants, the device ID or build info.

### SQLCipher edition (MUST)
- Only the open-source **SQLCipher Community Edition** is used: `net.zetetic:sqlcipher-android` from Maven Central,
  BSD-3-Clause (`main/approvals.md`).
- **NEVER** use a Commercial, Enterprise or FIPS edition, a Zetetic-supplied binary (AAR or native library) or any
  other build of SQLCipher, not even for testing or a single domain branch. They are proprietary, licensed per
  product, and would break the licence policy and the licence gate (`main/architecture.md`, *Licence policy*,
  *Licence enforcement*).
- Version bumps stay on the same artifact; a change of coordinates, edition or licence is the user's decision.
- An automated gate enforces this rule (`main/privacy-legal.md`, *SQLCipher edition gate*).
- **NEVER** use `androidx.security:security-crypto` (deprecated).
- Handle `KeyPermanentlyInvalidatedException` and Keystore or keyset corruption with a recovery screen
  (*Encrypted-data cleanup* below; restore from backup afterwards). Never crash-loop. Record the event in the
  diagnostics log without sensitive details.

### Implementation (`:core:crypto`)
- **`MasterKey`** (`KeystoreMasterKey`): AES-256-GCM in the Android Keystore under alias `bdm_master_v1`, used through
  Tink's `AndroidKeystore.getAead`. `KeyPermanentlyInvalidatedException`, which means that the key can never work
  again, becomes `MasterKeyInvalidatedException`. Every other failure of the Keystore, creating and deleting the key
  included, becomes `MasterKeyUnavailableException`: it can be temporary (`ProviderException`, and
  `UnrecoverableKeyException`, which Android also throws while its key service does not answer). Content that the
  working key cannot decrypt is neither of the two.
- **Key files** (`KeyFiles`, `WrappedKeys`) in `noBackupFilesDir/crypto/`, never in any backup, each encrypted with
  the master key and bound to its purpose by associated data:

  | File | Content | Associated data |
  |---|---|---|
  | `data_key.bin` | the 32-byte data key (SQLCipher passphrase of both databases) | `bdm.crypto.data_key.v1` |
  | `files_keyset.bin` | Tink keyset, `StreamingAead` AES256_GCM_HKDF_4KB (photo and audio files) | `bdm.crypto.files_keyset.v1` |
  | `secrets_keyset.bin` | Tink keyset, AEAD AES256_GCM (secrets in DataStore) | `bdm.crypto.secrets_keyset.v1` |
  | `keys.complete` | empty marker, written last | – |

  Keysets are stored with `TinkProtoKeysetFormat.serializeEncryptedKeyset`, not with `AndroidKeysetManager` (ADR
  0021). Every write is atomic (temp file, `fsync`, rename, `fsync` of the folder, so that a power loss cannot undo it); leftover
  temp files are swept.
- **`KeyManager`** is the only API: `refresh()`, `generateKeys()`, `dataKey()` (a copy; the caller clears it),
  `streamingAead()`, `secretsAead()`, `deleteKeys()`, and the `state` flow. Calls run off the main thread and are
  serialized. Keys are handed out only in state `READY`.
- **Opt-in guard (MUST):** `generateKeys()` throws `EncryptionNotAllowedException` unless `EncryptionConsent` reports
  that "Allow encryption" is on (*Allow encryption*). The settings layer implements `EncryptionConsent`.
- **Key states** (`KeyState`):

  | State | When | Effect |
  |---|---|---|
  | `NONE` | no keys (default; also after `deleteKeys()`) | nothing is encrypted |
  | `READY` | all keys unwrap | keys available |
  | `INVALIDATED` | master key permanently invalidated, or missing while key files exist | recovery screen |
  | `CORRUPT` | a key file is missing, damaged or does not unwrap | recovery screen |
  | `UNAVAILABLE` | the Keystore failed without saying that the key is lost | with encrypted storage, the app offers to try again (*Encrypted-data cleanup*); otherwise it opens, without the saved export password |

  Without the `keys.complete` marker, the generation was interrupted or the marker was lost. If all key files are there
  and unwrap, the keys are kept, the marker is written again and the state is `READY`; while the Keystore does not
  answer, the state is `UNAVAILABLE` and nothing is deleted. Otherwise they can decrypt nothing: they and the master key
  are deleted and the state is `NONE`, which leads to the recovery screen when the stored data is encrypted. Keys needing recovery are never replaced silently:
  `generateKeys()` refuses until the user chose reset or restore and `deleteKeys()` ran.
- **Diagnostics** (codes only, no messages or key material): `crypto.key.invalidated`, `crypto.keyset.corrupt`,
  `crypto.key.unavailable` (contexts `crypto.keys.load`, `crypto.keys.delete`), `crypto.key.create_failed` (context
  `crypto.keys.create`), event `crypto.master_key.missing`, and `crypto.vault.unreadable` (context
  `crypto.vault.load`).
- **Password vault** (`PasswordVault`): the remembered export password, encrypted with the secrets AEAD (associated
  data `bdm.vault.export_password.v1`) and stored Base64 in its own DataStore file `vault`. Passwords are passed as
  `CharArray` and encoded without creating a `String`; the vault clears its own buffers. Saving needs `READY` keys;
  loading returns nothing without them; an entry that the loaded keys cannot decrypt is damaged for
  good, so it is forgotten and reported. While the Keystore is `UNAVAILABLE` it is kept. A damaged `vault` file is
  replaced by an empty one and reported. While the file cannot be read for now, a password counts as saved, so
  that its keys are not deleted, but loading returns none.
- Invalidation is detected when the keys are loaded (app start, `refresh()`); keys already in memory keep working
  until the process ends.

### Implementation (`:core:data`)
- **`StorageEncryptionState`** (DataStore file `storage`): whether the databases and attachment files **on disk** are
  encrypted. Not the user's setting: only the enable/disable migration and the encrypted-data cleanup change it.
  Default: not encrypted. A second file, `storage_copy`, holds the same content and is written first. A damaged
  `storage` file is replaced by this copy, so that a started migration or a confirmed "Delete all data" is not
  forgotten. Without a usable copy, the headers of the database files tell whether they are encrypted; "not encrypted"
  is never just assumed.
- **`system.db`** (`data/system-db.md`) is never encrypted and never part of the migration or the cleanup: terms
  acceptance, export log and sharing log hold no user content and must survive both. It is opened as plain SQLite by
  `OpenedSystemDatabase`, never through `DatabaseOpener.open`.
- **`DatabaseOpener`** opens `common.db` and `domain.db` (constants `COMMON_DB`, `DOMAIN_DB`): plain SQLite while the
  state is unencrypted, otherwise SQLCipher (`SupportOpenHelperFactory`) with `KeyManager.dataKey()`. The factory keeps
  the key for reopening while the database object lives. Keys that are not `READY` raise `StorageLockedException`;
  the recovery check at app start runs first, so this only happens if something opens a database too early.
- **Attachment files** (`AttachmentFiles`): Tink `StreamingAead` with associated data `bdm.attachment.v1:<id>` (the
  photo or clip ID), so a file cannot be swapped for another one. Every file write is atomic (temp file, `fsync`,
  rename). Each row records `is_encrypted` per file (`data/common-db.md`), so an interrupted migration can resume and
  the cleanup can find encrypted files in plain databases.

## Encrypted-data cleanup (key recovery, MUST)
When encrypted data can no longer be decrypted, the app offers to delete it so that the user can keep using the app.
Nothing is deleted without the user's explicit, double confirmation.
- **When:** at every app start, **before any database is opened**, `EncryptedDataRecovery.check()` refreshes the keys
  and reads `StorageEncryptionState`. Recovery is needed when the keys are `INVALIDATED` or `CORRUPT`, or when the
  storage is encrypted but the keys are not `READY` (e.g., an interrupted cleanup).
- **Keys that may work later (MUST):** while the keys are `UNAVAILABLE`, a screen offers only **Retry** and **Close
  app** (`KeysUnavailableScreen`). A temporary fault must never talk the user into deleting their data. After three
  retries in a row the recovery screen appears, because the secure hardware can also be broken for good; it then
  has **Retry** as well.
- **Recovery screen** (`:app`, `KeyRecoveryScreen`, strings `security_recovery_*` in `strings_security.xml`), shown
  instead of the app:
  1. what happened, in neutral words (keys no longer usable, e.g., after the device's secure storage was reset or
     failed;
     the encrypted data cannot be recovered on this device)
  2. exactly what will be deleted: with encrypted storage, all records, contacts, tasks, categories, locations and drafts,
     all photos and audio clips and the saved export password; with plain storage, only the saved export password (and any encrypted attachments
     left by an interrupted migration). The terms acceptance and the export and sharing history in `system.db` are
     kept, and the screen says so.
  3. with encrypted storage: a hint that a backup can be restored afterwards (Settings → Data → Restore from backup)
  4. a required checkbox *"I understand that this data will be deleted permanently."*, then **Delete encrypted data**
     (error colour), then a second confirmation dialog ("Delete encrypted data?" / "This cannot be undone.")
  5. with encrypted storage: above it, a second button of the same colour, **Delete and restore from backup**. It needs
     the same checkbox, second confirmation and device authentication, runs the same cleanup, and then opens the page
     "Restore from backup" above the main page. The choice outlives the end of the process (`SavedStateHandle`); it
     is dropped once the page was opened. The onboarding still comes first if it is due.
  6. **Close app** leaves everything untouched; the screen appears again on the next start
- **Cleanup** (`EncryptedDataRecovery.cleanUp()`), idempotent, so an interrupted run is simply repeated:
  1. Encrypted storage: close `common.db` and the domain database (through its `DomainDatabaseHandle`,
     `domain/main.md`), delete both database files with their `-wal`, `-shm` and `-journal` files
     (every row is encrypted), delete all photo and audio files and the encrypted diagnostics log, then set the storage state to unencrypted.
     Plain storage: delete only the rows and files of attachments with `is_encrypted = 1`.
  2. Forget the saved export password, then delete all keys and the master key (`KeyManager.deleteKeys()`).
  3. Record the event `crypto.recovery.cleanup` (no details).
  4. Check again and start the app normally, unencrypted; "Allow encryption" stays as the user set it.
- `system.db` is never touched: the terms acceptance stays valid (no new acceptance is asked for), and the export and
  sharing history remain.
- The deletion starts only after device authentication (*Device authentication*).

## Enabling / disabling encryption (migration)
- **Enable** (when the user turns encryption on and data already exists):
  1. Generate keys.
  2. Close both databases.
  3. `sqlcipher_export()` each plaintext DB (`common.db`, `domain.db`) into a new encrypted DB.
  4. Encrypt every photo, audio clip and draft attachment into new files.
  5. Verify record and file counts, and compare every copied photo and clip with its original (SHA-256 of the
     decrypted content), because the original is deleted next.
  6. Atomically swap the files (both databases are swapped before the migration counts as done).
  7. Delete the plaintext originals.
  8. Reopen both databases.
- **Disable:** require device authentication (*Device authentication*), run the reverse
  migration, then delete the keys.
- **Runs only while the app starts, before any database is opened** (`StorageEncryptionMigration` in `:core:data`): the
  Security page stores the request and restarts the app, which then shows only the progress screen
  (`features/progress-feedback.md`). It runs inside the app process, without WorkManager (`main/rejections.md`). The
  process must be **restartable at any step**: persist migration state (DataStore `storage`), and on startup resume or
  roll back. Before the swap an interrupted run is rolled back and started again; from the swap on it is finished.
- After three failed attempts, or when the space is not enough, the request is dropped, the copies are deleted, the
  data stays as it was, and a screen says so. If a swap that has begun cannot be finished, the app
  stays closed with a hint to open it again; the originals or the finished copies always remain. **Never** leave the user with both copies deleted or a half-migrated DB.
- Check free space before starting. The migration temporarily needs about 2× the data size (`main/robustness.md`).
- Encryption covers both databases and all photo and audio files. Migration tests: `dev/testing.md`.

## App lock (MUST)
Optional protection of the open app: whoever opens it must authenticate like on the device's own lock screen. It is
not encryption and is always available, also while "Allow encryption" is off (*Security page*). It protects against
someone using the unlocked device; it does not change how data is stored.  The rules for a missing screen lock were decided on 2026-10-05.
- **Authentication:** the system's biometric prompt (fingerprint or face) with the device's screen-lock PIN, pattern
  or password as the alternative (BiometricPrompt with device credential). Lockouts after failed attempts are handled
  by the system; the app only offers to try again and never deletes or changes data because of failed attempts.
- **Needs a secure screen lock (MUST):** App lock relies on the device's screen lock, so it can be turned on only while
  the device has one (PIN, pattern or password). Without one, the switch is disabled with a localized hint to set a
  screen lock in the system settings and a button that opens them.
- **Settings that cannot be read** lock the app as well: `features/settings.md`, *Unreadable settings*.
- **Code:** `AppLock` (state and timing) and the lock screen in `:app`; the setting in `:core:settings`.
- **Turning it on** requires one successful authentication, so the user proves they can unlock the app before it
  locks. **Turning it off** requires authentication too.
- **Screen lock removed later (MUST):** when the app starts or returns to the foreground and the device has no secure
  screen lock anymore, App lock is turned off automatically and a one-time localized notice says so. Nothing else
  changes: no data is deleted, and encryption and its keys are not affected (they are not bound to the screen lock,
  *Key management*). The user can never be locked out of the app by App lock.
- **Auto-lock after** (`features/settings.md`): the app locks again after it has been in the background
  for that long; the lock screen of the app shows no user data behind it.
- **While the unlock window is open,** a stay in the background of less than one minute does not lock the app, because on some
  Android versions that window itself covers the app. After that minute the normal time counts, so leaving the app with the
  window open cannot keep it unlocked.
- **Recent apps (MUST):** while App lock is on, `FLAG_SECURE` is set on all windows (*Leak prevention*), so the
  system's recent-apps screen shows no thumbnail of the app's content and the lock cannot be bypassed by looking at
  it. This also blocks screenshots of the app, the same as with encryption on.

## Device authentication
The shared entry to the system prompt is in `:core:ui` (`rememberDeviceAuthentication`, with
`androidx.biometric`); it accepts a strong or weak biometric or the device's screen lock.
- **Required for:** App lock (unlocking, turning it on and off), turning off "Allow encryption" or "Encrypt stored data",
  the encrypted-data cleanup, and "Delete all data" (`data/data-lifecycle.md`).
- **Device without a screen lock (decided 2026-12-24):** there is nothing to authenticate with, so these actions, except App
  lock, go ahead after their normal confirmations. Nobody is kept from changing or deleting their own data.

## Leak prevention (always; stricter when encryption is ON)
- Manifest: `android:allowBackup="false"`, `android:fullBackupContent="false"`, plus `dataExtractionRules` that
  exclude everything from cloud backup and device transfer. Data leaves the device only via export or backup. The
  manifest gate fails a release build that changes this (`main/privacy-legal.md`, *Manifest gate*).
- When encryption is ON **or App lock is on** (*App lock*):
  - Set `FLAG_SECURE` on all windows (blocks screenshots and the recents thumbnail).
- No plaintext user data in logs, crash traces, notifications, `SharedPreferences`, the image cache, or WebViews
  (don't use WebViews).
- If the clipboard is used for user data: mark it sensitive (`ClipDescription.EXTRA_IS_SENSITIVE` on API 33+) and clear it after 60 s.
- Temp files live in `cacheDir/tmp/` and `cacheDir/export/`. Delete them after processing; what an ended
  process left behind is swept (`features/sharing.md`, *Temp-file cleanup*).
