# Records: list, detail, edit, delete

The Items section (`main/ui.md`) and the screens of a single record. The fields, their order and the list fields come
from the active domain (`domain/`, *Domain lookup* in CLAUDE.md §1); this file holds only the common behaviour. Built
in build sequence step 8 (`dev/build-sequence.md`); sections not built yet say so.

## Record list (Items section)
- Opened by Items on the main page: the top bar with the section's name (`main/ui.md`, *Section lists*), Filter and
  Add new, then the domain's records in the store's default order (the domain's list rules: `domain/`). Add new opens
  the Item form of a new item, and tapping an item opens its Item form (`features/capture.md`, *Item form*).
- **Paging:** the list reads the record store page by page through Paging 3 (`main/robustness.md`, *Performance*),
  50 records per page, never all at once. A further page loads when the end of the list comes near; it only appends,
  and every reload starts at the first page, because the store's cursors cannot be found again from a position.
- **Reloading:** the list reloads whenever the store reports a change (a save in the Item form, an edit, a delete,
  retention, a restore; `main/architecture.md`, *Domain contracts*).
- **List item:** the domain's list fields (`DomainConfig.listFields`) in their order. The first is the headline (at
  most two lines); each further field is a line "label: value". A field without a value shows "Not set".
- **Values** are formatted for the formatting locale by the shared value formatter of `:core:ui`, used by the list and
  the detail screen: numbers with their scale and unit, percentages, money in its currency with the currency's
  fraction digits, dates and date-times, option labels, Yes / No, phone numbers in international format, messenger
  contacts; phone numbers, emails, codes and other left-to-right values are wrapped for right-to-left text
  (`main/localization.md` §5, §6; `main/field-types.md`).
- **Export** opens the export screen (`features/export.md`, *Export screen*) with every record that matches the search and
  the filters, not only the pages loaded so far; in the selection mode, with the selected ones.
- **States** (`main/architecture.md`, *Coding conventions*; `features/progress-feedback.md`): the loading state while
  the first page loads; an empty state saying that the records the user adds appear here; when the first page
  cannot be read, a message with Retry; while a further page loads, the small indicator as the last item, and a failed
  further page shows the message with Retry as the last item.

## Search, sort and filters
- **Controls** above the list, shown while Filter is on or a search or filter narrows the list (`main/ui.md`,
  *Section lists*); each only when the domain offers it (`domain/`, *List*): a search field (with
  Clear while it has text), a sort chip "Sort: <order>" opening the domain's sort options, and one chip per filter
  "<filter>: <value>" opening *Any*, the field's values (Yes and No, or the choice options) and *Not set*. A chip
  with a chosen filter value is shown selected. The chip *More filters* opens the filter form and is selected while
  that form narrows the list; it is offered in every domain.
- **Sort:** the domain's sort options in their order; the first is the default. Text orders follow the formatting
  locale's collator (`main/localization.md` §5), computed by the store.
- **Filters:** on `BOOLEAN` or `CHOICE` fields only (checked by the configuration checker); *Not set* matches records
  without a value. Several filters must all match.
- **Search:** matches the typed text anywhere in the domain's search fields. Both sides are folded the same way:
  compatibility forms unified (full-width and half-width), case folded with the root locale's rules, and, while
  "Diacritic-insensitive search" is on (`features/settings.md`), combining marks removed. The search runs 300 ms after
  the last keystroke; clearing it, sorting and filtering apply at once. Search, filters and sort combine.
- **No match:** when search or filters leave no record, the list says so and offers *Clear search and filters*, which
  keeps the sort order.
- The search text, sort option, filter values and the choices of the filter form survive rotation and process death.

## Filter form
Narrows the list by the records an item is related to (decided 2026-12-23), on a page of its own:
- **Groups:** contacts, categories and locations, each chosen in the searchable multiple-choice list of the forms
  (`features/capture.md`, *Selecting related records*, without creating records there), and task types: an item matches
  a type through any task linked to it, done or not.
- **Matching:** within a group one chosen value is enough; every group with a choice must match; a group without a
  choice does not narrow. A category stands for its sub-categories too. The form combines with the search and the
  domain's filters.
- *Show records* applies the choices and returns to the list; Back leaves the list as it was; Clear empties the form.
  *Clear search and filters* of the list also empties it.
- The list follows changes of the links. A contact, category or location deleted meanwhile drops out of the filter.
- How the restriction reaches the domain's store: `decisions/0006-filtering-by-related-records.md`.

## Record detail
None (`main/ui.md`, *Section lists*): a record opens in its update form (*Edit*).

## Edit
In the Item form of the existing item (`features/capture.md`, *Item form*): the same generated form, drafts and
photo and clip sections as for a new item, with its categories (`features/categories.md`, *Item categories*) and
related contacts (`features/contacts.md`, *Item contacts*), Save and Delete.

## Delete
Deleting goes through the common record deleter of `:core:data`: the domain's record store deletes the items, then the
common services delete their photos, audio clips, links to common records and drafts, keyed by the IDs the store reports as
deleted (`main/branches.md`, *Databases across branches*); the orphan sweep covers a crash in between. Every delete
asks first; Delete then shows the busy indicator and the dialog cannot be dismissed while it runs
(`features/progress-feedback.md`). A failed delete keeps everything and says so with a short message.
- **One item:** Delete in its Item form. The confirmation says that its photos, audio clips, links and unsaved
  changes are deleted too and that this cannot be undone, with the number of photos and of clips when there are any.
  After the delete the form closes and the list shows the change.
- **Several items:** a long press on an item in the Items list starts **selection mode**: each item shows a check box,
  taps add or remove items, and instead of Filter and Add new the list shows the number of selected items, Cancel,
  *Select all* and Delete. *Select all* selects every item the list shows after search and filters, on all pages (read
  from the store page by page). Delete asks with the same warning for the selected items, then deletes them and ends
  selection mode. Back and Cancel end selection mode without deleting. A selection of up to 1,000 items survives
  process death.
