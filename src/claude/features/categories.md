# Categories

The Categories section and the categories of an item: a two-level tree that the user builds and assigns to items. The
table, the two-level rule and the delete rule are in `data/common-db.md` (*`categories`*, *`item_categories`*); the
section's place on the main page and the common list controls are in `main/ui.md`. Built in build sequence step 8,
phase F (`dev/build-sequence.md`). Code: `:feature:categories`; the item control in `:feature:capture`.

## Category list
- Opened by Categories on the main page: Filter, Export and Add new at the top,
  then the tree: each top-level category, followed by its sub-categories, indented. Both levels are sorted by name with
  the formatting locale's collator (`main/localization.md` §5). Top-level names are emphasised.
- **Name filter:** Filter shows a search field (it stays visible while it has text). Matching follows
  `main/localization.md` §5, *Search*, with "Diacritic-insensitive search" (`features/settings.md`). A matching
  sub-category is shown with its parent, and a matching top-level category with all its sub-categories, so every match
  keeps its place in the tree. The filter text survives rotation and process death.
- **States:** the loading state while the categories are read; an empty state saying that added categories appear
  here and can have sub-categories; when the filter leaves nothing, a message with Clear.
- Categories are a small tree the user maintains by hand, so the list reads them whole instead of page by page; record
  lists keep paging (`main/robustness.md`, *Performance*).
- Tapping a category opens its form; Add new opens an empty form.

## Category form
- **Fields:** the name (required, at most the column's length, stored trimmed and in NFC; errors after the field was
  left or on Save) and the parent: *None (top level)* or one of the top-level categories other than itself, chosen in
  the searchable selection list (`features/capture.md`, *Selecting related records*).
- **Two levels:** a category that has sub-categories cannot get a parent: its parent control is disabled with a note
  saying why. The service rejects anything else (`data/common-db.md`).
- **Title:** *New category* for a new one; the saved name for an existing one.
- **Save** stores the category and returns to the list; a failure and the busy state behave as in the Item form
  (`features/capture.md`, *Item form*).
- **No draft:** the form has two short fields, so its entries are kept only for rotation and process death; Back and
  Home with unsaved changes ask before discarding them (decided 2026-10-21).
- **Delete** (existing categories): a confirmation that its sub-categories are deleted too and that the records stay
  and only lose these categories, with the numbers of sub-categories and linked records when there are any
  (`data/common-db.md`, *`categories`*, *Delete*); then the form closes. A category that no longer exists shows a
  message instead of the form.

## Item categories
- The Item form (`features/capture.md`, *Item form*) has a categories control below the domain's fields, labelled with
  the Categories section's displayed name: the chosen categories by name (or *No categories*) and *Choose categories*,
  which opens a searchable list with a check box per category and Done. Sub-categories appear as "parent / name", in
  tree order. Any category can be chosen, at either level.
- The choice is part of the form: it marks the form as changed, is kept in the item's draft and in the saved state,
  and is written with Save (replacing the item's links in `item_categories`). Categories deleted meanwhile are left out.
