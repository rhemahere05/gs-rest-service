# Automated API documentation

`doc-sync` is a standalone Java 17 Maven tool. It analyzes Java source under
`complete/src/main/java` without starting the application, and generates
`docs/api.md`. The reference describes declared source metadata, not necessarily
the routes or responses registered at runtime.

## Generate and validate

Set `JAVA_HOME` to a JDK 17 installation. From the repository root, use the
Maven wrapper. Both `verify` commands run the doc-sync JUnit tests before the
selected operation. Activate only one profile at a time.

Windows PowerShell:

```powershell
.\complete\mvnw.cmd -f .\doc-sync\pom.xml -Pdoc-generate verify
.\complete\mvnw.cmd -f .\doc-sync\pom.xml -Pdoc-check verify
```

Ubuntu:

```sh
./complete/mvnw -f ./doc-sync/pom.xml -Pdoc-generate verify
./complete/mvnw -f ./doc-sync/pom.xml -Pdoc-check verify
```

`doc-generate` creates or replaces the managed reference when its bytes change.
`doc-check` compares
its exact working-tree bytes with the expected output without writing it. A
missing, unmarked, unreadable, unsafe, or stale reference, analysis error, or
failed test causes a nonzero Maven exit. Warnings alone do not fail the build.

## Supported source

- `@RestController` classes and records with `@GetMapping`, `@PostMapping`, `@PutMapping`,
  `@PatchMapping`, `@DeleteMapping`, or `@RequestMapping` when the effective
  method is determinable and is one of those five methods.
- Supported class- and method-level paths, `value`/`path` aliases, arrays of
  paths or methods, and declared `consumes` and `produces` conditions.
- `@RequestParam`, `@PathVariable`, `@RequestHeader`, and `@RequestBody`,
  including supported defaults, `Optional`, unnamed maps, and simple implicit
  request parameters. Spring MVC request parameters can be query or form data.
- Declared return types, record and supported class fields, `@ResponseStatus`,
  and declared response media conditions where determinable.

Source-derived parameter names are identified and warned about because runtime
parameter-name metadata is not verified. Declared Java fields are not claimed
to be verified serialized properties. Negotiated media types and dynamic
response statuses may not be determinable. `ProblemDetail`, `ErrorResponse`,
`HttpEntity`, `ResponseEntity`, and their status-controlling subtypes are
reported with an unknown status when it cannot be established reliably.

## Warnings and unsupported constructs

An uncertain individual detail is rendered as `unknown` and produces a
source-located warning. `none` and `not applicable` are distinct from `unknown`.
Review warnings when changing an API; they do not prevent generation or checking.

Unsupported or ambiguous endpoint constructs produce errors and prevent a
successful result rather than being silently omitted. Examples include
unconstrained HTTP methods, mapping `params`, `headers`, or `version`
conditions, runtime-dependent paths, multiple mapping annotations on one
element, ambiguous duplicate method/path handlers, controller inheritance or
interfaces, custom composed mappings, and unsupported handler parameters.
Unresolved potentially mapping-bearing annotations and unsupported mapping
expressions also fail. The analyzer can conservatively reject types whose
external ancestry cannot be resolved.

## Developer workflow and limitations

1. Change the supported application source, then run `doc-generate`.
2. Review `docs/api.md` and the warnings, then run `doc-check`.
3. Include the updated reference with the source changes in your commit. The
   pull-request check validates the reference but never commits it.

`docs/api.md` is fully managed: manual edits to a marked file may be overwritten.
Keep manual content elsewhere. An existing unmarked file is never overwritten;
preserve or relocate it before generating. `README.adoc` is not a tool output.
The tool rejects detected links, reparse points, and non-regular managed paths,
and requires atomic replacement support. It also rejects detected links and
reparse points in the source tree and in the source root's ancestor paths.

Use a trusted workspace: path checks and replacement are not protected against
an attacker concurrently swapping path components between checks and file
operations, including source scanning and symbol resolution. Skipping replacement
when the reference is unchanged reduces writes but does not close this race.
Static analysis also cannot guarantee runtime registrations,
configuration-dependent routes, implicit HEAD/OPTIONS handling, arbitrary
external dependencies, or serialization customizations.
