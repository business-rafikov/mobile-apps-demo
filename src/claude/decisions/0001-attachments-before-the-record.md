# 0001. Attachments of a new record are stored before the record

- Status: Accepted
- Date: 2026-10-07

## Context
Photos and audio clips belong to a record by its ID (`data/common-db.md`), across two databases without a foreign key
(`main/branches.md`, *Databases across branches*). While a new record is being entered on the Capture tab, the user
adds photos and clips long before Save, and the entries survive process death as a draft. The orphan sweep removes
attachments of item IDs the domain does not report, which would include a record that is not saved yet.

## Decision
Photos and clips of a new record are processed and stored by the photo and audio services right away, under the ID
the record will get. The draft of the new record is written before the first attachment. The orphan sweep keeps the
attachments of every ID that has a draft of a new row; once that draft is gone without the record being saved, the
sweep removes them. Discarding the entries deletes the draft first and the attachments second, so a crash in between
leaves only attachments the sweep removes.

## Alternatives considered
- A separate staging folder for unsaved attachments: `main/rejections.md`, *Capture and field types*.

## Consequences
- Attachments of unsaved records are ordinary photo and audio files: encrypted, migrated, counted against the limits
  and cleaned up like all others; no second storage area.
- A draft that is never resumed or discarded keeps its attachments until the user discards it (the Item form
  offers it on every visit).
- Rules: `main/branches.md` (*Saving items*), `data/common-db.md` (`photos`, *Services*), `features/capture.md`
  (*Item form*).
