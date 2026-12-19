# Implementation Plan: Automated Documentation Sync

## 1. Implementation Overview

Build a standalone Java 17 Maven tool in `doc-sync` that analyzes the Java source in `complete\src\main\java` without starting the application. The tool will render a managed Markdown API reference and provide a read-only drift check for local use and pull-request CI.

The current application has one `GET /greeting` endpoint, an optional `name` request parameter with default `World`, and a `Greeting` record with `id` and `content` fields. Existing tests cover default and supplied greeting content. The existing CI builds `complete` with Maven and Gradle; it has no documentation check.

The plan follows the reviewed architecture. Unsupported in-scope endpoint constructs must fail visibly; individual uncertain details must be reported as `unknown` with warnings. Runtime registrations, configuration-dependent behavior, and arbitrary serialization customizations cannot be guaranteed by static analysis. No task changes application behavior or edits `README.adoc`.

**Status:** Planning only. All tasks below are pending; commands, dependency versions, and cross-platform behavior require verification during implementation.

## 2. Planned Files and Packages

Names are proposed implementation boundaries, not a requirement to add unnecessary classes if existing responsibilities can remain clear with fewer files.

| Location | Planned contents |
|---|---|
| `doc-sync\pom.xml` | Standalone Maven project, pinned JavaParser/Symbol Solver, aligned Spring Web, JUnit 5, build plugins, and explicit profiles. |
| `doc-sync\src\main\java\com\example\docsync\model\` | `ApiModel`, `Endpoint`, `RequestParameter`, `ResponseDetails`, `KnownValue`, and `SourceLocation` as needed for normalized data and known/unknown/not-applicable states. |
| `doc-sync\src\main\java\com\example\docsync\diagnostic\` | `Diagnostic` and `Diagnostics` for source-located warnings and errors. |
| `doc-sync\src\main\java\com\example\docsync\analysis\` | `SourceAnalyzer`, `EndpointExtractor`, `RequestParameterExtractor`, and `ResponseExtractor` for parsing and discovery. |
| `doc-sync\src\main\java\com\example\docsync\render\` | `MarkdownRenderer` for deterministic, escaped Markdown. |
| `doc-sync\src\main\java\com\example\docsync\sync\` | `DocumentationSynchronizer` and `DocumentationValidator` for safe generation and read-only comparison. |
| `doc-sync\src\main\java\com\example\docsync\` | `DocSync` entry point to wire the pipeline and report failures to Maven. |
| `doc-sync\src\test\java\com\example\docsync\` | JUnit 5 parser, extraction, rendering, filesystem, Maven-command, and end-to-end tests. |
| `doc-sync\src\test\resources\` | Small, independently authored Java-source and expected-Markdown fixtures. |
| `doc-sync\USAGE.md` | Manual developer instructions, supported subset, warnings, and limitations. |
| `docs\api.md` | Generated, wholly managed API reference. |
| `.gitattributes` | A narrowly scoped LF rule for the generated reference; create or extend without altering unrelated attributes. |
| `.github\workflows\continuous-integration-build.yml` | Add a read-only documentation validation job or step without removing existing builds. |

Do not modify `complete` application source, `README.adoc`, or existing manual documentation. Preserve any pre-existing content encountered at proposed paths; in particular, do not overwrite an unmarked `docs\api.md`.

## 3. Task Breakdown

Priorities: **P0** is necessary for the first working release; **P1** completes delivery and verification. Each task includes focused tests alongside its implementation; task T12 adds independent end-to-end coverage.

### T01 — Establish the standalone Maven project

- **Priority / dependencies:** P0; none.
- **Files:** Create `doc-sync\pom.xml` and initial JUnit test structure.
- **Work:** Configure Java 17, JUnit 5, JavaParser Symbol Solver, and Spring Web using the same Spring Boot dependency-management version as `complete`. Pin compatible tool/plugin versions. Ensure tool dependencies do not enter the application build.
- **Acceptance:** The standalone Maven project compiles and runs a JUnit 5 smoke test; the resolved Spring version is aligned with `complete`; existing application build configuration is unchanged.
- **Traceability:** NFR-01, NFR-05, NFR-06; DR-03, DR-10.

### T02 — Define the API model and diagnostics

- **Priority / dependencies:** P0; T01.
- **Files:** Create `model\` and `diagnostic\` classes and corresponding tests.
- **Work:** Model endpoint identity and source location, request and response metadata, known/unknown/not-applicable values, warnings, and errors. Make ordering and diagnostic output stable.
- **Acceptance:** Tests distinguish absent, unknown, and not-applicable values; diagnostics identify an affected endpoint or source location; errors and warnings remain distinguishable.
- **Traceability:** FR-03, FR-04, FR-09; NFR-02, NFR-03, NFR-04; DR-02, DR-08.

### T03 — Parse Java source and resolve symbols

- **Priority / dependencies:** P0; T01, T02.
- **Files:** Create `analysis\SourceAnalyzer.java`, parser tests, and source fixtures.
- **Work:** Configure JavaParser for Java 17 with JDK, application-source, and tool-dependency resolution. Validate the source root before scanning; do not load or initialize application classes. Surface parse failures and unresolved potentially mapping-bearing annotations.
- **Acceptance:** Tests parse records and Spring annotations; a missing/unreadable source root or malformed source fails with a location or actionable path; unresolved mapping identity fails rather than silently omitting an endpoint. External response types can produce warned unknown details.
- **Traceability:** FR-01, FR-09; NFR-01, NFR-03, NFR-04, NFR-06; DR-03, DR-11.

### T04 — Discover endpoint mappings

- **Priority / dependencies:** P0; T02, T03.
- **Files:** Create `analysis\EndpointExtractor.java`, mapping fixtures, and tests.
- **Work:** Discover the five agreed mapping annotations and supported `@RequestMapping`; resolve aliases, empty/multiple paths, class/method composition, and Spring method-condition semantics. Apply method-level `produces` and `consumes` overrides. Preserve supported conditions or report unsupported ones, including ambiguous same-path handlers, placeholders, unresolved annotations, and unsupported inheritance/composed mappings.
- **Acceptance:** Independently authored fixtures verify GET, POST, PUT, PATCH, DELETE, class/method paths, method-condition union, aliases, and media overrides. Unrepresentable conditions and identities yield source-located errors instead of incomplete or merged endpoints.
- **Traceability:** FR-02, FR-09; NFR-03, NFR-04, NFR-05; DR-01, DR-03, DR-04.

### T05 — Extract request parameters

- **Priority / dependencies:** P0; T02, T03, T04.
- **Files:** Create `analysis\RequestParameterExtractor.java`, fixtures, and tests.
- **Work:** Extract `@RequestParam`, `@PathVariable`, `@RequestHeader`, and `@RequestBody` details, including aliases, type, requiredness, defaults, `Optional`, and unnamed maps. Identify source-derived names and warn where runtime parameter metadata is uncertain. Handle supported implicit simple parameters or fail explicitly; do not assume all MVC request parameters are query-only.
- **Acceptance:** Fixtures verify all four locations, default-driven optionality, body not-applicable fields, unnamed maps, and source-name warnings. An implicit simple parameter is either accurately described or causes an actionable unsupported-parameter error, never silent omission.
- **Traceability:** FR-03, FR-09; NFR-03, NFR-04, NFR-05; DR-02, DR-04.

### T06 — Extract response metadata

- **Priority / dependencies:** P0; T02, T03, T04.
- **Files:** Create `analysis\ResponseExtractor.java`, response-model fixtures, and tests.
- **Work:** Extract determinable declared return types, record fields, status annotations, and media conditions. Distinguish declared Java fields from verified serialized properties; identify dynamic wrappers, external types, and serialization uncertainty without guessing.
- **Acceptance:** Fixtures document `Greeting`-style record fields and explicit status/media declarations accurately. Dynamic status, unavailable model details, and uncertain serialized properties are `unknown` with endpoint-specific warnings; not-applicable values are distinct.
- **Traceability:** FR-04, FR-09; NFR-03, NFR-05; DR-03, DR-04, DR-08.

### T07 — Assemble the analysis pipeline

- **Priority / dependencies:** P0; T03, T04, T05, T06.
- **Files:** Complete `SourceAnalyzer` orchestration and pipeline tests.
- **Work:** Combine discovered mappings, parameter details, response details, and diagnostics into one normalized result. Propagate source and unsupported-construct errors; do not render a partial successful result.
- **Acceptance:** An independent test of the actual `complete` source finds `GET /greeting`, `name` with default `World`, and the `Greeting` record fields and types without starting the application. An unsupported construct prevents a successful result.
- **Traceability:** FR-01–FR-04, FR-09; NFR-03, NFR-04, NFR-06; DR-03, DR-04.

### T08 — Render deterministic Markdown

- **Priority / dependencies:** P0; T02.
- **Files:** Create `render\MarkdownRenderer.java`, renderer tests and expected fixtures; create or extend `.gitattributes` for `docs\api.md` only.
- **Work:** Render the exact generated marker, endpoint identities, request and response details, unknowns, and not-applicable states. Sort consistently, escape Markdown, and emit UTF-8/LF without timestamps or environment paths.
- **Acceptance:** Hand-authored expected output matches rendering; repeated renders and reordered inputs produce identical bytes; escaping is correct; Git checkout preserves LF for the generated file on Windows and Ubuntu.
- **Traceability:** FR-05, FR-06; NFR-02, NFR-03, NFR-05; DR-04, DR-05.

### T09 — Generate the managed reference safely

- **Priority / dependencies:** P0; T07, T08.
- **Files:** Create `sync\DocumentationSynchronizer.java` and filesystem tests.
- **Work:** Render the complete result before writing; create or replace only the marked managed reference. Reject unmarked targets and symlinks/reparse points in the managed path. Use a same-directory temporary file and safe replacement; preserve the prior reference if writing fails.
- **Acceptance:** Added, modified, and deleted supported fixture endpoints are reflected after regeneration. Unmarked and linked targets are not overwritten; injected write failures preserve previous bytes; manual files including `README.adoc` remain byte-identical.
- **Traceability:** FR-06, FR-07, FR-09; NFR-04, NFR-05, NFR-06; DR-07.

### T10 — Validate documentation without writing it

- **Priority / dependencies:** P0; T07, T08.
- **Files:** Create `sync\DocumentationValidator.java` and validation tests.
- **Work:** Re-render in memory and compare exact working-tree bytes with the marked reference. Report missing, unmarked, stale, unsupported, or unreadable inputs with actionable failures; display warnings without treating warnings alone as errors.
- **Acceptance:** Matching bytes pass; missing, unmarked, stale, or unsupported cases fail. A one-byte difference is detected; validation leaves the generated file and manual files byte-identical.
- **Traceability:** FR-07–FR-09; NFR-02, NFR-04, NFR-05; DR-04, DR-05, DR-07.

### T11 — Wire the command and Maven profiles

- **Priority / dependencies:** P0; T09, T10.
- **Files:** Create `DocSync.java`; update `doc-sync\pom.xml`; add command/profile integration tests.
- **Work:** Expose explicit `doc-generate` and `doc-check` profiles at `verify`, passing the absolute repository root derived from Maven's project base directory. Propagate errors to Maven. Reject activating both profiles before either operation can write.
- **Acceptance:** The documented wrapper commands run tests and their selected operation from the repository root; root resolution is independent of working directory; missing source and unsupported constructs return nonzero; both profiles together fail without modifying documentation.
- **Traceability:** FR-06, FR-08, FR-09; NFR-01, NFR-04, NFR-05; DR-06, DR-10.

### T12 — Add independent end-to-end acceptance tests

- **Priority / dependencies:** P0; T07–T11.
- **Files:** Add JUnit acceptance tests and independently authored expected fixtures under `doc-sync\src\test\`.
- **Work:** Exercise the complete pipeline and real Maven profiles using isolated temporary projects. Include independently specified Spring semantics, additions/changes/deletions, unknowns, unsupported constructs, failures, manual-content preservation, and deterministic output. Avoid using the renderer itself to create expected results.
- **Acceptance:** Tests cover AC-01–AC-07 and AC-09 from `requirements.md`; an intentionally incorrect or missing extracted endpoint fails an independent expectation even if generated and checked output agree. Existing application tests pass separately.
- **Traceability:** FR-01–FR-09; NFR-02–NFR-06; DR-01–DR-08.

### T13 — Produce the initial reference

- **Priority / dependencies:** P1; T11, T12.
- **Files:** Generate `docs\api.md`; retain the narrowly scoped `.gitattributes` rule from T08.
- **Work:** Run generation against the actual `complete` source and inspect the resulting managed reference and diagnostics. Do not overwrite any existing unmarked file.
- **Acceptance:** The reference identifies `GET /greeting`, the optional `name` parameter and `World` default, and `Greeting` fields `id` and `content` with types. The check passes immediately after generation and again after a second identical generation; manual documentation remains unchanged.
- **Traceability:** FR-01–FR-08; NFR-02, NFR-06; DR-04, DR-05, DR-07, DR-08.

### T14 — Document developer usage and limitations

- **Priority / dependencies:** P1; T11, T13.
- **Files:** Create `doc-sync\USAGE.md`.
- **Work:** Explain Windows and Ubuntu generation/check commands, output ownership, supported mappings and parameters, regeneration/commit workflow, diagnostics, and limits of source-only analysis.
- **Acceptance:** A developer can follow the documented commands to generate and check the reference; instructions explain unknown versus unsupported values, marker protection, and runtime-only limitations. `README.adoc` is unchanged.
- **Traceability:** FR-07, FR-11; NFR-01, NFR-06; DR-06, DR-11.

### T15 — Integrate GitHub Actions

- **Priority / dependencies:** P1; T11, T12, T13.
- **Files:** Update `.github\workflows\continuous-integration-build.yml`, or add a dedicated workflow if that better preserves existing jobs.
- **Work:** Run the standalone `doc-check` profile on pull requests targeting `main` using JDK 17, Maven wrapper, and read-only repository permissions. Keep existing application builds; do not auto-commit.
- **Acceptance:** A matching reference and passing tests yield a successful check; stale/missing reference, unsupported mappings, and failing tests yield a failing check. The workflow retains existing builds and has no write or commit step.
- **Traceability:** FR-08–FR-10; NFR-01, NFR-04–NFR-06; DR-06, DR-09.

### T16 — Verify cross-platform delivery and regressions

- **Priority / dependencies:** P1; T12, T13, T14, T15.
- **Files:** Test fixtures or CI configuration only if necessary to exercise the approved behavior; do not modify application source or manual tutorial.
- **Work:** Run the real generation and validation profiles and inspect exit codes on Windows and Ubuntu; verify LF checkout, warning/error behavior, and independent expectations. Run the existing `complete` Maven tests and preserve the existing Gradle build behavior. Record any unavailable platform verification as a blocker, not a pass.
- **Acceptance:** Both platforms produce matching managed bytes and expected success/failure exit codes; the application test suite passes; manual documentation is unchanged; no CI workflow commits generated output.
- **Traceability:** FR-06–FR-10; NFR-01–NFR-06; DR-04–DR-07, DR-09, DR-10.

## 4. Dependencies and Blocked Work

| Task | Prerequisites | Blocked until |
|---|---|---|
| T01 | None | Compatible dependency and plugin versions are selected. |
| T02 | T01 | Standalone project builds and runs JUnit 5. |
| T03 | T01, T02 | Parser, resolver, and diagnostics contracts exist. |
| T04 | T02, T03 | Source parsing and model are available. |
| T05, T06 | T02, T03, T04 | Endpoint discovery exposes source and mapping context. |
| T07 | T03–T06 | All extractors return normalized results and diagnostics. |
| T08 | T02 | Model is available; T08 can proceed independently of T03–T07. |
| T09, T10 | T07, T08 | Complete analysis and deterministic rendering exist. |
| T11 | T09, T10 | Both generation and validation operations exist. |
| T12 | T07–T11 | The complete pipeline and profiles can be exercised. |
| T13 | T11, T12 | Independent acceptance tests pass and generation is safe. |
| T14 | T11, T13 | Commands and generated output have been established. |
| T15 | T11–T13 | A tested check and initial managed reference exist. |
| T16 | T12–T15 | Tests, reference, usage instructions, and CI integration are ready; Windows and Ubuntu execution environments are available. |

If dependency alignment, supported Spring semantics, safe replacement, or cross-platform execution cannot be established, stop the dependent task and report the blocker. Do not silently downgrade an unsupported mapping to a successful partial result.

## 5. Recommended Sequence

1. Establish T01–T03, then implement T04–T06 with independent fixtures.
2. Complete T07 and T08, then build safe generation and validation in T09–T10.
3. Wire Maven profiles in T11 and complete independent end-to-end tests in T12.
4. Generate the initial reference in T13; complete usage guidance and CI in T14–T15.
5. Perform cross-platform and existing-application regression verification in T16.

## 6. Requirements and Review-Finding Traceability

| Coverage | Tasks |
|---|---|
| FR-01 | T03, T07, T12, T13 |
| FR-02 | T04, T07, T12, T13 |
| FR-03 | T02, T05, T07, T12, T13 |
| FR-04 | T02, T06, T07, T12, T13 |
| FR-05 | T08, T12, T13 |
| FR-06 | T08, T09, T11–T13, T16 |
| FR-07 | T09, T10, T12–T14, T16 |
| FR-08 | T10–T13, T15, T16 |
| FR-09 | T02–T07, T09–T12, T15, T16 |
| FR-10 | T15, T16 |
| FR-11 | T14 |
| NFR-01 | T01, T03, T11, T14–T16 |
| NFR-02 | T02, T08, T10, T12, T13, T16 |
| NFR-03 | T02–T08 |
| NFR-04 | T02–T05, T07, T09–T12, T15, T16 |
| NFR-05 | T01–T12, T15, T16 |
| NFR-06 | T01, T03, T07, T09, T12–T16 |
| DR-01 | T04, T12 |
| DR-02 | T02, T05, T12 |
| DR-03 | T01, T03, T04, T06, T07, T12 |
| DR-04 | T04–T08, T10, T12, T13, T16 |
| DR-05 | T08, T10, T12, T13, T16 |
| DR-06 | T11, T14–T16 |
| DR-07 | T09, T10, T12, T13, T16 |
| DR-08 | T02, T06, T12, T13 |
| DR-09 | T15, T16 |
| DR-10 | T01, T11, T16 |
| DR-11 | T03, T14 |

## 7. Testing Strategy

- Write focused JUnit 5 tests with independently authored Java source and expected Markdown, including supported cases and explicit failure cases; no numeric coverage threshold is required.
- Verify the actual `complete` endpoint independently of generated-versus-checked comparison. Confirm existing application tests continue to pass.
- Use temporary directories for file safety, additions/changes/deletions, warnings, unmarked targets, symlinks/reparse points where supported, write failures, and read-only validation.
- Exercise real Maven profiles and nonzero exit codes on Windows and Ubuntu, including both profiles active. Verify UTF-8/LF output and a clean checkout with the scoped Git attribute.
- Check CI behavior for matching and stale/missing references, unsupported mappings, and failing tests without granting write permissions.
- Treat runtime-only endpoint registration and serialization behavior as documented limitations, not as verified by static fixtures.
