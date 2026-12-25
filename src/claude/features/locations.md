# Locations

The Locations section: places such as yards, sites or offices, each with photos and coordinates, linked to other records.
The tables, limits and links are in `data/common-db.md` (*`locations`* and the tables after it), the section's place
in `main/ui.md`. The module `:feature:locations` fills the shared record form of `:core:forms`
(`decisions/0005-shared-record-form-module.md`).

## Location list
- The names, sorted by the formatting locale's collator. The filter matches the name like every search and is kept
  like every list filter. States as in the contact list (`features/contacts.md`). Locations are read whole.
- Tapping a location opens its form; several locations cannot be selected at once.

## Location form
- **Name** (required), **coordinates** (*Coordinates*), **photos** as in the Item form. A location has no audio clips.
- **Related items, tasks, contacts and categories** are chosen as in the task form (`features/tasks.md`, *Task form*);
  done tasks can be chosen too. The links are edited only here, not in the forms of the linked records.
- **Drafts and saving** follow the task form too; the draft also keeps the coordinates.
- **Delete** (existing locations): a confirmation with the number of photos and the number of linked items, tasks and
  contacts together. Categories are not counted: they only sort the location. All linked records stay.
- The deletes of a contact, task or category do not mention linked locations; only the link goes.

## Coordinates
Each entry shows latitude and longitude in degrees, the accuracy in metres and the time it was taken, in the user's formats, with
Remove. Coordinates cannot be typed (`main/rejections.md`); an entry is never changed, only added or removed.
- **Get coordinates** first explains what happens and lets the user choose **Precise** (preselected) or
  **Approximate**; Continue asks for the permission when it is missing (`main/permissions.md`). The button is hidden
  once the location has the most entries allowed.
- **Measuring** takes at most 30 seconds. The form shows a bar that fills over this time and the best accuracy so far;
  Stop ends it early. The most accurate reading becomes one new entry. Save, and leaving the form or the app, also end
  the measurement and keep that reading. The position is never read at any other time.
- **Sources:** every enabled provider of Android's `LocationManager` (satellite, network, fused), without Google Play
  services. Readings without an accuracy, or older than 10 seconds when they arrive, are ignored.
- **Approximate** never stores more than a rough position, also when the app may read precise ones: degrees are rounded to
  2 decimals (about a kilometre) and 800 m, the most this moves a point, are added to the accuracy.
- **Precise with approximate access only:** when the user allows only that in Android's question, the measurement runs with it, and the
  stored accuracy shows how rough the result is.
- **Problems:** no reading → a short message and no entry; location turned off on the device → a dialog that leads to
  the device's location settings; access denied for good → a dialog that leads to the app's system settings.
