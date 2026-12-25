# Release scans (MUST)

The only place for the scans that run before every release: which scans, with which tools, how the tools are checked,
what leaves the computer, how findings are decided, and the scan record. Decided 2026-10-05.

## When
- **Every release build** (`bundleRelease`, `assembleRelease` and the other release artifact tasks), in every branch,
  runs all scans below; there is no release without them. They run after the tests (`main/release.md`, *Tests before
  a release build*) and before the release artifact is built.
- When the user asks Claude Code for a release build, Claude Code runs the scans itself, in this order:
  1. **Tool check** (*Tools*): before anything else.
  2. Tests (`main/release.md`).
  3. Scans (*Vulnerability scan*, *Provenance scan*).
  4. Report the findings and get the user's decision on each (*Findings*).
  5. Build the release artifact. The build repeats the scans and accepts only decided findings.
  6. Give the user the scan record (*Scan record*).
- If a tool is missing, a scan fails to run, or a finding is undecided, no release artifact is built.
- **The build enforces this** (approved 2026-12-25): `:app:checkReleaseScanTools` checks the tools before the long
  tests, and `:app:runReleaseScans` runs after them and before anything is packaged. Every release artifact task
  depends on both, and nothing else does. The scans can also be run alone with `./gradlew :app:runReleaseScans`. Code:
  `build-logic/.../ReleaseScanGate.kt` and the package `release` of the settings plugin.

## Tools
| Tool | Purpose | Check | Installation |
|---|---|---|---|
| OSV-Scanner 2.x (Apache-2.0, Google) | Known vulnerabilities of all dependencies | `osv-scanner --version` | `https://google.github.io/osv-scanner/installation/` |
| ScanCode Toolkit (Apache-2.0, nexB; runs locally) | Licence and copyright texts in the repository | `scancode --version` | `https://scancode-toolkit.readthedocs.io/` (installation section) |
| SCANOSS `scanoss-py` (MIT) | Snippet matching against open-source code | `scanoss-py --version` | `https://github.com/scanoss/scanoss.py` |

- **Tool check (MUST):** Claude Code checks every tool with its check command. For each missing tool it tells the user
  which tool is missing and where its official installation instructions are, and asks the user to install it.
  **NEVER** install a tool itself, and never continue the release without it. The build does the same check for the
  tools it runs (OSV-Scanner and ScanCode Toolkit).
- The tool versions are written into the scan record. A tool is updated by the user; a major-version change of a
  tool is checked against the commands below before the next release.

## Vulnerability scan
- Scans `gradle/verification-metadata.xml`, which lists every artifact of the build with its exact version:
  `osv-scanner scan source --format json --lockfile gradle/verification-metadata.xml`.
- **What leaves the computer:** only package names and versions, sent to the public OSV database (`osv.dev`); never
  source code or user data (`main/approvals.md`).

## Provenance scan
Checks that the repository contains no code, resources or texts from outside the project that the code-provenance
rules forbid or that need attribution (`main/architecture.md`, *Code provenance*).
- **Scope:** the whole repository under `src/` as git would commit it (tracked and new, not ignored files), without
  build output, the Gradle wrapper jar and generated files.
- **Licence and copyright texts:** ScanCode Toolkit, locally:
  `scancode --license --copyright --info --strip-root --json-pp app/build/release/scans/scancode.json <files>`.
  Every licence or copyright notice found outside our own files and the documented third-party files (e.g., the
  Gradle wrapper scripts) is a finding.
- **Snippet matching:** SCANOSS, `scanoss-py scan --output app/build/release/scans/scanoss.json src/`. It sends only
  file fingerprints (hashes of code windows) to the SCANOSS API, never the code itself. Every match is a finding.
  **Running it needs the user's approval, recorded in `main/approvals.md`** (not given yet); the user may choose
  another snippet-matching service instead, which is then documented here. Until then the build does not start it and
  reports `snippets:not-run` as a finding, so every release needs the user's decision to go without it.
- Adapted code (allowed with the user's approval, `main/architecture.md`, *Code provenance*) is expected to match;
  its recorded source and licence are compared with the finding.

## Findings
- Claude Code reports every finding: for vulnerabilities the package, version, vulnerability ID, severity, fixed
  version and whether it ships in the app or is build-only; for provenance the file, the match or notice found, and
  its licence.
- The user decides each finding before the release artifact is built:
  - **vulnerability:** upgrade (an approved dependency change, `main/architecture.md`, *Dependency policy*) or accept
    it for this release;
  - **provenance:** remove or rewrite the code, record a legitimate source and licence (adapted code, an approved
    asset), or mark it a false positive with the reason.
- Decisions apply to one release only; the next release reports the finding again unless it is gone.
- **Decisions file:** `app/build/release/scans/decisions.txt`, never committed. The first line is
  `release | <versionName> (<versionCode>)`, then one line per finding: `<finding> | <decision> | <reason>`. Decisions:
  `accept` (vulnerability, snippet matching not run), `source` or `false-positive` (licence and copyright texts). A
  decision without a reason, or of another release, does not count. When findings are undecided, the build stops and
  lists them in `undecided.txt` in the same folder, in this format, ready to be filled in. `clean` deletes the folder.
  Claude Code enters **only** decisions the user has made.

## Scan record
- Every release writes a scan record to `app/build/release/scans/scan-record.md`, next to the raw scan outputs. The
  user archives it with the release artifacts and the SBOM (`main/release.md`); it is not committed.
- Content: date and time, `versionName` and `versionCode`, domain and branch, commit hash (and whether the working
  tree had uncommitted changes), each tool with its version and the command run, the number of findings per scan,
  and every finding with the user's decision and reason.
- The record contains no secrets and no user data; file paths and package names only.
