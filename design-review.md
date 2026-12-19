# Design Review: Automated Documentation Sync

## Review Summary

**Status: Conditionally approved for implementation planning.** The standalone, source-based design is suitable for the current Java 17 Spring Boot application and preserves its separation from the documentation tool. This is a design review, not evidence that the generator, tests, Maven profiles, or CI check exist or work.

The review identified no critical findings. High- and medium-severity findings have been addressed as design decisions in `architecture.md`; their implementation and verification remain open. The most important residual limitation is that static analysis cannot prove which endpoints and serialized responses exist under every runtime configuration.

Reviewed evidence: `requirements.md`, `architecture.md`, `complete\pom.xml`, `complete\build.gradle`, the three application classes, the existing controller tests, the Maven wrapper configuration, and `.github\workflows\continuous-integration-build.yml`. The existing test suite checks the default and supplied greeting content, but does not check the generated documentation or assert the response `id`.

## Identified Risks and Recommended Solutions

| ID | Severity | Finding and impact | Recommended solution and design disposition |
|---|---|---|---|
| DR-01 | High | Spring mapping conditions, aliases, class-level method conditions, and multiple handlers can change endpoint identity. Treating every mapping as a path/method pair without its conditions can publish an inaccurate or incomplete reference. | Apply Spring's version-appropriate combination rules, including method-set union and method-level `produces`/`consumes` overrides. Preserve supported conditions; fail with a source-located error when conditions, duplicate handlers, multiple annotations, or mapping identities cannot be represented safely. **Design updated; implementation unverified.** |
| DR-02 | High | Searching only for explicit parameter annotations misses Spring MVC's implicit simple request parameters. Unnamed maps, `Optional`, and source names without runtime parameter metadata also make naive extraction inaccurate. | Analyze supported implicit parameters or fail explicitly; handle aliases, defaults, `Optional`, unnamed maps, and body not-applicable fields. Label source-derived names and warn where runtime binding metadata cannot be established. **Design updated; implementation unverified.** |
| DR-03 | High | JavaParser's AST and symbol solver do not automatically provide Spring runtime semantics or the application's dependency classpath. Unresolved annotations, external types, composed mappings, or inherited handlers can otherwise be silently missed. | Use Java 17 parsing, a combined JDK/source/tool-classpath resolver, and a Spring Web tool dependency aligned with the application's Spring Boot dependency management. Fail on unresolved potentially mapping-bearing annotations or endpoint identities; warn for unknown response details. Document and test external dependency limitations. **Design updated; implementation unverified.** |
| DR-04 | High | Comparing generated output with output from the same extractor proves synchronization, not correctness. A shared discovery bug could make stale or missing API information pass validation. | Use independently authored expected fixtures and targeted tests of Spring semantics, including implicit parameters, conditions, and failure cases. Test the current endpoint separately. **Design updated; tests not yet implemented.** |
| DR-05 | Medium | A fixed LF renderer alone does not ensure byte-identical checkout on Windows: Git may convert line endings, causing false stale-documentation failures. | Generate UTF-8 with LF, add a narrowly scoped Git attribute enforcing LF for the generated reference, and test exact byte comparison on Windows and Ubuntu. **Design updated; attribute and tests pending implementation.** |
| DR-06 | Medium | Maven `exec:java` runs in Maven's JVM, and the standalone project does not automatically know the caller's repository root. Implicit working-directory assumptions, simultaneous profiles, or ignored failures could run the wrong operation or pass CI incorrectly. | Pass an absolute root derived from Maven's project base directory, validate the source root, reject both profiles being active, propagate errors, and exercise real Windows and Ubuntu commands and exit codes. **Design updated; commands not execution-verified.** |
| DR-07 | Medium | A marker check alone does not prevent an interrupted write or a symlinked target from damaging manual content. | Refuse unmarked targets and symlinks or reparse points in the managed path; use a same-directory temporary file and safe replacement, preserving the previous reference on failure. Validation writes no documentation. **Design updated; filesystem behavior requires tests.** |
| DR-08 | Medium | Java types are not necessarily serialized property schemas. Dynamic `ResponseEntity` statuses, media negotiation, Jackson settings, and external models can make a confident response description wrong. | Distinguish declared fields from verified serialized properties; document explicit status and media conditions when determinable, otherwise use `unknown` with a warning. Distinguish unknown from not applicable. **Design updated; extraction rules require fixture verification.** |
| DR-09 | Medium | The existing Actions workflow builds the application but has no documentation check; the Maven and Gradle builds cannot themselves establish that the generated reference is current. | Run the standalone Maven `doc-check` profile on pull requests to `main` with read-only repository permissions; keep existing builds and fail on stale, missing, unsupported, or test-failure results. Do not auto-commit. **Design updated; workflow not yet implemented.** |
| DR-10 | Low | The tool's Spring dependency version can drift from `complete\pom.xml`, changing the semantics used for extraction or symbol resolution. JavaParser support and Maven wrapper portability are also version-dependent. | Align with the application's Spring Boot dependency management, pin tool dependencies and plugins, check alignment as the application evolves, and verify Java 17 and wrapper commands on both supported operating systems. **Design updated; version selection and verification pending.** |
| DR-11 | Low | A source-only reference cannot guarantee detection of programmatic routes, runtime controller registration, conditional activation, or every serialization customization. | State the static-analysis scope prominently; warn on uncertain details and fail for detectable unsupported in-scope constructs. Do not claim runtime completeness. **Accepted scope limitation.** |

## Design Decisions

- Retain the approved standalone `doc-sync` Maven project; do not add a runtime dependency to `complete` or modify its application code.
- Use JavaParser and Symbol Solver for syntactic and resolvable source information, with explicit Spring semantic rules and conservative diagnostics. The libraries are suitable for the supported subset, but neither proves runtime behavior.
- Keep `docs\api.md` wholly generated and protect it with an exact marker and safe file handling. Keep `README.adoc` and other manually maintained files untouched.
- Use one deterministic renderer for generation and read-only comparison, supplemented by independently authored test expectations rather than treating comparison alone as a correctness proof.
- Supply the repository root explicitly through Maven, and run tests plus the read-only check in pull-request CI. Developers regenerate and commit the reference themselves.
- Treat the updated design as a specification to verify during implementation, not as proof that unsupported constructs or operating-system differences are already handled.

## Requirements Compliance

**Legend:** Designed = addressed by the reviewed architecture; not yet implemented or verified. The runtime limitations and implementation work noted above still apply.

| Requirement | Assessment |
|---|---|
| FR-01 | Designed: parse only the `complete` Java source without starting the application. |
| FR-02 | Designed: discover the five agreed mapping methods and class/method paths, with explicit failures for unsupported constructs. |
| FR-03 | Designed: extract supported request parameter details, including implicit-parameter safeguards and unknown values. |
| FR-04 | Designed: extract determinable response details and distinguish unknowns from known declarations. |
| FR-05 | Designed: render identifiable method/path entries in a separate managed Markdown reference. |
| FR-06 | Designed: Maven generation rebuilds the reference deterministically, including additions, changes, and removals. |
| FR-07 | Designed: generation targets only the marked reference; manual files are protected. |
| FR-08 | Designed: read-only byte comparison fails visibly for missing or stale output. |
| FR-09 | Designed: uncertain individual details warn; unsupported endpoint constructs produce source-located validation errors. Detection is bounded by the stated static-analysis scope. |
| FR-10 | Designed: pull-request CI runs tests and validation without committing changes. |
| FR-11 | Designed: a separate usage guide will explain commands, output, supported constructs, and diagnostics. |
| NFR-01 | Designed: standalone Java 17/Maven tool, with Spring dependency management aligned to `complete`. |
| NFR-02 | Designed: stable sorting, UTF-8/LF output, no volatile data, and managed checkout line endings. |
| NFR-03 | Designed: endpoint identity and source-located diagnostics are retained in the model. |
| NFR-04 | Designed: analysis, generation, and validation failures propagate to nonzero Maven results. |
| NFR-05 | Designed: focused JUnit 5 fixtures and integration checks; no numeric coverage threshold. |
| NFR-06 | Designed: the standalone tool leaves application behavior and existing tests unchanged. |

## Final Review Status

**Conditionally approved for implementation planning.** Resolve the remaining verification work through implementation and focused tests, including independently checked discovery semantics, failure propagation, file safety, and cross-platform Maven/CI execution. Runtime-only behavior and unsupported constructs remain documented limitations rather than verified coverage.

## References

- [Spring MVC request mapping reference](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-requestmapping.html)
- [Spring `RequestMapping` API](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/bind/annotation/RequestMapping.html)
- [Spring 7.0 request-method condition combination](https://docs.spring.io/spring-framework/docs/7.0.x/javadoc-api/org/springframework/web/servlet/mvc/condition/RequestMethodsRequestCondition.html)
- [Spring MVC `RequestParam` reference](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-methods/requestparam.html)
- [JavaParser project](https://github.com/javaparser/javaparser)
- [Maven Exec Plugin `exec:java`](https://www.mojohaus.org/exec-maven-plugin/java-mojo.html)
- [Git attributes and line endings](https://git-scm.com/docs/gitattributes)
