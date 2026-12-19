# Requirements: Automated Documentation Sync

## 1. Project Overview

Create a source-based documentation synchronization solution for the Java Spring Boot application in the `complete` module of `gs-rest-service`. The solution will discover REST API definitions, generate a separate Markdown API reference, and validate that the reference matches the application source. Developers can run it locally, and GitHub Actions will check it on pull requests.

The current application exposes `GET /greeting`. Its optional `name` query parameter defaults to `World`; its JSON response contains `id` and `content`. The existing `README.adoc` is a manually maintained tutorial.

## 2. Problem Statement

API definitions and documentation can change independently. Manual updates may be missed, leaving consumers with incomplete or outdated information. The project needs a repeatable way to derive and verify an API reference while protecting existing manual documentation.

## 3. Business Objectives

- Give API consumers a current, readable reference for supported endpoints.
- Detect documentation drift before a pull request is merged.
- Reduce manual effort when supported API definitions change.
- Preserve existing manually written documentation.

## 4. Functional Requirements

- **FR-01 — Source scope:** Analyze Java source in `complete/src/main/java` without starting the application or requiring a running service.
- **FR-02 — Endpoint discovery:** Discover REST controller endpoints using common Spring mapping annotations for GET, POST, PUT, PATCH, and DELETE, including applicable class-level and method-level paths.
- **FR-03 — Request details:** For each supported endpoint, document its HTTP method, resolved path, and query, path, header, and request-body parameters. For each parameter, report its name, location, type, requiredness, and default value where determinable from source.
- **FR-04 — Response details:** Document response HTTP status, media type, response type, and response fields and their types where determinable from source. Do not present inferred values as certain when source information is insufficient.
- **FR-05 — Markdown output:** Generate a readable Markdown reference in a separate, fully generated file, provisionally `docs/api.md`. Include one identifiable entry per discovered method and path, with its supported request and response details.
- **FR-06 — Synchronization:** Provide a local Maven-compatible command that regenerates the reference from current source, incorporating added or changed supported definitions and removing entries for deleted definitions. Repeated generation from unchanged input must produce byte-identical output.
- **FR-07 — Manual content protection:** Generation and validation must not modify `README.adoc` or other manually maintained files. The generated reference is fully managed by the tool; manual edits to it may be overwritten.
- **FR-08 — Validation:** Provide a local Maven-compatible check that compares the expected generated reference with the checked-in reference. It must exit successfully when they match and nonzero when the reference is missing or stale, with an actionable diagnostic.
- **FR-09 — Uncertainty and unsupported constructs:** Mark individual details that cannot be determined reliably as `unknown` and emit a warning identifying the affected endpoint and detail. For endpoint constructs that the solution cannot interpret correctly, report the construct and location and fail validation rather than silently omit or misrepresent the endpoint.
- **FR-10 — GitHub Actions:** Run the validation check for pull requests targeting `main`. A missing or stale generated reference, or an unsupported endpoint construct, must fail the check. The workflow must not commit changes automatically.
- **FR-11 — Developer guidance:** Document the commands to generate and validate the reference, the generated file location, supported constructs, and the handling of unknown or unsupported information without replacing the existing tutorial.

## 5. Non-Functional Requirements

- **NFR-01 — Platform:** Support Java 17 and the Spring Boot and Maven setup used by the `complete` module.
- **NFR-02 — Repeatability:** For identical source and tool configuration, generation must produce byte-identical output without timestamps or other volatile data.
- **NFR-03 — Traceability:** Every generated endpoint entry must identify its HTTP method and resolved path; warnings and errors must identify the affected source location or endpoint.
- **NFR-04 — Failure visibility:** Generation and validation errors must be reported with a nonzero process exit status; validation must not silently pass on unsupported endpoint constructs.
- **NFR-05 — Testability:** Provide focused automated JUnit 5 tests for endpoint discovery, generation, change detection, manual-content preservation, validation, and failure cases. No numeric coverage threshold is required.
- **NFR-06 — Compatibility:** The current application behavior and existing tests must remain unchanged.

## 6. User Stories

- As an API consumer, I want a generated API reference so I can identify endpoints, inputs, and responses.
- As a developer, I want to regenerate the reference locally after an API change so it reflects the source before I submit a pull request.
- As a reviewer, I want a pull-request check to detect stale documentation so API changes are not merged unnoticed.
- As a documentation maintainer, I want manual documentation protected so automation does not overwrite the tutorial.
- As a developer, I want clear warnings and failures for uncertain or unsupported constructs so I can address gaps instead of trusting inaccurate documentation.

## 7. Acceptance Criteria

- **AC-01 — Existing endpoint:** Given the current source, generation documents `GET /greeting`, the optional `name` query parameter with default `World`, and the `Greeting` response fields `id` and `content` with their types.
- **AC-02 — Supported mappings:** Given test fixtures using the supported HTTP methods, class-level and method-level paths, and query, path, header, and body parameters, the generated entries reflect the definitions and determinable parameter details.
- **AC-03 — Response information:** Given fixtures with response status, media type, response type, and fields that can be determined from source, the generated reference reports those details accurately; details that cannot be determined are marked `unknown` with warnings.
- **AC-04 — Changes:** Given an added, modified, or deleted supported endpoint definition, regeneration updates the corresponding reference entries; validation of the previous reference exits nonzero.
- **AC-05 — Repeatability and match:** Given unchanged source and configuration, two generation runs produce byte-identical output, and validation of that output exits successfully.
- **AC-06 — Preservation:** Given existing manual documentation, generation and validation leave it byte-for-byte unchanged.
- **AC-07 — Missing or unsupported input:** A missing generated reference causes validation to fail. An unsupported endpoint construct produces an actionable diagnostic and causes validation to fail rather than being silently omitted.
- **AC-08 — Pull requests:** On a pull request targeting `main`, GitHub Actions runs the documentation check; stale or missing output and unsupported endpoint constructs fail the check without creating a commit.
- **AC-09 — Automated tests:** JUnit 5 tests exercise discovery, generated content, additions, modifications, deletions, deterministic output, manual-content preservation, missing or stale output, uncertainty, and unsupported constructs.
- **AC-10 — Existing behavior:** Existing application tests continue to pass, and the documentation tooling does not change the behavior of `GET /greeting`.

## 8. Assumptions

- The first release is limited to the Java application in `complete`; Kotlin and `initial` modules are not analyzed.
- `docs/api.md` is the proposed generated file location and may be confirmed during review.
- Spring mapping and parameter metadata available in Java source is the source of truth for this solution. Runtime configuration or behavior that cannot be established from that source is not guessed.
- Developers regenerate and commit the generated file themselves when the pull-request check detects drift.

## 9. Constraints

- Use Java, Spring Boot, Maven, and JUnit 5, with GitHub Actions integration.
- Analyze source without starting the application.
- Preserve manually maintained documentation and existing application behavior.
- During the requirements-gathering phase, do not implement application code, modify existing Java files, create `architecture.md`, or make commits.

## 10. Out of Scope

- Implementing the solution or changing application behavior during requirements gathering.
- Automatic commits or pull requests created by the documentation workflow.
- Analysis of the Kotlin or `initial` modules.
- Guaranteed inference of runtime-only behavior, every possible error response, or unsupported Spring constructs.
- Replacing or automatically rewriting the existing `README.adoc` tutorial.
