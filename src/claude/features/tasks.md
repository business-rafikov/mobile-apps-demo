# Tasks

The Tasks section: a simple tracker for work and problems, with links to contacts and items. The tables and their rules
are in `data/common-db.md` (*`tasks`*, *`task_contacts`*, *`task_items`*); the section's place and the common list
controls in `main/ui.md`. Built in phase F of build sequence step 8 (`dev/build-sequence.md`). Code: `:feature:tasks`,
its form on `:core:forms` (`decisions/0005-shared-record-form-module.md`).

## Task list
- **Order (decided 2026-12-23):** the earliest deadline first, then the tasks without a deadline, newest first.
- Each task shows its description, then only what applies: *Done*, *Issue*, a severity above Standard, its deadline as
  date and time in the user's format, and its assignee.
- **Filter:** the text matches the description, the details and the assignee's name like every search. *Show done tasks*
  is a chip that is always visible while there are tasks; it is off by default, so done tasks are hidden (decided
  2026-12-23). Both are kept like every list filter.
- **States** as in the contact list (`features/contacts.md`); when the filter or the hidden done tasks leave
  nothing, a message, with Clear while a filter text is set. Tasks are read whole, like contacts.
- Tapping a task opens its form; there is no selection of several tasks.

## Task form
- **Fields**, as generated form fields: description (required), details, type and severity (preselected with their
  defaults), deadline (date and time) and cost in the app currency.
- **Done** is a check box at the top of an existing task's form, saved with Save like every other field; a new task has
  none.
- **Assignee:** one contact or none, chosen in the searchable contact list, with Clear.
- **Related contacts** and **related items**, each labelled with its section's displayed name, are lists with check boxes.
  Items are searched by the domain's search fields and load page by page; an item is named by the domain's headline
  field. A domain without search fields shows the list without the search field.
- **Photos and audio clips** as in the Item form, within the limits for tasks (`features/capture.md`).
- **Drafts, Save, Back and Home** behave as in the Item form (`features/capture.md`, *Drafts*, *Item form*); the draft
  also keeps the assignee and the related contacts and items. Contacts and items deleted meanwhile are left out on Save.
- **Delete** (existing tasks): a confirmation with the numbers of photos and clips that go too; linked contacts and items
  stay.
