# Permissions (MUST)

The only place for the app's Android permission rules: which permissions are forbidden, which are declared and when
they are requested, what replaces a permission, and how the rules are enforced. Approvals of permissions are recorded
in `main/approvals.md`.

## Principle
- The app requests **no permission it can avoid**. System pickers, intents, `FileProvider` and the Storage Access
  Framework (SAF) give the app exactly what the user chose, without a permission.
- A new permission, also one added by a library through manifest merging, needs the user's approval
  (`main/approvals.md`) and a check whether the privacy policy, the Data Safety notes and the Play permission
  declarations change (`main/release.md`).
- If a feature seems to need a forbidden permission, stop and ask the user.

## Forbidden (NEVER)
| Permission | Why | Instead |
|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | No data leaves the device except by explicit user action (`main/privacy-legal.md`) | Android intents for sharing, which need no network permission (`features/sharing.md`) |
| Storage and media: `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VISUAL_USER_SELECTED` | Broad access to the user's files | System photo picker, SAF (`OpenDocument`, `CreateDocument`), `FileProvider` (`features/capture.md`, `features/sharing.md`, `data/data-lifecycle.md`) |
| Background location (`ACCESS_BACKGROUND_LOCATION`) | Location is personal data; it is only taken while the user waits for it | Foreground location on the user's tap (*Declared permissions*) |
| `READ_CONTACTS` | Access to the whole address book | System contacts picker (`data/common-db.md`, *Copy from phone contacts*) |
| `com.google.android.gms.permission.AD_ID` | No advertising or tracking | – |

`CAMERA` is not declared: photos and scanned codes use the system camera (`TakePicture`) and the photo picker. It may
be declared only for an in-app CameraX preview, which needs the user's approval; once declared, `ACTION_IMAGE_CAPTURE`
also requires it to be granted.

## Declared permissions
| Permission | Kind | Use and request | Status |
|---|---|---|---|
| `android.permission.RECORD_AUDIO` | dangerous (runtime) | In-app audio recording (`features/capture.md`, *Audio*). Requested **only when the user taps Record**, after a short localized explanation; never at app start or in onboarding. Picking audio files keeps working without it. Denied for good: a dialog leads to the app's system settings | Approved 2026-10-02; declared 2026-10-07 |
| `android.permission.ACCESS_FINE_LOCATION`, `android.permission.ACCESS_COARSE_LOCATION` | dangerous (runtime) | Coordinates of a location (`features/locations.md`, *Coordinates*). Requested **only when the user taps the button that takes the coordinates**, after a short localized explanation with the choice between precise and approximate: Approximate requests only `ACCESS_COARSE_LOCATION`, Precise both, and works with either. Denied: no coordinates can be taken, everything else keeps working; denied for good: as for recording | Approved 2026-10-07; declared 2026-12-23 |
| `android.permission.USE_BIOMETRIC`, `android.permission.USE_FINGERPRINT` | normal (granted at install) | The system prompt for a fingerprint, face or the screen lock (`features/storage-encryption.md`, *Device authentication*). Added by the AndroidX Biometric library; the second one is its predecessor for Android 8. The app never receives biometric data | Approved and declared 2026-12-24 |
| `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | signature (library) | Declared and used by AndroidX Core for its own non-exported receivers | Approved |

These are the only dangerous permissions the app declares. The location, GPS and network-location hardware features are declared as not
required, so devices without them can still install the app.

## Runtime requests
- Request a runtime permission only at the moment the user starts the action that needs it, with a short localized
  explanation first.
- Handle denial and "don't ask again" gracefully: explain what does not work and offer a path to the system settings.
  Everything that does not need the permission keeps working.

## Enforcement
- The manifest gate (`main/privacy-legal.md`, *Manifest gate*) fails every quick check and every release artifact
  when the merged release manifest contains a forbidden permission or any permission not listed under *Declared
  permissions*. Its lists live in `build-logic/settings-plugin/.../compliance/ManifestCompliance.kt` and change only
  together with this file.
- Play Console: the permission declarations and the Data Safety answers match this file (`main/release.md`).
