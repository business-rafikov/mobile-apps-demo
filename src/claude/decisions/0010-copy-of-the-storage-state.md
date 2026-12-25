# 0010. A second copy of the storage encryption state

- Status: Accepted
- Date: 2026-12-25

## Context
One small file says whether the stored data is encrypted, how far a change of the encryption is and whether "Delete all
data" is unfinished. When it was damaged, the app stayed closed at every start. Its defaults cannot replace it: "not
encrypted" would make encrypted databases unusable, and an unfinished deletion would be forgotten.

## Decision
The same content is kept in a second file, written before the first. A damaged first file is replaced by it, and only
without a usable copy do the database files themselves decide. Details: `features/storage-encryption.md`,
*Implementation (`:core:data`)*.

## Alternatives considered
None was proposed to the user. Looking only at the database files would lose an unfinished deletion or migration.

## Consequences
- Every change of this state writes two files; it changes rarely.
- New values of this state are covered by the copy without further work.
