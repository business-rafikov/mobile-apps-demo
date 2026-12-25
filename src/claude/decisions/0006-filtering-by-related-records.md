# 0006. Filtering items by related records

- Status: Accepted
- Date: 2026-12-23

## Context
The Items list must be narrowed by contacts, categories, tasks and locations. Those links live in `common.db`, the items
in `domain.db`, which belongs to the domain; the two databases cannot be joined, and each domain writes its own list
query (`main/branches.md`, *Databases across branches*). The list pages through large data sets, so it cannot be
narrowed after loading.

## Decision
Common code finds the IDs of the matching items in `common.db` and passes them to the record store as one more part of
the list query. Every domain's store must honour that restriction together with its own search, filters, orders and
paging, for any number of IDs. The master store hands the IDs over in one binary argument, because SQLite limits the
number of bound parameters.

## Alternatives considered
See `main/rejections.md`, *Data and storage*: attaching one database to the other; dropping records after a page was loaded.

## Consequences
- Domains get the filter form without code of their own beyond the restriction in their list query.
- The set of IDs is held in memory while a filter is active and is read again after each change of a link.
- Rules: `features/records.md`, *Filter form*; `domain/main.md`, *Record store*.
