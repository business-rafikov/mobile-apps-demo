# 0004. Branch names and task branches in cloud sessions

- Status: Accepted
- Date: 2026-12-23

## Context
Development continues both locally and in Claude Code's cloud sessions, and the repository moves to a private GitHub
repository. A cloud session needs its own branch for its work, because it cannot hand uncommitted changes to the user
the way a local session does. Domain branches had only an example name (`domain/<id>`).

## Decision
- Every branch name starts with its base: `master`, the domain branches `domain-<domainId>`, and task branches
  `<base>-<yyyymmdd>-<task>` (`main/branches.md`, *Branch names*).
- In a cloud session Claude Code creates one task branch per task from its base branch, commits and pushes only that
  branch, and opens a pull request into the base branch. The user reviews and merges; Claude Code never merges
  (`dev/git.md`, *Cloud sessions*).
- On the user's direct instruction, a task branch may be created from another task branch; it is named like any
  task branch of its root branch, and its pull request goes into that task branch.
- Local sessions keep working in the checked-out branch without commits.

## Alternatives considered
- Slash branch names, a free domain part, Claude Code merging its own branches: `main/rejections.md`, *Branches,
  configuration and terminology*.

## Consequences
- Every change made in the cloud reaches `master` or a domain branch only through a reviewed pull request.
- The base and date of a task branch can be read from its name.
- Cloud sessions build and check like a local checkout, with a fallback without a build
  (`dev/local-environment.md`, *Cloud sessions*); the setup script is still to be written.
