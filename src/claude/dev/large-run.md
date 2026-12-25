# Large runs (MUST)

A large run is a long portion of work that Claude Code plans with the user at the start and then carries out
unattended, for example overnight. All questions are asked before the work starts, so the run is not interrupted.
The rules are the same in local and cloud sessions (`dev/git.md`, *Sessions*), except for commits (*Running*).
Decided by the user on 2026-12-23.

## Starting a run
- A run starts when the user writes "Continue build sequence" without naming a step, "large run" or "night session",
  or gives a task and says it is to run unattended.
- Starting a run starts only its planning. Nothing is implemented before the user approves the plan.

## Planning (the user is present)
1. **State:** read the current state: `dev/build-sequence.md` (step status and carry-over items) when the run
   continues the build sequence, and `git status`.
2. **Scope:** propose what fits into one 5-hour usage window: the steps and their numbered substeps in order, each
   with a short goal, the optional substeps done only if time allows, and what remains for a later run. The scope is
   always called an estimate: Claude Code cannot see the user's usage. When the user says that part of the window is
   already used, the scope is reduced accordingly.
3. **Questions, all at once:** ask in one batch everything the run will need: unclear requirements, the plans that
   CLAUDE.md §5 requires, new dependencies, permissions or tools, and every expected
   conflict with a MUST or NEVER rule. Instrumented tests are not asked about (`dev/testing.md`); they run only when
   the user includes them in the request.
4. **Approval:** ask the user to approve the whole list.

## The approval
The approved list is the direct command for every step and phase of the build sequence it names
(`dev/build-sequence.md`, *Rules*) and the approval of every plan and every answer in it. It covers nothing else.

## Running (unattended)
- **Substeps end consistent:** after each substep the quick check (CLAUDE.md §4) passes, the documentation and
  translations are updated, and the step status in `dev/build-sequence.md` is recorded. A run cut off by the usage
  limit then leaves finished work and a status the next run can start from.
- **Commits:** in a local session nothing is committed (`dev/git.md`, *Staging and commits*); all substeps stay in the
  working tree. In a cloud session each finished substep may be committed and pushed to the run's task branch
  (`dev/git.md`, *Cloud sessions*).
- **Unexpected questions:** the run does not stop and does not guess. The affected substep is skipped and recorded
  with its question, and the run continues with the substeps that do not depend on it. It stops early only when no
  substep can continue. Questions on legal, privacy, calculation or data-deletion behaviour are never guessed
  (CLAUDE.md §5).
- **Never in a run:** anything that needs an approval not given in the planning: new dependencies, permissions, gate
  exceptions, release builds, instrumented tests the user did not request, or a database version change.

## End of the run
- The run ends when the approved scope is done. Claude Code never starts the next step, substep or any other work
  on its own.
- **Report:** what was done, what was skipped and why, the questions collected during the run, what the user must do
  manually, the changed files, and a suggested commit message per substep (local session) or the pull request (cloud
  session, `dev/git.md`, *Cloud sessions*).
