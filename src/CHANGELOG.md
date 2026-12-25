# Changelog

Common (master) changes. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Domain-specific changes go in `CHANGELOG_DOMAIN.md` in the domain branch (`claude/main/release.md`).

## [Unreleased]

### Added
- Main page with all sections at a glance: a large New item button, Items, Tasks and Contacts as large buttons, and
  Groups, Categories, Locations and Settings below them. Every screen has Back and a Home button that returns to the
  main page.
- Google Play may now and then show its own card for rating the app after you save a record, at the earliest 30 days after
  you first accepted the terms. The app itself never asks and sends nothing.
- Friendly multicolored icons throughout the app, with a black-and-white style for later selection in Settings.
- The app in 149 language choices from Africa, Asia and Latin America, many South Asian languages also in Latin
  script. The language list is searchable and grouped by region, with English and the languages of your country on
  top.
- Local diagnostics log of technical errors (no user data), kept on the device for up to 30 days.
- Filter form of the records list: show only records linked to chosen contacts, categories, locations or
  task types.
- First-launch onboarding: choose the app language, your country (for number, date and phone formats) and the currency
  for all amounts, confirm you are 18 or older, read and accept the Terms of Use
  and the Privacy Policy, and optionally turn on encryption right away. Updated legal documents are shown for
  acceptance again.
- New item form: enter a new record in a form with a suitable control for every field (numbers in your language's
  format, date pickers, choices, Yes / No / Not set, phone numbers with a searchable country list, messenger
  contacts), with inline checks and Save. After saving, the form is empty for the next record.
- Unsaved entries in the New item form are kept as a draft; when you come back, you can continue or discard it.
- Photos and audio clips for records: take photos with the camera or choose them, record with the microphone or choose
  audio files, play, reorder and remove them. Photos are stored without location or other camera data; audio clips
  without their tags, except artist and copyright.
- Read a QR or barcode from a picture into its field, with tips on what the on-device reader can read.
- Items list: the saved records, newest first, loaded page by page, with their main fields formatted for your
  language. Tap Filter to search them, sort them (newest, oldest, title A–Z in your language's order) and filter them;
  Add new opens the New item form.
- Edit and delete items: tap an item to change it in its form, with Delete. Photo and audio changes take effect only
  when you save, and unsaved changes are kept as a draft for later. Long-press items in the list to select several
  (or all) and delete them together. Deleting asks first and also removes the item's photos, audio clips and links.
- After Add new in the Items list, saving returns to the list.
- Contacts and groups: keep the people and businesses you work with, with phone number and messengers, copy them from
  your phone's contacts, and sort them into groups (sellers, buyers, customers and more, ready-made and renamable). A
  record's form can link it to any number of contacts.
- Tasks: keep tasks and issues with severity, deadline, cost, details, photos and audio clips; assign a contact, link
  contacts and records, and mark tasks as done. The list shows the earliest deadline first and hides done tasks until
  you ask for them.
- Locations: keep places with photos and coordinates, and link them to records, tasks, contacts and categories. Get
  coordinates reads your device's position when you tap it, precisely or approximately, and keeps the most accurate
  result.
- Create a contact, or copy one from your phone, right from the list where you select contacts.
- Categories: build a two-level category tree in the new Categories section (with a name filter), and choose any
  number of categories for each record in its form.

- Export items to a spreadsheet (XLSX), a simple table (CSV) or readable text (TXT): everything the list currently
  shows, or only the selected items, on request with their photos and audio clips. A progress bar shows how far it is,
  and the export can be cancelled.
- Export tasks, contacts, groups, categories and locations the same way, with the names of their linked records.
- Settings page with a filter by name: app language, region format, theme, currency, icon style, the defaults of an
  export and whether a search ignores accents.
- Send an export by email, WhatsApp or Telegram, with any other app, or save it to a folder on the device.
- Create a backup of all your data, with a password if you want, and restore it on this or another device: add it to
  the existing data or replace them.
- Choose how long records are kept (forever by default): older records, and on request older tasks, are then deleted
  automatically. Before anything is deleted, the app shows how many are affected.
- When encrypted data can no longer be read on the device, the app offers to delete it and restore a backup in one go.
- Backup reminder on the main page when no backup was made for a while, adjustable or off.
- Delete all data: removes everything this app has stored on the device and resets its settings.
- Security settings: allow encryption, encrypt your stored data (also later, with existing data), exported files and
  backups, and remember or forget the export password.
- App lock: open the app only with your fingerprint, face or the screen lock of your device, with an adjustable time until
  it locks again.
- About section in Settings: read the Terms of Use and the Privacy Policy again, contact the developer by WhatsApp,
  Telegram or email, see the app version and the open-source software in the app with its licences.
- A warning on the main page when the storage of your device is about to run out, at most once a day.
- Send diagnostics: look at the technical error log and send it to the developer if you want to, or clear it.
- Exported and shared files: a page in Settings lists every export, backup and diagnostics report that left the app, with
  date, target and whether it was encrypted.

### Changed
- Buttons that save or change data show a busy indicator when the action takes a moment, and a second tap is
  ignored.
- When the storage of your device is full, the app says so and names the space it needs before you take a photo or record,
  and when a record cannot be saved.
- Progress indicators stay visible when the animations of your device are turned off.
- Choices with long texts are shown completely.
- Photo previews appear faster when you see them again.

### Fixed
- New and changed contacts: the country of a messenger's phone number is now among the recent countries too, as in the
  Item form.
- A setting, or an answer at the first start, that cannot be saved, for example because the storage is full, shows a message
  instead of closing the app.
- A photo that cannot be stored because the storage is full shows a message instead of closing the app.
- A damaged internal file no longer keeps you out of the app or stops "Delete all data"; whether your data is
  encrypted is recognized again from a second copy or from the data itself.
- Sharing a file, and saving or discarding a form, no longer close the app when the storage is full.
- A photo, audio file, code picture or backup from an app that reports an error no longer closes this app.
- A damaged audio file can no longer fill the storage or keep the photo and audio buttons blocked.
- A draft that cannot be read for the moment is kept instead of closing the app.
- Some audio files with a sampling rate above 48 kHz are no longer refused as unreadable.
- When a file with your records is damaged, the app no longer replaces it with an empty one without a word: it keeps the
  file and says so, and you decide whether to delete all data and restore a backup.
- Photos and audio clips that cannot be read, stored, moved or removed, and a microphone that another app uses, show a
  message instead of closing the app. A clip no longer starts playing after you have left the form.
- Group form: an error shown at the name is still shown after Android closed the app in the background and you return.

### Security
- The diagnostics log is encrypted as well while your stored data is encrypted.
- App data is excluded from Android cloud backup and device-to-device transfer.
- Photos and recordings left over when the app was closed while taking them are deleted at the next start, and shared
  files within about a day, also while the app stays closed.
- App lock also locks the app when you left it while the unlock window was open.
- When the secure storage of your device does not answer, the app stays usable or offers to try again. It suggests
  deleting your encrypted data only when the keys are lost or several tries have failed.
- When the app's settings cannot be read, the app locks and creates no export or backup, instead of treating your
  protection as turned off. Damaged settings are reset with App lock on, and a message tells you.
- Your encryption keys are kept when only their marker file was lost.
- Restoring a backup refuses manipulated files with impossible times or sizes or extreme nesting, and a time in the future counts
  as the time of the restore.
- Restoring a backup refuses files that are only partly encrypted or have contents of another type, and removes location
  and other metadata from restored photos and audio clips.
- Turning encryption on or off checks every photo and audio clip before the old files are deleted.
