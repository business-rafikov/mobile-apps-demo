# UI structure and icons

The app's main structure: the main page with its sections, the lists of each section, the update forms, and the
icons. Common (master-owned). Requested 2026-10-07 as the result of the UI redesign; implemented 2026-10-19 (build
sequence step 8, phase C) as far as the sections exist: Categories, Contacts and Groups in phase F (`features/categories.md`,
`features/contacts.md`), Tasks (`features/tasks.md`) and Locations (`features/locations.md`); the Settings page in step 11, phase 11a (`features/settings.md`). Code: `main/architecture.md`, *Navigation*.

## Main page
- The start destination after onboarding and the App lock: a list of section buttons, each with an illustrative icon
  (*Icons*) and its name.
- **Main sections**, visually emphasised (larger buttons, at the top): **Items** (the domain's records), **Tasks**,
  **Contacts**.
- **Additional sections**, smaller, below them: **Groups** (contact groups, `data/common-db.md`), **Categories**,
  **Locations**, **Settings**.
- All seven sections are visible on the main page by design, without scrolling on a typical phone and without
  opening any menu; nothing is reached only through Settings.
- **New item shortcut:** a large **New item** button (named after the domain's item, *Domain sections and names*) on
  the main page opens the empty update form of an item directly, so the most frequent action is one tap from the
  start screen. Items → Add new opens the same form.
- Messages appear as cards above the sections: the low-storage alert (`main/robustness.md`), then the backup reminder
  (`data/data-lifecycle.md`, *Backup & restore*).
- Tapping a section opens its list; Back returns to the main page. Settings opens its
  page (*Settings section* below).
- **Layout:** the title (the app name), the New item button across the full width, the main sections as large cards
  (icon above the name, three per row), the additional sections as smaller cards (icon beside the name, two per row).
  A row holds only as many cards as fit at the current font size, so names are never broken inside a word; at large
  font sizes the page scrolls.
- **Domain sections and names:** a domain may add its own sections to the main page and rename any common section in
  the UI (e.g. Items as "Vehicles", Contacts as "Partners"), through its domain contract and its own strings
  (`domain/`). Only the displayed names change; the internal names in code and databases (items, tasks, contacts,
  groups, categories, locations) stay the same.
  - An own section has a name, an icon (a monochrome drawable and optionally a multicolored one, *Icons*) and a large or
    small button. Large ones follow the common main sections, small ones stand before Settings.
  - Its screen comes from the domain module and has Back and Home like every other screen
    (`decisions/0007-domain-sections-and-settings.md`).

## Navigation (decided 2026-10-07)
- **No bottom navigation bar** and no tabs: the main page is the only hub. Every section, list and form uses the full
  screen height.
- Every screen below the main page has a **Home** icon in its top bar that returns to the main page in one tap, besides
  Back. Unsaved input survives the way it does on Back (drafts, `features/capture.md`).
- Options considered: no bar without shortcuts, and a small bottom bar of 3–4 tabs (`main/rejections.md`).

## Section lists (every section except Settings)
- The section's records as a list, with three controls at the top, each with an icon: **Filter**, **Export** and
  **Add new**.
- **Add new** opens the empty update form of the section (a new record).
- **Implemented for Items:** Filter shows and hides the search, sort and filter controls (`features/records.md`); it
  is shown selected while they are visible, and they stay visible while a search or filter narrows the list. The
  selection bar has Export too, for the selected items only.
- **Export** exports the records the list currently shows, after its filters, in every section the same way as items
  (`features/export.md`); it is disabled while the list shows none.
- **Filter:**
  - every list has a text filter field;
  - **Items** have a second variant as well: a separate filter form that filters items by all their related records
    (`features/records.md`, *Filter form*).
- **Tapping a record opens its update form**; there is no read-only view (decided 2026-10-07). The form has a **Delete** button with an
  icon; it asks for confirmation before deleting, with the warnings of the record's kind (e.g. a contact in use,
  `data/common-db.md`), then returns to the list.
  Implemented for Items (`features/capture.md`, *Item form*; `features/records.md`, *Delete*), where a long press in
  the list also selects several items for deleting. Delete's icon is the 🗑️ wastebasket (*Icons*), in the form and
  in the list's selection bar.
- **Shared frames:** the lists of Contacts, Groups, Tasks, Categories and Locations share one list frame
  (`SectionList`), and their forms one form frame (`SectionForm`: loading, a record that is gone, and the question
  before unsaved changes are discarded), both in `:core:ui`. A new section uses them too. The Items list and the Item
  form keep their own, because they have search, sorting, selection and codes.

## Settings section
- A single page with all settings (`features/settings.md`), grouped by their sections, changed in place; no Add new,
  no Export, no separate update forms.
- A text field at the top filters the page by setting name (the localized name, matched as in
  `main/localization.md` §5, *Search*), for quick navigation; sections without a match are hidden.
- Every entry shows its name and current value. Switches change at once; the other values open a dialog with their
  options, a searchable list or a text field. App language and Export language open the language list of onboarding
  (`main/localization.md` §3) on a page of its own, with the default above it. Every choice is stored at once.

## Icons
- **Everywhere:** every section button, control, button and header carries a standard illustrative icon whose meaning
  is the usual one (add, delete, filter, export, settings…), together with its text or an accessibility description.
  Directional icons are mirrored in right-to-left layouts (`main/localization.md` §5).
- **Icon style** setting (`features/settings.md`): multicolored or black and white; multicolored by default, so the UI
  feels friendly and game-like. Black-and-white icons take the theme's content colour, so they work in light and
  dark themes.
- **Motifs:** Items 📦 package, Tasks 📋 clipboard, Contacts 📇 card index, Groups 👥 busts in silhouette, Categories
  🏷️ label, Locations 📍 round pushpin, Settings ⚙️ gear, New item and Add new ➕ plus, Home 🏠 house, Search 🔍
  magnifying glass, Export 📤 outbox tray, Email ✉️ envelope, messengers 💬 speech balloon, Save to device 💾 floppy disk; Share is
  the Material Symbol "share", Filter is the Material Symbol "filter_list", show and hide password
  "visibility" and "visibility_off". Further motifs are added with the screens that need
  them.
- **Icon set:** Microsoft's Fluent UI Emoji (`microsoft/fluentui-emoji`, MIT): its *Flat* style for multicolored and
  its *High Contrast* style for black and white, so both styles show the same motif. Where it has no fitting motif
  (e.g. filter), a Material Symbol (Apache-2.0, `main/architecture.md`, *Icons*) is used, tinted with theme colours
  in the multicolored style.
- **Rules:** icons are copied as vector drawables with their source noted, never loaded at runtime; only licences on
  the allow-list (`main/architecture.md`, *Licence policy*); every icon set is listed on the open-source licenses
  screen; no third-party logos or brand styling (`main/architecture.md`, *Third-party names and logos*); people
  motifs only in the default, non-specific skin tone.

