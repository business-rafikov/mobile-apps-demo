# Data capture: photos, audio, QR, barcodes & manual input

## Photos
- **Camera:** prefer `ActivityResultContracts.TakePicture` into a `FileProvider` URI in `cacheDir/tmp/`, then process
  into app-private storage. The temp file's path survives process death (the camera app may push the app out of
  memory), and the file is deleted after processing or when the camera was cancelled.
  No `CAMERA` permission (`main/permissions.md`).
- **Gallery:** `ActivityResultContracts.PickVisualMedia` (system photo picker); no storage or media permission
  (`main/permissions.md`).
- **Processing pipeline (MUST, off the main thread):**
  1. Decode with downsampling (never load full-resolution bitmaps into memory; see `main/robustness.md`).
  2. Apply the EXIF orientation to pixels.
  3. **Strip all EXIF metadata** (GPS, device, timestamps, thumbnails) by re-encoding. Never copy the original file.
  4. Resize to the maximum long edge and encode JPEG or WebP at the quality of the owner's photo policy
     (`PhotoPolicy`; defaults: long edge 2000 px, quality 85) with the platform encoder (`Bitmap.compress`). **NEVER** bundle an image codec library (see *Audio*, *Platform codecs
     only*). The stored photo is a lossy copy, not the original file; the terms of use say so.
  5. Write to `filesDir/photos/<ownerId>/<uuid>.<ext>`, encrypted with Tink StreamingAEAD when storage encryption
     is ON (`features/storage-encryption.md`).
  6. Delete the temp file.
- Photo file names are random UUIDs. They never contain user data.
- Handle cancellation and storage-full errors (`main/robustness.md`).
- **Owners:** photos and audio clips belong to a domain item or a task, stored as the owner's table and ID
  (`data/common-db.md`). Below, "record" means either. Tasks use the common task limits (`data/common-db.md`,
  `tasks`); items use the domain's limits.
- **Photos per record:** every record can have **several photos** (one-to-many, linked by its owner ID). The allowed
  number is defined **per domain in `domain/` [*Domain lookup*, CLAUDE.md §1]** (minimum, default 0, and maximum) and implemented in
  `DomainConfig`. Common code never hardcodes an item count (task limits are common, `data/common-db.md`).
  - The UI shows the count and the limit (e.g., "3 of 10", a localized plural string). "Add photo" is hidden or
    disabled once the maximum is reached.
  - The gallery uses `PickMultipleVisualMedia(maxItems = remaining)`, where `remaining` is the maximum minus the
    photos already attached. With `remaining == 1`, use `PickVisualMedia`. The camera adds one photo per capture.
  - The user can remove photos and change their order. The order is stored in the `photos` table and used in the
    detail screen and in exports.
  - Saving a record with fewer photos than the domain's minimum shows a localized validation error.
  - The photo service in `:core:data` also enforces the maximum and rejects extra photos, so no screen or import path
    (e.g., restore from backup) can exceed it.
- Photo size limits (maximum long edge, encoding quality) also come from `DomainConfig` (`PhotoPolicy`; for tasks, the
  defaults).
- **Photo management is common:** the photo service in `:core:data` stores the files and their metadata in the
  `photos` table of `common.db`, keyed by the owner's table and ID (`main/branches.md`, `data/common-db.md`). Domains never store photos
  themselves; they use the service.

## Audio
Audio clips (field type `AUDIO`, `main/field-types.md`) work like photos: several clips per record, stored by a common
service in `common.db`, never by the domain.
- **Record:** in-app recording with `MediaRecorder` (AAC-LC in MPEG-4, mono, 64 kbps) into `cacheDir/tmp/`.
  - Needs the `RECORD_AUDIO` permission, requested as `main/permissions.md` specifies.
  - Recording runs only while the capture screen is visible. Show a visible recording indicator and the elapsed
    time. Leaving the screen or the app stops the recording and keeps the clip recorded so far.
  - Recording stops automatically at the domain's maximum clip duration.
- **Pick:** existing audio files through SAF (`ActivityResultContracts.OpenDocument` with `audio/*`, or
  `OpenMultipleDocuments` while more than one clip is allowed), without a permission (`main/permissions.md`). A picked clip longer than the domain's maximum duration is rejected with a localized error.
- **Platform codecs only (MUST):** all encoding, decoding and playback use the Android platform codecs
  (`MediaRecorder`, `MediaCodec`, `MediaExtractor`, `MediaMuxer`, `MediaPlayer`). **NEVER** bundle an audio or video
  codec library or a library that brings its own codecs (e.g., FFmpeg, FDK-AAC, libopus, LAME, Media3 decoder
  extensions). The device's platform codecs carry the codec patent licensing; a bundled codec would make the app
  responsible for it. The same applies to image codecs (*Photos* above).
- **Processing pipeline (MUST, off the main thread), for recorded and picked clips:**
  1. Re-encode to AAC-LC mono in an MPEG-4 container (`.m4a`) with the platform `MediaExtractor` / `MediaCodec` /
     `MediaMuxer`. Never copy the original file. The result is lossy and is not the original file; the terms of use
     say so.
  2. Re-encoding **strips all metadata** (location, device, title, album, cover art, original timestamps, comments).
  3. **Except copyright and artist (MUST keep):** if the source has an artist or copyright tag, the same text is
     written into the new file's MPEG-4 tags (`udta/meta/ilst`: `©ART` artist, `cprt` copyright).
     - Artist: read with `MediaMetadataRetriever` (`METADATA_KEY_ARTIST`).
     - Copyright: the platform has no key for it, so a small in-house tag reader extracts it from ID3v2 (`TCOP`),
       MPEG-4 (`cprt`) and Vorbis/Opus comments (`COPYRIGHT`). Other source formats have no copyright tag to keep.
     - `MediaMuxer` cannot write these tags, so a small in-house MPEG-4 box writer adds them after muxing (and shifts
       the chunk offsets if `moov` precedes `mdat`). This is container writing, not a codec.
     - Never set a location or any other tag. Clips recorded in the app have no tags.
  4. Write to `filesDir/audio/<ownerId>/<uuid>.m4a`, encrypted with Tink StreamingAEAD when storage encryption is
     ON (`features/storage-encryption.md`).
  5. Delete the temp file.
- Audio file names are random UUIDs. They never contain user data.
- **Playback:** `MediaPlayer` with a `MediaDataSource` that decrypts through Tink's seekable streaming decryption.
  Never decrypt to a plaintext temp file.
- **Clips per record:** the domain defines the minimum (default 0) and maximum number of clips and the maximum clip
  duration per record in `domain/`, implemented in `DomainConfig`. Common code never hardcodes them for items.
  - The UI shows the count and the limit (a localized plural string), and hides or disables Record and Pick once the
    maximum is reached.
  - The user can remove clips and change their order. The order is stored in the `audio` table and used in the
    detail screen and in exports.
  - Saving a record with fewer clips than the minimum shows a localized validation error.
  - The audio service also enforces the maximum count and duration, so no screen or import path (e.g., restore from
    backup) can exceed them.
- **Audio management is common:** the audio service in `:core:data` stores the files and their metadata in the
  `audio` table of `common.db`, keyed by the owner's table and ID, with the same save order, delete and orphan-sweep
  rules as photos (`main/branches.md`). Domains never store audio themselves; they use the service.
- Handle cancellation and storage-full errors (`main/robustness.md`).

## Scanned codes (QR and barcodes)
Reading QRs and barcodes from pictures (field types `QR` and `BARCODE`): `features/scanned-codes.md`.

## Manual input
- Forms are **generated from `FieldDefinition`s** in the active `DomainConfig` (`domain/`). The input control,
  validation and stored value of each field come from its type (`main/field-types.md`).
- Validate on input (after first blur) and on save. Show localized inline errors. A field's error appears once the
  user has left it (picker-type controls such as dates, choices and Yes / No: as soon as they change); a refused
  save shows the errors of every field. An empty optional field has no value; whitespace alone counts as empty.
- **Controls per type** (input details per type: `main/field-types.md`): text fields; number fields with the unit,
  the percent sign or the currency symbol after the number; date and date-time pickers (dates limited to the field's
  range); a dropdown for declared choices and the searchable currency list for currency choices; chips for multiple
  choice; the three-state Yes / No / Not set control; the phone input control; messenger fields with the Phone number /
  Username selector (and the phone input control's country button for phone numbers); scanned codes shown read only
  with Read, Read again and Clear. Required fields are marked in their label.
  Choices side by side turn into wrapping chips when a text (with the selection mark) does not fit in one line.
- **Locale-aware parsing** is defined in `main/localization.md` (decimal/grouping separators, native digits, minus sign).
- **Drafts:** autosave form state (debounced) into the common `drafts` table in `common.db` (`data/common-db.md`) for items, tasks and contacts alike,
  plus `SavedStateHandle`, so process death, language change or rotation never loses input. Offer to resume a draft on return. Drafts follow the encryption and
  retention rules like records.
  - **Autosave:** once the entries have not changed for 1 second. A new record's draft is stored under the ID the
    record will get, and that ID is used when it is saved; the draft is deleted after the record is saved, and when
    the user discards the entries. A failed draft write is recorded in the diagnostics log as a code only and retried
    with the next change.
  - **Resume (Item form):** for a new item, while the form has no entries, the newest draft of an earlier new record
    is offered in a note above the form with the time of its last change: *Continue* loads it (replacing nothing typed
    yet), *Discard it* deletes it. For an existing item, its own draft (unsaved changes from an earlier visit) is offered
    the same way; until the user continues it, the form shows the saved values and hides the photos and clips the draft
    added. *Discard it* deletes the draft and those photos and clips.
- Unsaved-changes confirmation on back navigation.

## Item form
The update form of an item (`main/ui.md`, *Section lists*), for a new item or an existing one.
- **Opened by:** New item on the main page and Add new of the Items list (an empty form of a **new record**), and a
  tap on an item in the Items list (the **existing record**, `features/records.md`). The top bar shows the domain's
  name of a new item, or for an existing item its headline (the domain's first list field, formatted as in the list;
  the Items section's name while it has none). Then the generated form, Save, and for an existing item Delete
  (`features/records.md`, *Delete*). While an existing item is read, the loading state is shown; an item that no
  longer exists (e.g. deleted by retention meanwhile) shows a message instead of the form.
- **Save:** a valid form is saved. A new item opened from New item on the main page is confirmed with a short message
  and the form starts empty for the next record (decided 2026-10-06); a new item opened by Add new of the Items list,
  and an existing item, close the form and return to the list (decided 2026-10-21). An existing item keeps its creation
  time and gets a new last-change time. An invalid form is not saved and shows every error. A failed save keeps the
  entries and says so. While saving, Save shows the busy indicator and the form is disabled
  (`features/progress-feedback.md`).
- **Photos and clips of an existing item (decided 2026-10-21):** photos and clips the user adds are stored at once,
  like those of a new item; removing and reordering the item's earlier photos and clips only take effect on Save, so
  the form shows them removed or reordered while they stay stored. Discarding the changes deletes the photos and clips
  added while editing and leaves the earlier ones as they were. The item's draft names its earlier photos and clips
  and the waiting changes (IDs only, `data/common-db.md`, `drafts`), so this also holds after process death.
- Each saved phone number (also of a messenger contact) moves its country to the front of the phone input control's
  recent block (`main/field-types.md`, *Phone input control*).
- **Calculation results:** below the domain's fields, the result of each of its calculations, read only and updated with
  every entry, formatted like a field of that kind. Without a needed entry (or with an invalid one) a result is "Not
  set"; an error is named (division by zero, too large, invalid). The hint of `features/calculations.md` follows. A
  domain without calculations shows nothing here.
- **Categories and contacts:** below those, the item's categories (`features/categories.md`, *Item
  categories*) and related contacts (`features/contacts.md`, *Item contacts*).
- **Back and Home** with unsaved entries ask whether to discard them; discarding deletes the draft and the photos and
  clips that would be lost (all of a new item, the added ones of an existing item) and goes back or to the main page.
  Without unsaved entries both leave at once.
- **Photos and clips** of the new record are stored as soon as they are added, under the ID the record will get; the
  draft is written first, so the orphan sweep keeps them (`decisions/0001-attachments-before-the-record.md`). Save
  also checks the minimum numbers of photos and clips and shows the error in their section.
- **Photo section:** the count and limit, each photo as a thumbnail (decrypted in memory only) with *Earlier*,
  *Later* and *Remove*, then *Take photo* (system camera) and *Choose photos* (photo picker) while the maximum is not
  reached. A picked set larger than the remaining count is cut to it.
- **Audio section:** the count, limit and maximum clip duration, each clip with its length, *Play* / *Stop*,
  *Earlier*, *Later* and *Remove*, then *Record* and *Choose audio files*. While recording: a red dot, the elapsed
  time and *Stop*; the other media controls are disabled. Leaving the tab or the app stops the recording and keeps
  the clip.
- **One media action at a time:** adding, processing, reordering, removing and reading a code run one after another;
  while one runs, the media controls are disabled and show the busy indicator after its delay
  (`features/progress-feedback.md`). Save waits until it has finished.
- **Reading a code:** *Read from picture* opens a dialog with the field's limitations note (`features/scanned-codes.md`)
  and *Take picture* / *Choose picture*. The decoded code fills the field; no code, several codes or an unreadable
  picture show a short message.
- **Messages:** limits reached, unusable photos or clips, a clip that is too long, storage full, recording or playback
  failures and the code-reading results are short messages; the form stays as it is.
- **Selecting related records (MUST, specified 2026-10-05):** every control that selects a related record (e.g., a
  task's assignee or related contacts, an item's categories or related contacts, a parent category) shows the
  records as a **list with a text field to search in it**, in the same selection control (dialog or sheet).
  - The search field is at the top and filters the list as the user types; the list stays sorted with the locale
    collator. Matching follows `main/localization.md` §5, *Search* (NFC, locale case rules, optional diacritic
    folding); it matches anywhere in the record's shown name, and for contacts also in the phone number.
  - **Phone numbers in the search:** numbers are stored in E.164 (`+79063293556`), but users type them as they know
    them (`8 906 329…`, `0906…`). When the search text consists of digits and phone formatting characters, it is
    also normalized like the phone input control (default region, `main/field-types.md`), and a contact matches when
    its stored number contains either the typed digits or the normalized digits. A partial number (too short to
    normalize) is also matched with the default region's national prefix replaced by its calling code, so `8906`
    with region Russia finds `+7906…` and `0906` with region UK finds `+44906…`.
  - The search starts empty and shows the whole list; already selected records stay marked while filtering.
  - Long lists load page by page (Paging 3, `main/robustness.md`); an empty result shows a localized "nothing found"
    state.
  - **Creating a contact from the list:** every list that selects contacts offers *New contact*, which opens the contact
    form with the search text prefilled, and *Choose from phone contacts*, which opens the same form with the phone's
    picker already open (`features/contacts.md`, *Contact form*). Saving returns to the form that asked and selects the
    new contact there, added to several choices or replacing a single one. The first form keeps its entries meanwhile.
  - The same applies to other long selection lists, e.g., the country list of the phone input control
    (`main/field-types.md`).

## Optional OCR (only if the domain needs it)
OCR (reading text from a photo, e.g., a receipt total) is **not included by default**. It is added only when a domain's
requirements call for it, and the domain declares it in `domain/`. Domains without OCR ship no OCR code or data.
- **Engine: Tesseract**, via an Android wrapper such as Tesseract4Android (Apache-2.0; its bundled Leptonica library
  uses a BSD-style licence). Fully on-device and offline.
  - **NEVER** use cloud OCR. Google ML Kit and other proprietary OCR SDKs are not used: they fall under "ask first" in
    the licence policy and may contact external servers (`main/architecture.md`).
- **Adding it** is master work the first time: an optional common module `:core:ocr` wrapping Tesseract, which only
  domains needing OCR depend on. Because only the active domain is built, Tesseract ships only in those domain
  apps. The dependency and wrapper choice still need the user's approval and an ADR (`main/architecture.md`).
- **Language data:** bundle only the `.traineddata` files for the languages the domain needs (prefer the smaller
  `tessdata_fast` models, Apache-2.0), as assets of the domain module. Each language adds several MB. List them on the
  open-source licenses screen as manual entries.
- **Processing:** off the main thread, on the already processed (EXIF-stripped, downsampled) image. Never keep the
  recognised text anywhere except the form fields: no logs, no temp files.
- Extracted values always go into editable fields for user confirmation. Never save OCR output unreviewed.
- The recognition language follows the domain and localization settings.
