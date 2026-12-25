# 0005. One shared form module for the records of the common sections

- Status: Accepted
- Date: 2026-12-23

## Context
Tasks and locations need the same form as an item: generated fields, photos and clips staged until Save, drafts with
resuming, related records and Delete. These parts lived in `:feature:capture`, where another feature cannot use them
(`main/architecture.md`, *Navigation*).

## Decision
A common module `:core:forms` holds them: the staged attachments, drafts, related-record controls and the return of a
contact created on the way, which the Item form and the contact form use too, and a complete record form (state and
screen) that a section fills with its fields, its store and its own controls. Tasks are its first section. The
Item form keeps its own state holder, because it also handles codes and the domain's record store.

## Alternatives considered
- Copying the form into each feature, or one form for items as well: `main/rejections.md`, *Capture and field types*.

## Consequences
- A new section with photos and clips needs only its fields, store and list; behaviour stays the same everywhere.
- `:core:forms` depends on `:core:data`, `:core:media` and `:core:ui`; module layout: `main/architecture.md`.
