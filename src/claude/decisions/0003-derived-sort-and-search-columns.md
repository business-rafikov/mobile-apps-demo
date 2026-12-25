# 0003. Derived sort and search columns in the domain database

- Status: Accepted
- Date: 2026-10-07

## Context
The record list must page through 100,000 and more records with keyset paging (`main/robustness.md`), sort text in
the formatting locale's collator and search with case and optional diacritic folding (`main/localization.md` §5).
SQLite can neither collate with ICU nor fold Unicode case and diacritics, and paging requires the order and the
match to be computed in the query.

## Decision
The domain stores derived columns next to the values they come from, filled by its record store on every save and
restore: an ICU collation key per sorted text field with the locale it was made for, and per search field a
case-folded and a case- and diacritic-folded copy. A title-sorted query first rebuilds keys made for another locale,
page by page. The search compares the folded query with the folded columns anywhere in the text. The derived columns
are never in the backup dump; a restore recomputes them. The folding is the common `SearchFolding` of `:core:model`.

## Alternatives considered
- Matching in Kotlin while paging through all records: `main/rejections.md`, *Data and storage*.

## Consequences
- Fast sorted and searched pages without loading all records; collation and folding stay exact across languages.
- More storage (the folded copies), and a one-time key rebuild after a change of the language or region.
- The record search folds case with the root locale's rules, not the formatting locale's (`main/localization.md`
  §5).
- Columns and indexes: `domain/domain-db.md`, *Derived columns*; behaviour: `features/records.md`.
