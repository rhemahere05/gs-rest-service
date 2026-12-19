# PR title

Add automated REST API documentation synchronization

## Summary

Add a standalone Java 17 Maven tool that analyzes supported Spring REST
controller source, generates a Markdown API reference, and checks it for
drift. This reduces manual documentation effort and helps reviewers detect
outdated API references without changing application behavior or rewriting
the existing tutorial.

## Changes made

- `doc-sync\pom.xml` and `doc-sync\src\main\java\com\example\docsync\`:
  JavaParser-based source analysis, endpoint and request/response extraction,
  normalized models and diagnostics, deterministic rendering, guarded
  generation, read-only validation, and mutually exclusive Maven profiles.
- `doc-sync\src\test\java\com\example\docsync\`: JUnit 5 unit, filesystem,
  and isolated Maven acceptance tests.
- `doc-sync\USAGE.md`: developer commands, supported constructs, diagnostics,
  and limitations.
- `docs\api.md` and `.gitattributes`: managed reference for `GET /greeting`
  and a scoped LF line-ending rule.
- `.github\workflows\documentation-check.yml`: Java 17 pull-request check
  with read-only repository permissions; existing build jobs are retained.
- `requirements.md`, `architecture.md`, `design-review.md`, `impl-plan.md`,
  `code-review.md`, and `verification-report.md`: requirements, design,
  implementation planning, review, remediation, and verification evidence.
- `CHANGELOG.md` and `pr-description.md`: unreleased change summary and
  prepared PR description and review checklist.

The tool leaves `README.adoc` and existing application source unchanged.
Unsupported constructs fail rather than being silently omitted; uncertain
details are marked `unknown` with warnings.

## Test evidence

From `verification-report.md`, on Windows with Java 17 and Maven wrapper
3.9.16:

- **59 doc-sync tests passed**, with **3 skipped** and no failures or errors
  in both the generation and validation profile runs.
- **2 existing application tests passed**, with none skipped.
- `doc-generate verify` and `doc-check verify` passed; repeated generation
  produced identical SHA-256 hashes.
- Isolated negative Maven acceptance scenarios passed: missing or stale
  documentation, unsupported mappings, conflicting profiles and property
  overrides, and missing source produced the expected failures without
  unwanted reference changes.
- `README.adoc` and existing application source were unchanged in the
  protected-file checks.

```powershell
.\complete\mvnw.cmd --batch-mode --no-transfer-progress -f .\doc-sync\pom.xml -Pdoc-generate verify
.\complete\mvnw.cmd --batch-mode --no-transfer-progress -f .\doc-sync\pom.xml -Pdoc-check verify
.\complete\mvnw.cmd --batch-mode --no-transfer-progress -f .\complete\pom.xml test
```

## Known limitations

- **Ubuntu execution: NOT VERIFIED.**
- **GitHub Actions execution: NOT VERIFIED**; workflow configuration was
  inspected, but no hosted pull-request run was performed.
- **Three symbolic-link tests SKIPPED** because Windows did not grant the
  privilege needed to create links. The passed junction tests do not replace
  these tests.
- Concurrent hostile path replacement can race path checks and filesystem
  operations; use a trusted workspace.
- Static analysis cannot guarantee runtime registrations, negotiated media,
  serialized properties, or behavior outside the supported Spring subset.
  A comprehensive dependency-security scan was not performed.

## Reviewer checklist

- [ ] Verify `docs\api.md` against the greeting endpoint and its response.
- [ ] Review source parsing, endpoint discovery, and uncertainty handling.
- [ ] Review the Maven profiles, failure behavior, and mutual exclusion.
- [ ] Review the GitHub Actions trigger, permissions, and validation command.
- [ ] Verify existing application behavior and `README.adoc` remain unchanged.
- [ ] Confirm the outstanding verification gaps and security limitations are acceptable.
