# Legal texts (`legal/`)

How the legal texts in `legal/` (`claude/legal/`) are organised, versioned and shown: common legal texts (master-owned) and optional
domain addenda (domain-owned). What the texts must cover: `main/privacy-legal.md`; localization:
`main/localization.md` §8.

## Files
```
legal/
  README.md                      – short pointer to this document
  <lang>/privacy_policy.md       – common privacy policy (master-owned)
  <lang>/terms_of_use.md         – common terms of use / EULA (master-owned)
  <lang>/domain_addendum.md    – optional, domain-specific additions (domain-owned; absent in master)
```
English (`en/`) is the source and fallback. Other languages are translations of it:
- Legal translations are done or reviewed by a qualified human. Claude Code **never** machine-translates legal texts,
  and unreviewed machine translation never ships.
- A missing or unreviewed translation is marked `TODO(legal-translation)` (*Build check*); when app behaviour changes the English text,
  the existing translations get that marker too.
- Some jurisdictions require consumer terms in the local language (e.g., France, Quebec, several EU states), so a
  shipped language needs its reviewed legal texts (*Status*, release checklist in `main/release.md`).

## Status
All texts are **drafts** written for a simple, globally readable approach. They are **not legal advice**. Claude Code
writes drafts only and marks jurisdiction-specific clauses and every open legal question `TODO(legal-review)`. Before
release, a lawyer must review the texts for the target markets and resolve every `TODO(legal-review)` marker
(`main/release.md`).

## Placeholders
The texts contain placeholders that the app substitutes **at display time**. Never hand-edit the values into
the common texts, because that would make them branch-specific.

| Placeholder | Source |
|---|---|
| `[APP_NAME]` | app name string resource `branding_app_name` (branding layers, `main/branches.md`) |
| `[COMPANY_NAME]`, `[COMPANY_ADDRESS]`, `[CONTACT_EMAIL]` | `domain.properties` (`legalCompanyName`, `legalCompanyAddress`, `supportEmail`) |
| `[EFFECTIVE_DATE]` | `domain.properties` (`legalEffectiveDate`, ISO date; displayed in the localized format) |
| `[GOVERNING_LAW]`, `[COURTS]`, `[LIABILITY_CAP_AMOUNT]` | `domain.properties` (`legalGoverningLaw`, `legalCourts`, `legalLiabilityCap`) |

- Values come from the merged domain properties (`domain.defaults.properties` overridden by
  `domain.properties`; see `main/branches.md`). "`domain.properties`" in the table above means that
  merged configuration.
- The defaults are the publisher's real details and are valid for release. A domain branch overrides them only if it
  has a different publisher.
- Placeholder values are plain text. Escape them before rendering.

## Build check
Every app build checks the texts before it bundles them (`LegalTextCheck` in `build-logic`) and fails when:
- a shipped text uses a placeholder that is unknown or has no value (text in HTML comments does not count);
- the `Version` of a translated document differs from the English one, so an outdated translation is never shown for a
  newer agreement;
- a language in `supportedLanguages` lacks one of the English documents and is not marked as missing.

**Missing translations** are marked in one file, `claude/legal/missing_translations.md`, with one line per language
(`TODO(legal-translation)`). The texts of a marked language are not bundled, even when some exist, and the app shows
the English ones. English itself cannot be marked. A mark keeps the build running; the release checklist still
requires the translations (`main/release.md`).

## Versioning & acceptance
- Each document header comment contains `Version: X.Y`. The build reads the highest version of the privacy policy, terms
  and domain addendum and generates `LEGAL_DOCS_VERSION` (e.g., `"terms=1.0;privacy=1.0;addendum=1.2"`).
- Onboarding stores each acceptance with the accepted `LEGAL_DOCS_VERSION` and the language the documents were shown in
  (`data/system-db.md`, `terms_acceptance`). When the current `LEGAL_DOCS_VERSION` differs from the latest accepted one,
  the app shows the updated documents and asks for re-acceptance. A different app language alone never triggers it.
- Increase the version **only for substantive changes**, never for typo fixes, and only when the user asks. Update the
  displayed "Version" and the effective date together.

## Rendering in the app
- Documents are bundled as assets `legal/<lang>/<document>.md`, generated from `legal/` (`claude/legal/`) at build
  time for English and every language in `supportedLanguages` that has texts (copied, with HTML comments stripped;
  `LegalDocuments` in `build-logic`). `LEGAL_DOCS_VERSION` is generated as `LegalDocs.VERSION` in `:core:model`
  from the `Version` headers; a missing terms or privacy text, or a text without a `Version` line, fails the build.
- Shown in onboarding (scrollable, with "Accept" enabled after the documents are opened) and under Settings → About (one entry
  per document, the domain addendum only when the domain has one).
- Rendered as simple formatted text: headings, paragraphs, lists, tables and bold text. If the markdown renderer needs a
  library, follow the dependency policy (`main/architecture.md`). A small in-house renderer for this limited
  syntax is acceptable. Implemented in-house in `:core:ui` (`LegalMarkdown`, `LegalDocumentText`), no library:
  - source lines are wrapped, so a paragraph's lines are joined, except a line that starts with a bold label
    (`**App:**`), which keeps its own line;
  - list items nest by two spaces of indentation, and indented lines continue the item;
  - a table is shown row by row as "header: value" lines, readable on narrow screens and at large font sizes;
  - placeholders are replaced after parsing, so a value is always plain text and can never add formatting;
    `[EFFECTIVE_DATE]` is shown in the long date format of the app language.
- The app language selects the document language, with English fallback. RTL languages render right-to-left.
- The same texts are published at public URLs for the Google Play listing (the user hosts them).

## Domain addendum (domain branches)
Use `domain_addendum.md` for anything specific to a domain app: extra data types collected (from the domain legal
check, `domain/` [*Domain lookup*, CLAUDE.md §1]), industry-specific rules, or different contact details. The addendum supplements the
common texts and never contradicts them. If a conflict is needed, change the common text in master.
