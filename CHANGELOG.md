# Changelog

## Unreleased

- Added a standalone Java 17 Maven tool that analyzes supported Spring REST
  controllers and generates a deterministic Markdown API reference.
- Added read-only documentation validation, source-located diagnostics, safe
  managed-file handling, and explicit generation and check profiles.
- Added JUnit 5 coverage, developer instructions, the generated greeting API
  reference, and a pull-request documentation-check workflow.
- Added requirements, architecture, review, implementation-plan, and
  verification records for the capstone.
- Added seven custom agent definitions, four skills, Copilot instructions,
  advisory hooks, and framework review and verification records.

Ubuntu and GitHub Actions execution remain unverified. Three symbolic-link
tests were skipped on Windows, and concurrent hostile path replacement remains
a known limitation; see `verification-report.md` and `doc-sync\USAGE.md`.
The learning submission defers the independent restricted workspace and
fail-closed enforcement; actual VS Code hook execution and approval enforcement
remain unverified. See `agentic-sdlc-requirements.md` and
`agentic-sdlc-verification-report.md`.
