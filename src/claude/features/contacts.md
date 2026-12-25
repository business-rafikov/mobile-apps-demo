# Contacts and groups

The Contacts and Groups sections and an item's related contacts. The tables, their rules (messenger formats, the
delete warnings, the fixed group types and the default groups) and copying from the phone's contacts are in
`data/common-db.md` (*`contacts`*, *Copy from phone contacts*, *`groups`*, *`contact_groups`*, *`item_contacts`*).
Where both sections sit and which controls their lists share: `main/ui.md`. Built in phase F of build sequence step 8
(`dev/build-sequence.md`). Code: `:feature:contacts`; the item control in `:feature:capture`.

## Contact list
- Below the common list controls (`main/ui.md`, *Section lists*), the contacts sorted by name with the formatting
  locale's collator. Each shows its name, its phone number in international format (kept left-to-right in
  right-to-left layouts, `main/localization.md` §6) and the names of its groups.
- **Filter:** matches the name like every search and the phone number by the phone rules of the selection lists
  (`features/capture.md`, *Selecting related records*), with the formatting locale's country as the default region.
  The filter text survives rotation and process death.
- **States:** loading; an empty state saying that added contacts appear here; when the filter leaves nothing, a message
  with Clear. Contacts are read whole, like the categories (`features/categories.md`, *Category list*).

## Contact form
- **Fields:** the name (required), the phone number with the phone input control, and the messengers, all as generated
  form fields with the validation and normalization of their field types (`main/field-types.md`). Only filled
  messengers are shown; *Add messenger* opens a menu of the other services, and an added one stays visible while empty
  (decided 2026-10-21). Service names are brand names, shown as plain text and never translated
  (`main/architecture.md`, *Third-party names and logos*).
- **Groups:** the contact's groups by name and *Choose groups*, a searchable list with check boxes; memberships are
  changed only here (decided 2026-10-21).
- **Choose from phone contacts** (new contacts only) opens the system picker for a phone-number entry. The picked name
  and number fill the form, and the entry's lookup key is kept for the link. A phone contact copied before opens the
  question whether to open that contact instead; opening it replaces the new form with the existing contact's form,
  which offers to take over the picked name and number, each by its own button, or neither. A copied contact shows
  *Copied from a phone contact* with *Remove link*. Rules of the copy: `data/common-db.md`, *Copy from phone contacts*.
  When no picker exists or the entry cannot be read, a short message says so.
- **Opened from a selection list** (`features/capture.md`, *Selecting related records*): Save returns the new contact
  to the form that asked. A phone contact copied before can then also be chosen as it is with *Choose this contact*.
- **Drafts** work as in the Item form (`features/capture.md`, *Drafts*): autosave after a quiet second, the newest draft
  of an earlier new contact or the contact's own draft offered for resuming. The draft also keeps the chosen groups,
  the added messengers and the phone contact's key.
- **Save** stores the contact with its groups and returns to the list; saved phone numbers, a messenger's too, update
  the recent countries as in the New item form (`features/capture.md`, *Item form*). A failure, the busy state and
  Back and Home with unsaved changes behave as in the category form (`features/categories.md`, *Category form*).
- **Delete** (existing contacts): a confirmation that its memberships and links go, that tasks and records stay and that
  tasks assigned to it lose their assignee, with the numbers of assigned tasks, related tasks and linked records when there are any.

## Groups
- **List:** Filter (name), Export and Add new, then the groups sorted by name, each with its type's label and number
  of members.
- **Form:** the name (required), the type chosen from the fixed list (a new group starts with Others) and the number of
  members, read only; Save; Delete (existing groups) with the number of members when there are any. No draft, like the
  category form.
- **Default groups** are created with `common.db`, named in the app language (the per-app language when one is chosen,
  otherwise the system language) at that moment.

## Item contacts
- The Item form (`features/capture.md`, *Item form*) has a related-contacts control below the categories, labelled with
  the Contacts section's displayed name: the related contacts by name (or *No contacts*) and *Choose contacts*, a
  searchable list (name and phone rules) with check boxes. It behaves like the categories control
  (`features/categories.md`, *Item categories*) and writes `item_contacts` with Save.
