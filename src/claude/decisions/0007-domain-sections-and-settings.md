# 0007. Domain sections and settings

- Status: Accepted
- Date: 2026-12-25

## Context
A domain may add sections to the main page and settings of its own. Common code must not know a concrete domain, and the
`DomainConfig` contract lives in `:core:model`, which has no Android and no Compose dependency.

## Decision
- **Declared as data in `DomainConfig`:** each section with ID, name, icon and size of its button, and one settings
  section with its settings. The configuration checker finds mistakes in them.
- **Screens bound separately:** the domain module binds one screen per declared section into a Hilt set; the contract is in
  `:core:ui`. The app checks at its first screen that sections and screens match. A section is one destination of the
  app's navigation; a domain that needs more pages keeps them inside its screen.
- **Two kinds of settings:** on/off, and one of several declared options. The Settings page shows and stores them; the
  domain only reads the values. No free text, so a domain setting never holds personal data.
- **No storage for sections:** the domain database keeps its single table. A section shows items, calculations or common
  data.

## Alternatives considered
Screens in `DomainConfig`; settings screens built by the domain (`main/rejections.md`).

## Consequences
Domains without sections or settings need no change. Rules: `main/ui.md` (*Domain sections and names*),
`features/settings.md` (*Domain settings*). A domain module with a section depends on `:core:ui` and applies the Compose
plugin.
