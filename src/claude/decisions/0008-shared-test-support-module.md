# 0008. Shared test support in a module of its own

- Status: Accepted
- Date: 2026-12-25

## Context
Every feature module had its own copies of the same fakes (settings, diagnostics, exports, drafts, attachments) and of
the function that captures a screenshot. A new setting had to be added to eight fakes.

## Decision
The module `:core:testing` holds what the unit tests of several modules need. The feature modules get it from their
convention plugin, `:core:forms` and `:app` declare it, always as a test dependency. A fake that only one module needs
stays in that module.

## Alternatives considered
- Gradle's test fixtures: `main/rejections.md`, *Build, tooling and compliance*.

## Consequences
- A changed contract is followed in one fake. What belongs into the module: `dev/testing.md`, *Shared test support*.
- The module uses only libraries the screenshot tests already used, so nothing new is approved.
