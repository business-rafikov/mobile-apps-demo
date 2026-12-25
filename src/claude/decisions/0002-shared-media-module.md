# 0002. Photo, audio and code handling in a shared module

- Status: Accepted
- Date: 2026-10-07

## Context
The photo and audio pipelines, recording, playback, thumbnails, code reading and the photo and audio form sections
were built inside `:feature:capture` (build sequence step 7). The record detail and edit screens of `:feature:records`
(step 8), and later the task screens, need the same pieces, and features never depend on each other
(`main/architecture.md`, *Navigation*).

## Decision
A common module `:core:media` holds them: the processing pipelines, recorder and player, the attachments of a record
over the photo and audio services, picture input and code decoding, the one-at-a-time media job runner and the photo
and audio sections. Every feature that adds or shows photos and clips depends on it; `:feature:capture` keeps only
the Capture tab.

## Alternatives considered
- Editing in `:feature:capture` with the read-only pieces in `:core:ui`: `main/rejections.md`, *Capture and field
  types*.

## Consequences
- One implementation of the media rules (`features/capture.md`) for every screen; `:core:media` depends on
  `:core:data`, `:core:ui` and ZXing.
- Module layout: `main/architecture.md`, *Module layout*; tests: `dev/testing.md`.
