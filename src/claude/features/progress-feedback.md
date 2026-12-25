# Progress and busy indicators

How the app shows that it is working, and how it keeps the user from starting an action twice. Applies to every
screen, common and domain-generated alike. Requirement added 2026-10-06.

## Duration classes (MUST)
Every user-started action falls into one of three classes. The thresholds follow the usual response-time limits
(about 0.1 s feels instant, about 1 s keeps the flow, beyond a few seconds the user needs to see how far it is) and
the delay and minimum display time that Android's own content-loading indicator uses.

| Class | Typical duration | Feedback |
|---|---|---|
| **Instant** | under ~100 ms | None besides the normal touch ripple. The double-activation guard still applies |
| **Moderate** | ~100 ms to a few seconds, or unknown | Busy indicator (*Busy indicator*) |
| **Long** | can exceed ~2 s, growing with the amount of data | Progress bar (*Progress bar*) |

- An action is classified by its **worst realistic case** at the design limits (`main/robustness.md`, *Performance*),
  not by its speed on a test device with little data. When in doubt, treat it as moderate.
- Anything that does I/O, crypto, image or audio work, a database write, or waits for another app or a system
  service is never treated as instant without a measurement at those limits.

## Double-activation guard (MUST, every action)
- The moment an action starts, its triggering control is disabled, **immediately**, without the delay of the busy
  indicator. It is enabled again only when the action has finished, failed or been cancelled.
- Controls whose action would conflict with the running one are disabled too: for example Save, Delete and the
  inputs of a form while it is being saved, or every action on a record while it is being deleted. Controls that
  do not conflict (navigation away, scrolling, reading) stay usable unless the action requires the user to stay
  (*Blocking operations*).
- The busy state lives in the screen's ViewModel, not in the composable, so it survives rotation and recreation, and
  a second activation that slips through (two quick taps in the same frame) is ignored there: at most one run of an
  action at a time per screen.
- Actions that open a screen, a dialog, a picker or another app react to the first tap only; a second tap before the
  target appears does nothing (no duplicate screens or system dialogs).
- A disabled control keeps its size and position, so the layout does not jump.

## Busy indicator (moderate actions)
- **Delay:** the indicator appears only if the action is still running after **300 ms**. Faster actions show nothing
  besides the disabled control, so the screen does not flicker.
- **Minimum display time:** once shown, the indicator stays for at least **500 ms**, even if the action ends sooner.
- **Look:** the Material 3 circular indeterminate indicator, in the theme colours.
  - Action started from a button: the indicator replaces the button's label inside the button, which keeps its width.
  - Content being loaded (opening a screen, the first page of a list, a search): the indicator is centred in the
    content area as the screen's loading state (`main/architecture.md`, *Coding conventions*). Further pages of a list
    show a small indicator as the last list item.
- If a moderate action unexpectedly runs longer than ~10 s, a short localized line under the indicator says that it
  is still working. No cancel button is added; actions that may take that long belong to the long class.
- Examples: saving a record with photos or audio clips, processing a captured or picked photo, re-encoding an audio
  clip, reading a code from a picked image, deleting several records, counting the records affected by a shorter
  retention period, preparing a single file for sharing, building the diagnostics preview, opening a record with many
  photos.

## Progress bar (long operations)
- **Always shown for:** export, backup creation, restore, and the storage-encryption migration in both directions
  (`features/export.md`, `data/data-lifecycle.md`, `features/storage-encryption.md`). Also for any other operation
  that meets the long class.
- **Retention cleanup:** a long operation for *Mutual exclusion* below, but without a bar: its dialog shows the
  indicator of a moderate action, and a cleanup that the app starts itself shows nothing.
- Where they run: `main/robustness.md`, *Performance*. The screen only shows the progress the operation publishes, so
  it is there again when the user comes back to the screen.
- **Look:** the Material 3 linear determinate indicator, with:
  - a localized **phase label** (e.g., preparing, writing records, adding photos, verifying, finishing)
  - the **percentage**, formatted per locale (`main/localization.md`)
  - where meaningful, the **count** of items done out of the total (records, photos, audio clips), with locale number
    formatting and plurals
- **Indeterminate start:** while the total is still being counted, the bar is indeterminate with the phase label;
  it switches to determinate as soon as the total is known.
- **Calculation:** progress is measured in units of work weighted by their cost (records by count, photos and audio
  clips by bytes), so a few large files do not make the bar stall. Steps that cannot be measured (verification, the
  final file swap, closing the archive) get a fixed share at the end. The bar **never moves backwards** and reaches
  100 % only when the operation has succeeded.
- **Update rate:** operations publish progress at most about four times per second and only when the shown value
  changes, so publishing never slows the operation down or causes jank.
- **No remaining-time estimate:** it is unreliable with mixed records and media, so it is not shown.
- **Privacy:** progress texts contain only phase names, numbers and percentages; **never** file names, record
  content, recipients or passwords (`main/privacy-legal.md`).
- **Result:** success ends with a localized result message (and for restore, the result summary of
  `data/data-lifecycle.md`). Failure shows the error message and cleanup rules of `main/robustness.md`, *Low storage &
  I/O errors*.

## Cancelling long operations
| Operation | Cancel | After cancelling |
|---|---|---|
| Export | Always, until the file is handed over or saved | Partial output deleted; nothing logged (`features/export.md`, *Export log*) |
| Backup creation | Always, until the archive is complete | Partial archive deleted |
| Restore | Until the import starts writing | Existing data unchanged; once writing has started the cancel button is replaced by a "finishing" note, because the import is atomic (`data/data-lifecycle.md`) |
| Storage-encryption migration | Until the file swap starts | Rolled back with the persisted migration state (`features/storage-encryption.md`); from the swap on, the cancel button is replaced by a "finishing, do not close the app" note |

- Cancelling asks for a localized confirmation, because a stray tap would throw away minutes of work.
- While the cancellation is being cleaned up, the bar becomes indeterminate with a "cancelling" label, and the
  controls stay disabled until the cleanup is done.

## Blocking operations
- **Restore** and the **storage-encryption migration** change or replace the stored data, so while they run the app
  shows only their progress screen: the rest of the app cannot be used, and system Back does not leave the screen.
  The screen stays on (keep-screen-on window flag) while the progress screen is visible. After process death the app
  opens on the migration's screen again until it has finished, resumed or been rolled back; a restore starts over
  (`data/data-lifecycle.md`).
- **Export** and **backup** are not blocking: the user may leave the screen and keep using the app; the operation
  continues, and its screen shows the current progress on return.
- **Mutual exclusion:** only one long operation runs at a time. While one runs, the start controls of the others
  are disabled with a short localized hint that another one is running; starting the same operation again is not
  possible. "Delete all data" is not offered while any long operation runs.
- **Outside the app:** progress is shown only inside the app; there are no progress notifications
  (`main/rejections.md`).

## Accessibility
- Indicators carry progress semantics: the progress bar exposes its value, and the busy indicator a localized
  description of what is running.
- TalkBack announces the start, each phase change, completion, failure and cancellation; not every percentage step.
- With system animations turned off, indicators remain visible (a static indicator plus the phase label or busy
  text), never just disappear. The bar of a coordinate measurement then advances once per second.
- Indicators and their texts work in RTL (the linear bar fills from the start edge), in pseudolocales and at the
  largest font scale (`main/localization.md`).

## Implementation
- Shared composables for the busy button, the loading state and the progress panel live in `:core:ui`; screens use
  only these, never their own indicator variants.
- The published progress is a domain-neutral model in `:core:model`: phase, units done, units total
  (unknown while counting) and whether cancelling is still possible. Each operation defines its phases.
- Generic texts (busy text, "still working", cancelling, the cancel confirmation, percentage and count formats) are
  in `strings_common.xml`; phase labels are in the topic file of their feature (`main/localization.md`, §4.2).
- Tests: `dev/testing.md`.
