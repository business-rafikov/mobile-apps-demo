<!--
  Document: Privacy Policy (English, common text — master-owned)
  Version: 1.0            ← must match LEGAL_DOCS_VERSION used for acceptance tracking
  Placeholders: [APP_NAME], [COMPANY_NAME], [COMPANY_ADDRESS], [CONTACT_EMAIL], [EFFECTIVE_DATE]
  Status: DRAFT — TODO(legal-review) before release. See main/legal-texts.md.
-->

# Privacy Policy

**App:** [APP_NAME]
**Provider:** [COMPANY_NAME], [COMPANY_ADDRESS]
**Contact:** [CONTACT_EMAIL]
**Effective date:** [EFFECTIVE_DATE] · **Version:** 1.0

## 1. Summary

- [APP_NAME] works **entirely on your device**. The app has no internet access, and we (the provider) **do not receive,
  see, store or process** any of the data you enter.
- Data leaves your device **only when you choose to send it**, for example by exporting a file to an email or messaging
  app, creating a backup, or sending a diagnostics report.
- You control how long data is kept, whether it is encrypted, and when it is deleted.
- The app is intended **only for adults (18+)** using it for business purposes.

## 2. Who is responsible for your data

The provider does not collect personal data through the app, so for data stored in the app **you are in control of it**.
If you use the app to record information about other people (for example customers, suppliers or employees), you
are responsible for doing so lawfully under the data-protection laws that apply to you. This includes informing
those people where required.

If you contact us directly (for example by email, WhatsApp or Telegram), we process the information you send us only to answer your request.
See section 9.

## 3. What data the app handles on your device

Depending on how you use it, the app stores the following **locally on your device**:

| Data | Purpose |
|---|---|
| Business records you enter (text, numbers, dates, choices) | To provide the app's core function: recording, calculating and exporting your business data |
| Photos you take or select | To attach images to your records |
| Audio you record or select | To attach voice notes and other audio to your records |
| Text read from a QR in a picture you take or select | To store information from a QR with your records |
| Text read from a barcode in a picture you take or select, and the barcode type | To store information from a barcode (for example a product number) with your records |
| Contacts you enter, or copy one at a time from your phone's contacts when you choose one there (names, phone numbers, messenger usernames or IDs) | To keep the people and businesses you work with, assign tasks to them and link them to tasks and records |
| Tasks you enter (descriptions, severity, type, assignee, dates, cost, photos and audio) | To track your work and issues |
| Locations you create (name, photos, links to your other records) and the coordinates you ask the app to take from your device (latitude, longitude, accuracy, time) | To keep the places you work with and link them to records, tasks and contacts |
| Categories you create and the records assigned to them | To organise your records |
| Unsaved form input (drafts), including photos and audio clips you have added to a record that you have not saved yet | So that you do not lose input if the app is closed. When you discard the input, these photos and audio clips are deleted |
| Calculation results | To show totals and other derived values |
| App settings (for example language, country, theme, currency, retention period, security and export preferences, and the default email recipient and subject if you enter them) | To remember your choices |
| Saved export password (only if you choose "Remember password") | To pre-fill the password when you export protected files |
| Export log (date, format, number of records, target app, whether encrypted; **no contents**) | To show your export history |
| Sharing log (date, what was shared — export, backup or diagnostics report — target app, file type and size, whether encrypted; **no contents, file names or recipients**) | To show your sharing history |
| Diagnostics log (technical error information only; see section 7) | To help investigate problems if you decide to send it to us |
| Record of your acceptance of these terms and your age confirmation | To confirm that you accepted the current version of the Terms of Use and Privacy Policy |
<!-- TODO(legal-review): contacts copied one at a time from the phone's contacts through the system picker, and links
  of contacts to tasks and records (data/common-db.md, 2026-10-05). -->
<!-- TODO(legal-review): photos and audio clips of unsaved records, stored as soon as they are added
  (claude/features/capture.md, *Item form*; 2026-12-24). -->
<!-- TODO(legal-review): locations with coordinates (claude/features/locations.md, 2026-12-23). -->

The app does **not** use analytics, advertising, tracking, user accounts or cloud storage.

## 4. Camera, photos, microphone, audio and location

- The app uses your device camera or the system photo picker **only when you choose to add a photo**.
- The app can access only the photos you explicitly pick. It does not scan your photo library.
- Before a photo is saved, the app **removes embedded metadata** (such as location/GPS, device details and original
  timestamps) and reduces the image size.
- Photos may contain information about other people (for example faces, names or vehicle plates). Please take and
  share such photos responsibly.
- The app uses your device microphone **only while you are recording** after tapping Record. It asks for microphone
  permission the first time you do this, and you can refuse. The app never records in the background, and a visible
  indicator is shown while recording.
- You can also select existing audio files. The app can access only the files you explicitly pick.
- Before an audio clip is saved, the app **converts it and removes embedded metadata** (such as location, device
  details, titles and original timestamps). Only the artist and copyright information of a selected file is kept.
- The app does not analyse, transcribe or recognise voices in audio clips.
- Recordings may contain the voices of other people. Depending on the laws that apply to you, you may need their
  consent before recording them.
  <!-- TODO(legal-review): consent requirements for recording other people's voices. -->
- Photos and audio clips are stored as converted, compressed copies, never as the original files (see the Terms of Use).
- The app reads your device's location **only when you tap "Get coordinates"** in a location, for up to 30 seconds, and
  never in the background. You choose a precise or an approximate position. The app asks for location permission the
  first time you do this, and you can refuse; everything else keeps working.
- The coordinates are stored on your device with the location you are editing. They are not sent to us. To find your
  position, your device may use services of its manufacturer or operating system, which have their own privacy terms.
  <!-- TODO(legal-review): location data: legal basis, consent wording and the reference to the system's location
  services. -->
- When you read a QR, the app uses the picture you take or select **only to read the QR on your device**. The
  picture is deleted right away and is not kept; only the text from the QR is stored with your record. QRs can
  contain sensitive information (for example network passwords or payment details), so the app treats this text
  as sensitive and never opens links or acts on it by itself.
- Barcodes are read the same way: the picture is used only to read the barcode on your device and is deleted right
  away; only the barcode's text and type are stored with your record. The app does not look up barcodes online.
  <!-- TODO(legal-review): barcode reading added (claude/features/scanned-codes.md, *Stored value*). -->

## 5. Security and encryption

- All app data is stored in the app's private storage, which other apps cannot access under normal Android protections.
- **The app does not encrypt anything until you allow it.** To use encryption, you first turn on **"Allow
  encryption"** under Settings → Security and confirm that you understand the legal consequences of using encryption
  that are described there. Laws in some countries can require you to decrypt data or reveal passwords.
- By default, your data is stored unencrypted in the app's private storage. Once encryption is allowed, you can turn
  on **"Encrypt stored data"** under Settings → Security. The app then encrypts its database, photos and audio clips using keys protected by your
  device's secure hardware (Android Keystore). We recommend turning it on before you enter sensitive data.
- You can turn on **App lock**, which requires your fingerprint, face or device PIN to open the app.
- Encrypted data is tied to your device. **If you reset your device or uninstall the app, the data cannot be recovered**
  unless you have created a backup (section 6).
- If the keys on your device can no longer be used (for example after a fault of the device's secure storage), the app cannot open
  its encrypted data anymore. It then offers to **delete the encrypted data permanently** so that you can keep using
  the app; nothing is deleted unless you confirm twice. You can restore a backup afterwards.
  <!-- TODO(legal-review): encrypted-data cleanup after lost keys (claude/features/storage-encryption.md, *Encrypted-data cleanup*). -->
- Your acceptance of these terms and the export and sharing history (which contain no record contents, file names or
  recipients) are stored without encryption, also when "Encrypt stored data" is on, so that they remain available.
  <!-- TODO(legal-review): unencrypted system data (claude/data/system-db.md). -->
- Your app settings, including the default email recipient if you enter one, are also stored without encryption, even when
  "Encrypt stored data" is on. A saved export password is always encrypted.
  <!-- TODO(legal-review): unencrypted settings (claude/main/privacy-legal.md, *Data inventory*; 2026-12-25). -->
- App data is excluded from automatic cloud backups and device-to-device transfers.
- No method of storage is completely secure. Keep your device protected with a screen lock and up-to-date software.

## 6. When data leaves your device (only by your action)

**Exports.** When you export records, the app creates a spreadsheet or text file and opens the app you choose, such as
an email app, WhatsApp or Telegram, with the file attached. From that moment:
- The file is handled by that third-party app and service under **its own terms and privacy policy**, not ours.
- By default, the file is **not protected by the app**. Once encryption is allowed, you can turn on **"Encrypt
  exported and shared files"** under Settings → Security; files are then protected with a password (encrypted ZIP). Send the password to your
  recipient through a different channel.
- You are responsible for choosing the recipient and the channel, and for complying with any laws that apply to the
  data you send.

**Backups.** You can create a backup file and save or send it wherever you choose. If you have allowed encryption and
**"Encrypt backups"** is on, the backup is protected with a password; otherwise **anyone who gets the backup file can
read all your data**. Keep backups and their passwords safe. We cannot recover a lost backup password.

**Diagnostics.** See section 7.

**Rating the app on Google Play.** After you save a record, the app may ask Google Play on your device to show its card for
rating the app. Google Play decides whether the card appears. The app does not pass any of your records or other
content to Google Play, but Google Play can see that the request comes from this app. If you rate the app or write a
review, you send it to Google, which handles it under **its own terms and privacy policy** and publishes reviews on
Google Play. The app is not told whether you saw the card or rated the app. If Google Play is not available on your
device, nothing happens.
<!-- TODO(legal-review): the Google Play paragraph (claude/features/app-review.md, 2026-12-24). The Google APIs Terms of
  Service (§3.d) require the privacy policy to describe what is shared with Google; compare the wording with Google's
  published data practices of the In-App Review library. -->

We never receive exported files or backups unless you send them to us yourself.

## 7. Diagnostics log

To help fix problems without any tracking, the app keeps a small **local** log of technical errors. It contains:
- the date and time
- the app version
- the device model and Android version
- the app language and region
- whether encryption is on
- technical error details (error type and code location)

It **never** contains your records, field values, photos, audio clips, passwords, file names or recipients.

When "Encrypt stored data" is on, the log is encrypted too. Only while the app cannot use its encryption keys (for example
while it is starting, or after a fault of the device's secure storage) are new entries kept in a small file without
encryption; they are moved into the encrypted log as soon as the keys work again.
<!-- TODO(legal-review): unencrypted diagnostics entries (claude/main/robustness.md, 2026-12-25). -->

The log stays on your device, is limited in size, and older entries are deleted automatically after 30 days. It is sent to
us **only if you choose "Send diagnostics"** in Settings. Before sending, you see exactly what it contains. If you send
it, we use it only to investigate and fix problems, and we delete it when it is no longer needed for that purpose.
You can clear the log at any time.

## 8. Data retention and deletion

- You choose how long records are kept (Settings → Data → "Keep records for"). The default is to keep records until you
  delete them. Records older than your chosen period, including their photos and audio clips, are deleted automatically. The app
  checks for such records at an interval you choose (Settings → Data → "Delete expired records"; weekly by default),
  so a record may remain on your device for up to one interval after its period ends. If your device was restarted or
  the app was force-stopped, this check may not run until you next open the app, so a record may remain on your device
  longer. <!-- TODO(legal-review): added 2026-12-24 with the retention cleanup. -->
- Tasks are kept until you delete them, unless you turn on Settings → Data → "Delete expired tasks"; then tasks older
  than your chosen period, including their photos and audio clips, are deleted the same way. Contacts, categories and
  locations are kept until you delete them.
- You can delete individual records at any time, or delete **all** app data (Settings → Data → "Delete all data").
- Uninstalling the app deletes all data stored by the app on your device.
- Laws in your country may require you to keep certain business records for a minimum period. Choosing a
  retention period that meets those requirements is your responsibility.

## 9. If you contact us

If you email us or send us a diagnostics report, we receive your email address, your message and anything you attach.
We use this only to respond to you and to improve the app, on the basis of our legitimate interest in providing support.
We keep it only as long as needed for that purpose or as required by law, and we do not sell or share it for marketing.

If you write to us through WhatsApp or Telegram, we receive your message and the profile details the service shows us,
such as your user name or phone number. The provider of the service also processes your message under its own privacy
policy, which we do not control. Please do not send us personal data about other people.
<!-- TODO(legal-review): the WhatsApp and Telegram paragraph. -->

## 10. Your rights

Depending on where you live, you may have rights under data-protection laws (such as the EU/UK GDPR, or the
California CCPA/CPRA and similar laws). These can include the right to access, correct, delete or restrict the use of
your personal data, the right to object, the right to data portability, and the right to complain to a supervisory authority.

Because the app does not send your data to us, you can exercise most of these rights **directly in the app**: view, edit,
export and delete your records. For data you have sent us directly (section 9), contact us at [CONTACT_EMAIL].

We do not sell personal data, and we do not "share" it for cross-context behavioural advertising.

## 11. Children

The app is intended only for adults aged 18 or over, and is not directed at children. The app asks you to confirm that you are
18 or over before use. We do not knowingly receive data from children.

## 12. Changes to this policy

We may update this Privacy Policy, for example when the app's features change. The version and effective date at the
top show the current version. If we make significant changes, the app will show you the updated policy and ask you to
accept it before you continue.

## 13. Contact

[COMPANY_NAME]
[COMPANY_ADDRESS]
[CONTACT_EMAIL]

<!-- TODO(legal-review): add an EU/UK representative and data protection officer if required; confirm the legal bases
     and retention for support data; add a country-specific section (e.g., for California or Brazil) if distribution requires it. -->
