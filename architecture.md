# Architecture: Automated Documentation Sync

## 1. Context and Goals

The `complete` module is a standalone Spring Boot 4.0.10 application built with Maven and Java 17. Its three application classes are `RestServiceApplication`, `GreetingController`, and the `Greeting` record. The controller declares `GET /greeting`; its optional `name` query parameter defaults to `World`, and its response record contains `long id` and `String content`.

The existing JUnit 5 integration tests check the default and supplied greeting messages. The repository's manually maintained `README.adoc` describes the service, and the existing GitHub Actions workflow builds the `complete` module with Maven and Gradle.

The proposed solution generates and validates a separate Markdown reference from Java source. It does not start the application, alter its behavior, or rewrite manual documentation. The architecture applies only to the Java source under `complete\src\main\java`.

## 2. Architectural Decisions

1. **Separate tool:** Place the documentation tool in a standalone `doc-sync` Maven project. It is not a dependency of the application and does not require a multi-module parent.
2. **Static analysis:** Parse Java source and resolve available symbols rather than starting Spring or querying runtime endpoints.
3. **Explicit intermediate model:** Separate source analysis from rendering and file operations using a normalized API model and structured diagnostics.
4. **Managed output:** Generate `docs\api.md` as a fully managed file. Keep developer instructions in a separate manual file, such as `doc-sync\USAGE.md`; leave `README.adoc` untouched.
5. **Explicit commands:** Provide Maven profiles for generation and validation. Do not bind documentation generation to the existing application's normal build.
6. **Fail visibly:** Mark uncertain individual details as `unknown` with warnings; fail validation for unsupported endpoint constructs, missing output, or documentation drift.

## 3. Architecture Diagram

```mermaid
flowchart LR
    S["complete Java source"] --> P["Source parser and symbol resolver"]
    P --> X["Endpoint and response extractors"]
    X --> M["Normalized API model"]
    X --> D["Diagnostics"]
    M --> R["Deterministic Markdown renderer"]
    R -->|generate| W["Managed docs/api.md"]
    R -->|validate in memory| C["Byte comparison"]
    W --> C
    C --> O["Maven and CI result"]
    D --> O
    T["JUnit fixtures"] --> P
    T --> R
    T --> C
```

The slash in the diagram's output label denotes the repository-relative file location; on Windows the path is `docs\api.md`.

## 4. Components and Responsibilities

| Component | Responsibility |
|---|---|
| Maven entry point | Select generation or validation, locate the repository and source directory, run the pipeline, and propagate failures to Maven. |
| Source parser and symbol resolver | Parse Java files and resolve imports, source types, and supported annotation values where possible. Retain source locations for diagnostics. |
| Endpoint extractor | Discover supported REST controllers and mappings, combine class and method paths, and extract supported request parameters. |
| Response extractor | Inspect return types, response annotations, and source models for determinable status, media type, response type, and field information. |
| Normalized API model | Represent each endpoint, parameter, response, known or unknown value, and originating source location independently of Markdown. |
| Diagnostics collector | Record warnings for unknown details and errors for unsupported constructs or analysis failures, identifying the endpoint or source location. |
| Markdown renderer | Render the normalized model into readable, consistently ordered UTF-8 Markdown with a generated-file marker. |
| Synchronizer | Write only the managed reference during generation; protect existing unmarked files from being overwritten. |
| Validator | Render expected content in memory, compare it with the managed reference, and return a nonzero result for missing or stale output or analysis errors. |
| JUnit test suite | Exercise analysis, rendering, file protection, change detection, diagnostics, and command outcomes using isolated fixtures. |

## 5. Source Discovery

### 5.1 Controllers and Mappings

Parse all Java source files within the configured source root. Identify `@RestController` classes and their supported Spring MVC mapping annotations:

- `@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, and `@DeleteMapping`.
- `@RequestMapping` when its effective HTTP methods are determinable from class- and method-level conditions and belong to that set.

Resolve annotation names using imports and qualified names rather than relying solely on simple-name matching. Combine applicable class-level and method-level paths, honoring Spring path composition, including empty paths and supported path arrays. Combine method conditions according to the Spring version used by the application, not by assuming an intersection: Spring's request-method condition combines declared method sets by union. A method-level `@RequestMapping` with no method may inherit an explicit class-level method condition; an unconstrained mapping on both levels is unsupported. For supported multiple path or method values, produce a distinct entry for each resolved method/path combination. Normalize ordering without changing the meaning of the path.

Treat `value` and `path` as aliases. Correctly apply method-level `produces` and `consumes` overrides and represent their declared conditions as such, rather than as a guaranteed negotiated response type. For other conditions, multiple mappings on one element, custom composed annotations, constants, inheritance, interface mappings, or same-method/path handlers distinguished by conditions, either preserve their semantics explicitly or fail with a source-located unsupported-construct diagnostic. Never merge distinct handlers and discard their conditions. An unresolved annotation on a potential controller or handler that could conceal a mapping is an analysis error, not evidence that no endpoint exists. Clearly document the supported subset and its limitations in the tool's usage guide.

The reference covers the five agreed declared methods; it does not claim to enumerate Spring's implicit handling of HEAD and OPTIONS. Unresolved path placeholders or expressions are unsupported mapping identities, not literal resolved paths.

This is a static reference to declared source definitions, not a guarantee of the endpoints registered in every runtime configuration. Programmatic route registration and runtime-only configuration are outside the agreed source-analysis scope.

### 5.2 Request Parameters

Inspect supported method parameters annotated with `@RequestParam`, `@PathVariable`, `@RequestHeader`, and `@RequestBody`. Record each parameter's location, effective name, declared type, requiredness, and default value where determinable. Account for Spring annotation aliases and defaults, including `Optional` and a request parameter with a default value being optional. Spring MVC request parameters can come from form data as well as a query string; label them as request parameters and do not claim query-only behavior. Unnamed map parameters represent multiple request parameters rather than a parameter named after the Java argument. A request body has no HTTP parameter name or default; represent those attributes as not applicable.

When an annotation omits its name, the Java source supplies the declared candidate name, but effective runtime binding also depends on parameter-name metadata. Identify the candidate as source-derived and warn if the effective compiler configuration cannot be established; do not imply that source text alone proves successful runtime binding. Spring may also bind unannotated simple arguments as request parameters. Analyze such candidates using supported Spring rules, or fail with an explicit unsupported-parameter diagnostic; never silently omit them. Treat other unrecognized handler arguments conservatively rather than assuming they are not request inputs.

Report a particular value as `unknown` with a warning when it cannot be determined reliably. Unsupported endpoint constructs that would prevent accurate discovery or representation are errors, not silently omitted parameters.

### 5.3 Responses

Inspect declared return types and relevant response annotations, resolving source models where possible. Handle Java records, including the current `Greeting` record, and document determinable response field names and types. Inspect applicable explicit status and media-type declarations. Record a default status only when the source and supported Spring semantics justify it; do not infer a single status or media type from dynamic behavior.

Response wrappers, generic or external types, serialization customizations, runtime content negotiation, and conditional responses may limit what static analysis can establish. Represent uncertain individual details as `unknown` and issue a warning. Distinguish a known absence or not-applicable value from `unknown`; apply this distinction to parameters as well as responses. Do not claim that a Java field necessarily maps to a JSON property when serialization rules cannot be established. Label declared response fields separately from verified serialized properties.

## 6. Markdown Generation

The renderer receives the normalized model, not Java syntax trees. It produces:

- A generated-file marker and a note that the file is tool-managed.
- A stable entry for each HTTP method and resolved path.
- Request parameter location, name, type, requiredness, and default when known.
- Response status, media type, type, and fields when known; otherwise an explicit `unknown`.

Sort endpoints by path and method, and use stable ordering for parameters and fields. Escape Markdown-sensitive content. Use UTF-8, a fixed newline convention, and no timestamps or environment-specific paths. Identical inputs and configuration must yield byte-identical output.

Use LF for generated output and add a repository attribute for the managed reference to enforce LF checkouts, so Windows Git settings do not cause false byte-comparison failures. The validator compares the exact working-tree bytes; it does not silently normalize manual edits.

For the current application, the generated reference must identify `GET /greeting`, the optional `name` parameter with default `World`, and the `Greeting` fields `id` and `content` with their types. The observed JSON example in the manual tutorial is not by itself proof of a fixed media type under every runtime configuration.

## 7. Synchronization and Validation

**Generation**

1. Analyze the source, collecting the API model and diagnostics.
2. Stop with a nonzero result on analysis errors or unsupported endpoint constructs; do not replace the reference with partial output.
3. Render the entire expected reference in memory.
4. Create `docs\api.md` if absent, or replace it if it starts with the exact generated-file marker. Refuse to overwrite an existing unmarked file or follow a symlink or reparse point in the managed target or its parent directories. Write through a temporary file in the same directory and use a safe replacement operation; an unsuccessful write must preserve the previous reference and report failure.
5. Report warnings and the result. No other documentation file is modified.

**Validation**

1. Run the same analysis and rendering pipeline without writing documentation.
2. Fail with an actionable diagnostic if an endpoint construct is unsupported, the managed reference is missing or unmarked, or its bytes differ from the expected output.
3. Succeed if the reference matches and no errors occurred. Warnings about individual unknown details remain visible and do not by themselves fail validation.

Regenerating the whole file naturally adds, updates, and removes entries as the source changes. The usage guide must explain that manual edits to the managed file can be overwritten and that developers should regenerate and commit it when validation reports drift.

## 8. Maven and GitHub Actions

The standalone `doc-sync\pom.xml` targets Java 17 and defines two explicit profiles:

- `doc-generate`: run generation during `verify`.
- `doc-check`: run read-only validation during `verify`.

The Maven Exec Plugin invokes the Java entry point after tests. Each profile passes an explicit absolute repository root derived from Maven's `${project.basedir}` to the tool; it does not rely on the process working directory, Maven's multi-module directory, or the location of a class or JAR. The tool checks that the expected source root exists and is readable before analysis. Unhandled analysis or validation failures propagate as Maven build failures. The profiles are mutually exclusive, and activating both must fail instead of running generation followed by validation.

From the repository root on Windows, the intended commands are:

```powershell
.\complete\mvnw.cmd -f .\doc-sync\pom.xml -Pdoc-generate verify
.\complete\mvnw.cmd -f .\doc-sync\pom.xml -Pdoc-check verify
```

GitHub Actions will use the Maven wrapper with equivalent paths for its Ubuntu runner, JDK 17, and the `doc-check` profile. The check runs on pull requests targeting `main`; the profile's `verify` lifecycle runs the tool's JUnit tests before validation. A missing or stale reference, unsupported endpoint construct, or test failure fails the check. The workflow has read-only repository permissions and does not modify or commit the reference. Existing application build steps remain in place. Validate the wrapper commands and exit codes on both Windows and Ubuntu during implementation; the proposed commands are not yet execution-verified.

## 9. Recommended Dependencies

| Dependency | Purpose |
|---|---|
| JavaParser Core | Parse Java 17 source and inspect syntax trees and annotations without starting Spring. |
| JavaParser Symbol Solver | Resolve source model types, imports, and supported references; use an appropriately configured source and dependency classpath. |
| Spring Web | Provide the tool with the relevant Spring annotation and HTTP type definitions, aligned with the application's Spring Boot dependency management; it is a tool dependency only. |
| JUnit Jupiter | Test discovery, rendering, validation, diagnostics, and preservation using Java 17-compatible JUnit 5 tests. |
| Maven Exec Plugin | Invoke the tool from explicit Maven profiles and propagate failures to local builds and CI. |

Pin mutually compatible dependency and plugin versions in the standalone tool project. Configure symbol resolution against the application source and the relevant Spring annotation types; unresolved information must follow the warning/error rules above. Use standard Java APIs for UTF-8 file handling and Markdown assembly, avoiding an additional rendering dependency unless implementation demonstrates a need.

Specifically, configure JavaParser for Java 17 and use a combined resolver for the JDK, the application source root, and the standalone tool's dependency classpath. Import the same Spring Boot dependency-management version used by `complete` and declare Spring Web as a tool dependency; check alignment when the application version changes. The tool's classpath is not automatically the application's full classpath: do not assume arbitrary application dependencies are present or load or initialize application classes. Resolution of external application types that are unavailable remains an explicit limitation: unknown response details warn, while unresolved mapping identity or potentially mapping-bearing annotations fail. Pin and test a compatible JavaParser release rather than assuming every construct resolves correctly.

## 10. Testing Strategy

Use focused JUnit fixtures and temporary directories rather than modifying the real application or manual documentation. Cover:

- Each supported HTTP method, combined paths, and supported parameter locations, types, defaults, and requiredness.
- Unnamed and implicit parameters, class-level method conditions, aliases, media-type overrides, unresolved annotations, duplicate conditional mappings, and unsupported mapping identities.
- Current greeting endpoint and record response fields; explicit response metadata and uncertain details.
- Deterministic output, Markdown escaping, and LF checkout behavior on Windows and Ubuntu.
- Added, modified, and deleted endpoint definitions and stale-reference detection.
- Missing source or output, unmarked output, unsupported constructs, parser or resolution failures, warnings, write failures, and mutually exclusive profiles.
- Byte-for-byte preservation of manual files and read-only validation.

Use independently authored expected fixtures, including Spring mapping semantics, so a shared extraction bug cannot make both generation and validation pass. Exercise real Maven profile commands and their exit codes on both operating systems. Run the existing `complete` application tests separately to confirm behavior remains unchanged. No numeric coverage threshold is required.

## 11. Requirements Traceability

| Requirement | Architectural response |
|---|---|
| FR-01, FR-02 | Static source parser and endpoint extractor for the `complete` Java source and supported mappings. |
| FR-03, FR-04 | Request and response extractors with explicit unknown values and diagnostics. |
| FR-05, FR-06 | Deterministic Markdown renderer and full-file synchronization. |
| FR-07 | Dedicated managed file, generated marker, overwrite guard, and no writes to manual files. |
| FR-08, FR-09 | In-memory comparison, nonzero failures, and source-located warnings or errors. |
| FR-10 | Pull-request Maven validation in GitHub Actions without automatic commits. |
| FR-11 | Separate tool usage guide describing commands, scope, and limitations. |
| NFR-01–NFR-06 | Java 17/Maven isolation, deterministic output, traceable diagnostics, explicit failures, JUnit 5 tests, and unchanged application behavior. |
| AC-01–AC-10 | Greeting and fixture tests, synchronization and preservation tests, CI check, and existing application tests. |

## 12. Boundaries and Risks

- Static source analysis cannot establish every runtime mapping or serialization decision. Unknown details are disclosed; unsupported endpoint constructs fail validation.
- Annotation aliases, custom composed annotations, constants, generic wrappers, and Jackson customization require careful handling. The implementation must not silently treat unsupported forms as supported.
- The generated file is wholly owned by the tool. Manual content belongs in separate files; an unmarked existing target is protected from overwrite.
- The architecture proposes `docs\api.md` and `doc-sync` as repository paths; implementation must preserve existing files at those locations if they already exist.
