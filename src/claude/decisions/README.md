# Architectural decision records (ADRs)

Short records of significant decisions, so future sessions (human or Claude Code) understand *why* things are
the way they are. Read the relevant ADR before changing a decided approach. To reverse a decision, write a new ADR
that supersedes the old one; never rewrite history.

- **Common decisions** (master-owned): `decisions/NNNN-short-title.md`
- **Domain decisions** (domain-owned): `decisions/domain/NNNN-short-title.md`

Number sequentially within each folder. Write one when: choosing a storage or format approach, changing the branch
model, or making a trade-off that someone would otherwise question later. The decision's result also goes into the
document of its area in the same task.

**Not in ADRs:** user approvals (dependencies, licence and gate exceptions, permissions, tools) go **only** into
`main/approvals.md`, and rejected options **only** into `main/rejections.md` (CLAUDE.md §5). An ADR may refer to
those entries but never repeats them.

**Numbering restart (2026-10-05):** the ADRs 0001–0029 written before 2026-10-05 were merged into the documentation
(their rules into the area documents, approvals into `main/approvals.md`, rejected alternatives into
`main/rejections.md`) and deleted; they remain in the git history before that change. Numbering restarted at 0001.
An "ADR NNNN" in an older commit or message means the old record, not a new one with the same number.

## Template

```markdown
# NNNN. <Decision title>

- Status: Proposed | Accepted | Superseded by NNNN
- Date: YYYY-MM-DD

## Context
What problem or force requires a decision? Constraints (privacy, branch model, Android versions, licences…).

## Decision
What we decided, stated plainly.

## Alternatives considered
Names of the rejected options only, each referring to its entry in `main/rejections.md` (the reasons live there).

## Consequences
What becomes easier or harder; follow-up work; rules added to `claude/main/*` and `claude/features/*`.
```

## Index
| # | Title | Status |
|---|---|---|
| 0001 | [Attachments of a new record are stored before the record](0001-attachments-before-the-record.md) | Accepted |
| 0002 | [Photo, audio and code handling in a shared module](0002-shared-media-module.md) | Accepted |
| 0003 | [Derived sort and search columns in the domain database](0003-derived-sort-and-search-columns.md) | Accepted |
| 0004 | [Branch names and task branches in cloud sessions](0004-branch-names-and-cloud-task-branches.md) | Accepted |
| 0005 | [One shared form module for the records of the common sections](0005-shared-record-form-module.md) | Accepted |
| 0006 | [Filtering items by related records](0006-filtering-by-related-records.md) | Accepted |
| 0007 | [Domain sections and settings](0007-domain-sections-and-settings.md) | Accepted |
| 0008 | [Shared test support in a module of its own](0008-shared-test-support-module.md) | Accepted |
| 0009 | [A generator module for the baseline profiles](0009-baseline-profile-generator.md) | Accepted |
| 0010 | [A second copy of the storage encryption state](0010-copy-of-the-storage-state.md) | Accepted |
