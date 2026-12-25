# Git rules (MUST)

How Claude Code uses git in this repository. In a **local session** the user does all staging, committing and pushing;
Claude Code only reads the repository, deletes files the documented way, and suggests commit messages. In a **cloud
session** Claude Code also commits its work to its own task branch and opens a pull request, which the user reviews and
merges (*Cloud sessions*).
- **Single source of truth:** this file holds **all** git rules. CLAUDE.md does not repeat them; it only lists this
  file in its documentation index. New or changed git rules go here only.
- **Read this file before running any git command** other than the read-only ones (*Allowed commands*).

## Sessions
- **Cloud session:** Claude Code on the web, recognised by the environment variable `CLAUDE_CODE_REMOTE` being
  `true`. *Cloud sessions* applies.
- **Local session:** every other session (the user's computer). All other sections of this file apply unchanged;
  *Cloud sessions* lists the only exceptions for the cloud.

## Branches
- Branch model, branch names and ownership: `main/branches.md`.
- **Local session:** work only in the **currently checked-out branch**.
- **Cloud session:** work only in the task branch of the task (*Cloud sessions*).
- **NEVER** merge, rebase or reset branches, delete or rename them, or switch to or create any branch other than the
  task branch of a cloud session; never use `git stash`, `git worktree`, `git pull` or `git checkout -- <file>`, nor
  `git fetch` outside *Cloud sessions*.
- **Before implementing a change, check the branch** (`git branch --show-current`; in a cloud session, the base
  branch of the task):
  - common functionality (anything outside the domain-owned paths in `main/branches.md`) while on a domain branch →
    tell the user before proceeding;
  - domain-specific work while on `master` → likewise tell the user before proceeding;
  - the user decides where it belongs.

## Allowed commands
- Read-only: `git status`, `git diff`, `git log`, `git show`, `git blame`, `git branch --show-current`, `git grep`,
  `git ls-files`, `git check-ignore`.
- `git rm` for deleting tracked files (*Deleting files*).
- `git config core.hooksPath src/tools/git-hooks`, under the conditions in *Pre-commit hook*; `git config
  --get core.hooksPath` is read-only and part of the session check.
- In a cloud session only: the commands listed in *Cloud sessions*.
- Any other git command only when the user explicitly asks for that command.

## Staging and commits
- **NEVER** stage (`git add`, `git mv`), commit, amend, tag or push. The user does all of this manually.
- The only exceptions are the deletion staged by `git rm` (*Deleting files*) and the commits and pushes of a task
  branch in a cloud session (*Cloud sessions*).
- To rename or move a tracked file: create the new file, then `git rm` the old path (never `git mv`, which stages).

## Deleting files
- **Tracked** files: `git rm <path>` (`git rm -r <dir>` for directories), so the deletion is staged together with
  the removal. Never delete tracked files with plain `rm`.
- **Untracked** files (never committed, `git status` shows `??`): plain `rm`.
- **`git rm --cached`** (untracks a file but keeps it on disk): never on Claude Code's own initiative. Propose it and
  ask the user; run it only when the user explicitly instructs it for that file.
- A file with uncommitted changes refuses `git rm`; verify that the content is preserved where it should be (e.g.,
  copied to its new path) before `git rm -f`.

## Cloud sessions (MUST)
Approved by the user on 2026-12-23 (`main/approvals.md`).
1. **Base branch:** the `master` or domain branch the user names for the task; if none is named, the branch checked
   out when the session started, if it is `master` or a domain branch. If the checked-out branch is already a task
   branch, the work continues on it (for example after review comments). If the base branch is unclear, ask.
   - **Task branch as the base:** only when the user directly says, for this task, that the new task branch is
     created from a named task branch (for example because its pull request is not reviewed yet). Never on Claude
     Code's own initiative, and never because a task branch happens to be checked out.
2. **Create the task branch** at the start of the task, before the first change: bring the base branch up to date
   (`git fetch origin <base>`), then `git switch -c <task branch> origin/<base>`, named by `main/branches.md`,
   *Branch names*. One task, one task branch; a large run (`dev/large-run.md`) is one task.
3. **Commit** only on the task branch: `git add <paths>` with explicit paths of the task's own changes (never `-A`,
   never local or untracked files such as `domain.defaults.properties`, `local.properties` or `keystore.properties`),
   then `git commit` with a message following *Commit messages*; in a large run, one commit per finished substep is
   allowed. New commits only: never amend, squash, tag or rewrite history. `git mv` stays forbidden (*Staging and
   commits*).
4. **Push** only the task branch: `git push -u origin <task branch>`. Never force-push, and never push to `master`,
   a domain branch or another task branch.
5. **Pull request** at the end of the task: open it from the task branch into its base branch (for a task branch
   created from a task branch, that task branch, never `master` or a domain branch), and leave it for the
   user's review. Title: the commit summary line of the task. Description: the end-of-task summary (CLAUDE.md §5),
   including the checks that ran and their results, the checks that could not run, and everything the user must do
   manually. Review comments are handled with new commits on the same task branch.
6. **NEVER** merge, approve, close or enable auto-merge on a pull request, merge any branch, or delete a branch. The
   user merges.

Setup, checks and the fallback without a build in a cloud session: `dev/local-environment.md`, *Cloud sessions*.

## Pre-commit hook (MUST be enabled)
- `tools/git-hooks/pre-commit` runs the fast checks before every commit: `ktlintCheck`, `checkTerms`,
  `checkStringResources`, `checkDecimalSafety` and `checkSourceCompliance` (about 20 s). It does not replace the quick
  check (CLAUDE.md §4).
- It checks the **whole working tree**, not only the staged changes, so a commit can also fail because of an unrelated
  uncommitted or untracked file; the message names the file.
- It is enabled per checkout with `git config core.hooksPath src/tools/git-hooks` (run from the repository root; it
  changes `.git/config`). This is the **only** git configuration Claude Code may change.
- The session check (`dev/local-environment.md`, *Session check*) checks it at the start of every session.
- **In a local session** Claude Code changes it only with the user's agreement: it proposes enabling the hook again when
  it is not set and runs the command on the user's yes. Enabled on 2026-10-05 at the user's request.
- **In a cloud session** Claude Code enables the hook itself whenever it is not set, at the latest before its first
  commit, and never asks about it (approved by the user on 2026-12-23, `main/approvals.md`). Without the Android SDK the
  hook cannot run and stays off (`dev/local-environment.md`, *Cloud sessions*).
- In a local session Claude Code never commits, so the hook only runs on the user's own commits. The user can skip
  it for one commit with `git commit --no-verify`; Claude Code never suggests that.

## Sharing the repository (MUST)
- Commits up to `0e79538` contain the publisher's real details (`dev/local-environment.md`, *Notes*). The repository is
  **never shared outside the publisher** (no public hosting, no access for external contributors or agencies, no
  copies sent out) until the user has decided whether to rewrite that history.
- **Only exception (2026-12-23, `main/approvals.md`):** a **private** GitHub repository owned by the publisher, with
  access only for the publisher and for Claude Code's cloud sessions. It is never made public and gets no other
  collaborators while this rule stands.
- Claude Code pushes only task branches of cloud sessions (*Cloud sessions*) and reminds the user of this rule when a
  task involves sharing or publishing the code.

## External contributions
- Code, resources or documentation from people outside the publisher (freelancers, agencies, open-source
  contributors) are merged only after the user has a written assignment of rights or a signed contributor licence
  agreement (CLA) for them. The user keeps these records; Claude Code asks the user before working with such
  contributions and never merges them itself (*Branches*).
- They follow the same code-provenance rules as all project code (`main/architecture.md`, *Code provenance*).

## Commit messages (suggested at the end of every task)
- At the end of every task, list the changed files and suggest a commit message: imperative mood, summary line of at
  most 72 characters, optional body.
- The summary line starts with exactly one of these prefixes, without a scope:

  | Prefix | Use for |
  |---|---|
  | `feat:` | New or changed functionality (including its tests and docs) |
  | `fix:` | Bug fixes |
  | `refactor:` | Code restructuring without a change in behaviour: renames, moves, package or module reorganization |
  | `docs:` | Documentation only |
  | `config:` | Build, tooling, configuration and repository setup |

  Use no other prefixes and no scopes (e.g. `docs: describe database ownership`, not `docs(data): …`).
- When a task mixes kinds, use the prefix of its main purpose.
- End the message with the attribution line the session provides, when there is one.
- In a cloud session the same message is used for Claude Code's own commits (*Cloud sessions*).
