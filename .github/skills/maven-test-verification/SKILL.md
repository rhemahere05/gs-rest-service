---
name: maven-test-verification
description: Run relevant Maven and JUnit checks and report accurate test and documentation evidence. Use for Java test verification or regression reporting.
---

# Maven test verification

## Inputs

Identify the requested checks, project root, Maven wrapper or executable,
required JDK, test scope, and documentation-check command from the project.
If an environment or prerequisite is unavailable, report it.

## Workflow

1. Select the smallest relevant test commands and identify their side effects.
   Run authorized commands from the correct project directory.
2. Capture each command, exit code, test totals, failures, errors, and skips.
   Inspect test reports when the console output does not identify skipped tests.
3. When requested, run the project's documentation validation command and
   compare the generated reference with independent source expectations.
4. Report PASSED, FAILED, SKIPPED, and NOT VERIFIED separately, including
   platform, limitations, and whether evidence is current or historical.

For this repository on Windows, from its root:

```powershell
.\complete\mvnw.cmd --batch-mode --no-transfer-progress -f .\doc-sync\pom.xml -Pdoc-check verify
.\complete\mvnw.cmd --batch-mode --no-transfer-progress -f .\complete\pom.xml test
```

For other repositories or platforms, use their documented commands instead.

## Output and safety

Return commands, outcomes, counts, failure details, and unverified checks.
Validation does not modify documentation, but Maven may write build artifacts.
Do not count skipped tests as passed or claim a command ran when it did not.
Do not overwrite manual files or run destructive negative scenarios in the
working tree; use isolated fixtures.
