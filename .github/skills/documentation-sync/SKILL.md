---
name: documentation-sync
description: Generate or validate a managed API reference and diagnose documentation drift. Use when synchronizing or checking generated API documentation.
---

# Documentation synchronization

## Inputs

Identify the source scope, managed output, generation marker, documented
commands, and user's requested operation. Inspect existing output and manual
files before any write.

## Workflow

1. Review the project usage guide and independently check representative
   endpoint definitions against the generated reference.
2. For validation, run the documented check and capture its exit code,
   warnings, and missing, stale, unsafe, or unsupported diagnostics.
3. Only when generation is requested and authorized, run the documented
   generation command; review the managed-file diff and validate afterward.
4. Report changed endpoints, unknown details, warnings, failures, and any
   checks not performed. Use isolated fixtures for negative scenarios.

For this repository on Windows, from its root:

```powershell
.\complete\mvnw.cmd -f .\doc-sync\pom.xml -Pdoc-generate verify
.\complete\mvnw.cmd -f .\doc-sync\pom.xml -Pdoc-check verify
```

Use one profile at a time; for another project or platform, follow its own
documented commands.

## Output and safety

Return the operation, outcome, relevant diagnostics, and reference changes.
Keep manual documentation, including `README.adoc`, unchanged. Do not bypass
unmarked-file, symlink, or unsafe-path checks; use a trusted workspace because
concurrent path replacement is not fully protected. A validation command may
write Maven build artifacts even though it does not write documentation.
