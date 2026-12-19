---
applyTo: '**/src/test/**/*.java, **/*Test.java, **/*Tests.java'
---

# Java testing instructions

- Use JUnit 5 and cover relevant positive and negative scenarios.
- Author expected results independently of the implementation under test.
- Use isolated temporary directories for filesystem tests.
- Report skipped tests accurately; never count them as passed.
- Preserve existing application tests; do not remove or alter them without
  explicit approval.
