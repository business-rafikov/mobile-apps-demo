# App review prompt (Google Play In-App Review)

Asks the user to rate the app on Google Play, without an own prompt: the app only **requests** Google Play's in-app
review card, and Google Play alone decides whether it is shown. Decided 2026-10-05 (the user chose to rely on Google's
API completely). Implemented 2026-12-24. Code: package `review` in `:app`, called by the navigation when the item form has
closed after Save.

## Behaviour
- **Google decides (MUST):** the app requests the review card through Google Play's In-App Review API. Google Play
  shows it or not according to its own quota (e.g., not when the user has reviewed the app already or was asked
  recently), and it never tells the app whether the card was shown or whether the user rated. The app therefore
  **never** shows its own rating prompt, star list, "Rate us" button or question before the card (Google's
  guidelines forbid them), and never assumes that a request was shown or rated.
- **When the app requests it:**
  - not before **30 days** after the first acceptance of the legal documents (`terms_acceptance`, the app's
    installation reference, `data/system-db.md`);
  - then at most **once per app run** (kept in memory only); how often the card really appears is left entirely to
    Google Play's quota;
  - only at a natural break: when the user returns to the records list right after saving a record. Google Play may take a
    moment to answer; a user who has left the list by then sees no card. Never during
    onboarding, capture, a form, export or sharing, on the App lock screen or on the key-recovery screen, and never
    from a button.
- **The card:** Google's own UI, localized by Google Play; the user rates or closes it there. The app has no "Do not
  show anymore" option; Google's quota limits how often the card appears.
- **Errors and missing Play Store** (debug builds, sideloaded installs, devices without Google Play): the request
  fails or shows nothing; the app ignores this silently (no message, an automatic request in the sense of
  `main/robustness.md`, *Missing Google Play*) and writes no diagnostics entry beyond an error code. It never
  crashes or blocks the app.
- No setting.

## Data
- **Nothing is stored (MUST):** the app relies on Google Play completely, so it keeps no record of requests, ratings
  or results (it never learns them). The 30-day start reuses the existing terms-acceptance time; the once-per-run
  limit lives in memory only.
- Nothing is sent by the app; the card is handled by Google Play under Google's terms. The app needs no new
  permission (the API talks to the Play Store app on the device).

## Dependency (approved 2026-10-05, `main/approvals.md`)
- Google Play's In-App Review library (`com.google.android.play:review`, with its Play Core common module), under the
  Play Core Software Development Kit Terms of Service: proprietary but free, approved by the user with an exception
  in the strict licence gate (`main/approvals.md`, *Licence exceptions*). Its manifest components are approved
  under the conditions recorded in `main/approvals.md` and listed in `main/privacy-legal.md`,
  *Manifest gate*. It depends on two Google Play services modules (`play-services-basement`, `play-services-tasks`),
  which are approved as a narrow exception to the banned-SDK check (`main/approvals.md`, *Rule and gate exceptions*); every other Google Play services module
  stays banned.
- Every update of the library: check the merged manifest again (no `INTERNET` or other new permission). Checked for
  2.0.2 on 2026-12-24. The four artifacts carry no signature, so the build verifies them by checksum.
