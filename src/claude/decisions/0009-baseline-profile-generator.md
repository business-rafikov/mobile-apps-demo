# 0009. A generator module for the baseline profiles

- Status: Accepted
- Date: 2026-12-25

## Context
The specification asks for baseline profiles. They can only be recorded on a device, while cloud sessions and most builds
have none, and the release build must keep its gates.

## Decision
Android's own plugin and a separate module `:baselineprofile` record the profiles on request. The resulting files are
committed, and a release build only reads them. Master alone generates them. Rules and use: `main/robustness.md`, *Baseline
profiles*.

## Alternatives considered
None was proposed to the user; recording during every release build would have made each one longer.

## Consequences
- The plugin adds two build types to `:app`, derived from the release. They are for the generator only and are never
  published; the release artifact tasks and their gates are unchanged.
- The profiles age with the code and are renewed by hand.
