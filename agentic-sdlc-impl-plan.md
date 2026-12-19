# Implementation Plan: Agentic SDLC Framework Corrections

**Status: APPROVED.** The user reviewed and approved this plan on 2026-12-19.
Approval does not authorize implementation or advancement to another SDLC
stage. No task or test below is represented as completed by this document.

## 1. Implementation Overview

Implement the corrections in `architecture.md` Section 13 against the approved
`agentic-sdlc-requirements.md` and the findings in
`agentic-sdlc-design-review.md`. Preserve the existing documentation-sync
application, application tests, `README.adoc`, and manually maintained
artifacts.

The design uses an independent host boundary, human-specific approvals,
manual handoffs, reusable role and skill definitions, project-specific
guidance, and supported Copilot hooks as diagnostics. Instructions, hook
outputs, local logs, and fixture results are not security boundaries. The
exact host mechanism, protected paths, and second project remain open
decisions; plan approval does not resolve them.

**Current readiness:** fail-closed host enforcement, actual VS Code hook
execution and approvals, agent and skill discovery in VS Code, instruction
inclusion, manual handoffs, and second-project reuse are **NOT VERIFIED**.
The framework remains **BLOCKED** for sign-off until the applicable
acceptance criteria are demonstrated. The hook report documents that a
`preToolUse` timeout falls through to normal permissions.

All paths below are proposed implementation scope, not permission to
overwrite existing files. Obtain explicit authorization before revising
existing artifacts, changing host or GitHub settings, or performing each
commit, push, PR creation, or merge. Preserve user changes. No such action
is authorized by plan approval.

## 2. Dependency-Ordered Tasks

| Task | Priority | Prerequisites | Outcome |
|---|---|---|---|
| T01 | P0 | None | Define independent controls, protected paths, CI candidates, and administrator responsibilities. |
| T02 | P0 | T01 | Improve supported hook diagnostics and test failure cases without claiming host enforcement. |
| T03 | P0 | T01 | Define action- and stage-specific approval evidence and supported gates. |
| T04 | P1 | T03 | Create a manual handoff template and align the seven agents. |
| T05 | P1 | T01 | Separate reusable behavior from project-specific settings. |
| T06 | P1 | T02, T04, T05 | Validate the resulting configurations and safe fixtures. |
| T07 | P0 | T01–T06 | Verify actual target-runtime behavior and independent controls. |
| T08 | P1 | T05, T06 | Validate reuse in an isolated second Spring Boot project; runtime acceptance also requires T07. |
| T09 | P1 | T03, T04, T07, T08 | Demonstrate all seven stages with approvals and recorded evidence. |

T01–T06 can produce design or fixture evidence without claiming runtime
enforcement. Their successful completion does not unblock protected actions
or turn simulated behavior into proof of host controls. T07–T09 require the
prerequisites and permissions described below; an unavailable prerequisite
must be reported rather than silently bypassed.

### T01 — Independent Safety Controls

- **Priority / dependencies:** P0; none.
- **Files:** Propose `agentic-sdlc-controls.md`; inspect
  `.github\workflows\documentation-check.yml`,
  `.github\workflows\continuous-integration-build.yml`, and
  `.github\workflows\dependabot-automerge.yml`. Do not change repository or
  host settings as part of the documentation task.
- **Activities:** Identify current, officially supported GitHub and VS Code
  controls and their prerequisites. Define restricted agent identity,
  read-only protected repository and Git metadata, protected parent paths and
  aliases, isolated writable output, separate human promotion, and credential
  and network limits. List administrator responsibilities for branch rules
  or rulesets, review, bypass permissions, and required CI checks; account for
  the existing Dependabot auto-merge workflow without assuming its behavior.
  Identify candidate checks from the existing workflow job definitions and
  confirm their actual GitHub check names before recommending them as required.
  Explain that server-side controls do not protect local files or prevent
  every local Git action.
- **Acceptance criteria:** A control matrix identifies protected resources,
  enforcement owner, required configuration, failure behavior, applicable
  checks, and independently verifiable evidence. It identifies unsupported
  or unavailable controls as blockers, and does not claim repository settings
  are active without administrator or read-only API evidence.
- **Test approach:** Review proposed controls against current official
  documentation and inspect job definitions. Plan isolated allow/deny and
  parent-replacement tests; do not make real repository or OS changes without
  separate authorization.
- **Related requirements:** AS-FR-05/06/09/11, AS-NFR-03/05/06,
  AS-AC-05/06/09; AS-DR-01/02.
- **Expected evidence:** Control matrix, documented administrator steps,
  sources and version/date, candidate check names, open decisions, and
  **NOT VERIFIED** status for unobserved configuration.

### T02 — Hook Failure Handling

- **Priority / dependencies:** P0; T01.
- **Files:** `.github\hooks\agentic-sdlc.json` and `hook.cjs` if supported
  changes are justified; new focused fixtures under `.github\hooks\test\`;
  hook documentation in the T01 controls document. Preserve existing tests.
- **Activities:** Verify supported target hook events and output behavior.
  Improve explicit error reporting for supported cases and keep protected or
  uncertain actions conservative. Document timeout, missing runtime, malformed
  event or response, failed validation, and unavailable-hook behavior. A hook
  timeout falling through to host permissions cannot be fixed by claiming that
  the hook itself enforces fail-closed behavior; rely on the independent host
  boundary. Treat post-edit validation and audit as advisory.
- **Acceptance criteria:** Supported script failures produce actionable
  non-success diagnostics; non-safety failures are visibly reported.
  Protected, uncertain, allowed, and denied fixture outcomes are explicit.
  The documentation distinguishes fixture results from actual host behavior
  and leaves fail-closed enforcement blocked until T07.
- **Test approach:** Use isolated temporary fixtures for malformed input,
  protected and unresolved paths, missing dependencies, audit failure, and
  process timeout. Never execute destructive fixture command strings.
  Separately test actual hook lifecycle and host timeout handling in T07.
- **Related requirements:** AS-FR-05/09/11, AS-NFR-03/05/06, AS-AC-05/09;
  AS-DR-01/04/08.
- **Expected evidence:** Commands, exit codes, fixture outcomes and skips,
  explicit timeout limitations, and target-runtime status.

### T03 — Human Approval Checkpoints

- **Priority / dependencies:** P0; T01.
- **Files:** Propose `agentic-sdlc-approval-process.md`; update
  `.github\copilot-instructions.md` and scoped instructions only where
  directly needed; add new isolated approval fixtures if an executable
  validator is authorized.
- **Activities:** Specify every stage transition and separate commit, push,
  PR-creation, and merge approvals. Record approver, decision, specific
  transition or action, scope, relevant artifact versions, and evidence.
  Define how a receiving role stops when approval is absent, denied, stale,
  or applies to a different action. Identify any supported host control that
  can technically mediate the action; treat model instructions and records
  as procedural, not enforcement.
- **Acceptance criteria:** The process covers every stage and each listed
  Git action, and a specific approval is not reused as a blanket approval.
  Missing, denied, stale, and mismatched approval cases result in a procedural
  stop. Technical prevention is claimed only after independent host testing;
  if unsupported, AS-AC-06 remains **BLOCKED**.
- **Test approach:** Exercise approved and unapproved examples in isolated
  fixtures, including an approval for a different action. If an enforceable
  host mechanism is available, test it separately under T07.
- **Related requirements:** AS-FR-06/10/12, AS-NFR-03/04/05, AS-AC-06/09;
  AS-DR-02.
- **Expected evidence:** Approval process, sample decisions and fixture
  outcomes, host-control identification, and outstanding blockers.

### T04 — Agent Handoff Mechanism

- **Priority / dependencies:** P1; T03.
- **Files:** Propose `agentic-sdlc-handoff-template.md`; update all seven
  `.github\agents\*.agent.md` definitions; add new isolated template
  validation fixtures if an executable validator is authorized.
- **Activities:** Define a manual packet with current and next stage/agent,
  task scope, completed artifacts and versions, test commands and outcomes,
  skipped and unverified evidence, open risks and decisions, and specific
  approval status. Make each role request or supply the packet as appropriate.
  Do not require automated handoffs unless the host supports and separately
  verifies them.
- **Acceptance criteria:** All seven agents reference the shared template
  without losing their role boundaries. A complete packet contains every
  required field; missing evidence or approval is visible and does not imply
  authorization. Actual transfer remains **NOT VERIFIED** until observed.
- **Test approach:** Validate complete and incomplete sample packets and
  check all seven references and required sections. Perform a real manual
  receiving-role handoff under T07; fixture validation is not a host gate.
- **Related requirements:** AS-FR-01/06–08/12, AS-NFR-02/04, AS-AC-02/07;
  AS-DR-03/06.
- **Expected evidence:** Template, seven agent diffs, fixture results, and
  later target-runtime handoff evidence or blocker.

### T05 — Framework Reusability

- **Priority / dependencies:** P1; T01.
- **Files:** Propose `agentic-sdlc-project-profile.md` for this project;
  update relevant `.github\skills\*\SKILL.md`, agent instructions, and
  project-specific hook guidance as needed.
- **Activities:** Separate project-neutral workflows from the capstone's
  paths, protected-file policies, artifact locations, and Maven commands.
  Define the profile's ownership, validation, and use without inventing
  Copilot configuration fields or blindly executing profile-supplied commands.
  Do not let an untrusted profile weaken the independent host boundary.
  Identify a suitable isolated second Java Spring Boot project and skill for
  human selection; use that project's own commands.
- **Acceptance criteria:** Reusable role and skill instructions do not require
  capstone-specific paths; this project's commands and limitations are
  explicitly scoped. The profile states its assumptions and is not presented
  as a supported Copilot schema unless verified. Portability is not claimed
  until T08.
- **Test approach:** Inspect references and exercise profile and skill
  examples against isolated representative paths; check missing or invalid
  settings are reported rather than silently defaulted.
- **Related requirements:** AS-FR-01/02/05/11, AS-NFR-01/02/03/06,
  AS-AC-03; AS-DR-05.
- **Expected evidence:** Project profile, scoped configuration diffs, reference
  checks, selected second-project proposal, and unresolved portability status.

### T06 — Configuration Validation

- **Priority / dependencies:** P1; T02, T04, T05.
- **Files:** New `.github\hooks\test\` fixtures and, only if needed,
  `.github\hooks\hook.cjs`; relevant configuration documentation. Avoid
  modifying existing application tests.
- **Activities:** Validate all seven agent definitions, four `SKILL.md`
  files, scoped instruction frontmatter and `applyTo` patterns, and hook
  JSON/command references against the target's documented supported format.
  Check template and project-profile references. Reuse existing Node/YAML
  tooling; add dependencies only if justified and separately approved.
- **Acceptance criteria:** Valid configurations pass; malformed YAML/JSON,
  missing required fields or references, and invalid scoped patterns produce
  clear failures in focused fixtures. State which schema checks are partial;
  static validation does not establish runtime discovery or enforcement.
- **Test approach:** Run the smallest relevant existing hook test command,
  `npm --prefix .github\hooks test`, plus new isolated positive and negative
  fixtures. Capture command, exit code, totals, failures, and skips.
- **Related requirements:** AS-FR-01–05/09/11, AS-NFR-02/05/06,
  AS-AC-01/04/05/09; AS-DR-04/07/08.
- **Expected evidence:** Configuration inventory, validation scope, command
  output and fixture results, and explicit unverified runtime limitations.

### T07 — Runtime Verification

- **Priority / dependencies:** P0; T01–T06; an independently configured
  isolated host and explicitly authorized test scope are additional gates.
- **Files:** Create `agentic-sdlc-implementation-report.md` for actual
  results; store transient fixtures and evidence outside the protected
  repository. Revise any existing report only with explicit authorization.
- **Activities:** Record target VS Code/Copilot versions, harness, trust,
  account capabilities, applicable permissions, and independently controlled
  host boundary. Observe selection and representative in-scope behavior of
  all seven agents; explicitly invoke the agreed skill; observe matching and
  nonmatching instructions and actual supported hook events. Test manual
  handoff, role restrictions, stage/action approvals, and independent denial
  when the hook times out, fails, is unavailable, or returns invalid data.
  Check non-safety failure reporting. Use a separately authorized isolated
  environment and verify protected target contents remain unchanged.
- **Acceptance criteria:** Capture observable evidence for AS-AC-01/02/04–07,
  including host-enforced denial without approval and action-specific approval.
  Do not count synthetic hook input, a prompt, or an agent's assertion as
  actual lifecycle execution or enforcement. If any necessary control or
  observation is unavailable, report the relevant criterion **BLOCKED** or
  **NOT VERIFIED**, not passed.
- **Test approach:** Run safe target-runtime positive and negative cases;
  compare before/after protected fixture content and record exact host
  decisions. Simulated Git/PR operations are only simulation evidence.
  Real Git actions, repository settings, and PR exercises require separate
  explicit action-specific authorization and an isolated target.
- **Related requirements:** AS-FR-01–07/09–11, AS-NFR-03/05/06,
  AS-AC-01/02/04–07/09; AS-DR-01–04/06–08.
- **Expected evidence:** Implementation report with environment, steps,
  commands, actual outcomes, administrator setup, skips, and blockers.

### T08 — Second-Project Validation

- **Priority / dependencies:** P1; T05 and T06; full runtime acceptance
  additionally depends on T07 and a human-selected isolated project.
- **Files:** Use an isolated second Java Spring Boot project and external
  test evidence; record outcomes in `agentic-sdlc-implementation-report.md`.
  Do not modify another project without its owner's authorization.
- **Activities:** Apply reusable definitions and a separately validated
  project profile; explicitly invoke an agreed skill in the capstone and
  second project and exercise all seven roles in the second. Use that
  project's own paths, build, and test commands.
- **Acceptance criteria:** Each role can perform a representative task and
  the agreed skill produces its specified output in both contexts without
  capstone-specific paths. Record both structural and actual target-runtime
  results separately; AS-AC-03 is **NOT VERIFIED** without both.
- **Test approach:** Inspect copied configuration and references, perform
  authorized representative tasks, and run only relevant tests in the
  isolated project. Record missing tools and unsupported features.
- **Related requirements:** AS-FR-01/02/09, AS-NFR-01/02/06, AS-AC-03/09;
  AS-DR-05.
- **Expected evidence:** Selected project identity and isolation, profile,
  role/skill inputs and outputs, command results, and deviations.

### T09 — End-to-End SDLC Demonstration

- **Priority / dependencies:** P1; T03, T04, T07, T08.
- **Files:** Isolated demonstration artifacts and
  `agentic-sdlc-implementation-report.md`; preserve existing reports unless
  separately authorized to revise them.
- **Activities:** Exercise Requirements, Architect, Design Review,
  Implementation, Code Review, Verification, and PR preparation. Obtain and
  record each stage-specific transition approval; use the manual handoff
  packet, an approved implementation plan, relevant test execution, and a
  PR description with limitations. Record automated handoffs only if
  supported and actually observed.
- **Acceptance criteria:** All seven stages have inputs, outputs, traceable
  evidence, decisions, and approvals for each transition. Results distinguish
  passed, failed, skipped, and not-verified checks. PR preparation does not
  itself create or merge a PR.
- **Test approach:** Perform the authorized isolated workflow and compare
  the resulting records with AS-AC-07–09. No actual commit, push, PR, or
  merge without separate action-specific authorization.
- **Related requirements:** AS-FR-06–10/12, AS-NFR-04/05, AS-AC-07–09;
  AS-DR-03/09/10.
- **Expected evidence:** Stage-by-stage handoff packets, approvals, artifact
  references, test results, prepared PR description, and limitations.

## 3. Blocked Tasks and Open Decisions

- **T01/T07:** The exact host controls, protected paths, target Copilot
  harness and permissions, repository administrator, and required CI check
  names need selection and verification. GitHub branch protection and
  required checks are **NOT VERIFIED**. Administrator or OS configuration
  requires separate authorization.
- **T07:** Actual VS Code lifecycle execution, fail-closed protection, and
  enforcement of every stage and Git-action approval are **NOT VERIFIED**.
  AS-AC-05/06 remain **BLOCKED** if the host cannot independently enforce
  the required protection. A manually followed instruction is not proof of
  a technical gate.
- **T08:** The second Java Spring Boot project, its owner authorization, and
  the agreed skill have not been selected. Full reuse verification also
  depends on target-runtime evidence.
- **T09:** The full demonstration depends on the preceding verified controls,
  separately approved stage transitions, and
  available test environments. A real branch or PR remains an open decision
  and always requires separate authorization.

## 4. Requirements Traceability

| Requirements | Planned tasks |
|---|---|
| AS-FR-01/02, AS-NFR-01/02 | T04–T08 |
| AS-FR-03/04, AS-NFR-06 | T03, T06, T07 |
| AS-FR-05/11, AS-NFR-03/05 | T01, T02, T05–T07 |
| AS-FR-06/07/10/12, AS-NFR-04 | T03, T04, T07, T09 |
| AS-FR-08/09 | T04, T06–T09 |
| AS-AC-01/02/04 | T06, T07 |
| AS-AC-03 | T05, T06, T08; T07 for runtime evidence |
| AS-AC-05/06 | T01–T03, T06, T07 |
| AS-AC-07/08/09 | T03, T04, T06–T09 |

This mapping is planned coverage, not a claim that the requirements or
acceptance criteria currently pass.

## 5. Risk Mitigation

- **Hook failure or bypass:** Maintain a separately administered host
  boundary; stop protected actions if its enforcement cannot be demonstrated.
  Test timeout, invalid data, missing components, parent replacement, and
  alternate paths in isolated fixtures.
- **Approval bypass:** Scope human approvals to a single transition or Git
  action. Treat records as procedural until the host independently mediates
  and verifies the gate.
- **Unsafe project settings:** Validate project-profile paths and commands;
  do not let project-controlled content grant permissions or bypass protected
  paths. Run only explicitly authorized commands.
- **Repository administration:** Document actual permissions, rules,
  check names, and bypasses only from authorized evidence. Do not equate
  a workflow file with an active required check.
- **Reporting and portability:** Separate static checks, synthetic fixtures,
  session invocations, and actual VS Code evidence. Preserve the historical
  three skipped symlink tests and mark Ubuntu and GitHub Actions **NOT VERIFIED**
  until independently verified.

## 6. Verification Strategy

1. After implementation authorization, run targeted configuration, approval,
   handoff, protected-path, and hook failure fixtures with the existing Node
   test runner. Use isolated temporary directories and record skips and exits.
2. Verify supported behavior in the actual target VS Code/Copilot session,
   including observable agent and skill loading, instruction inclusion, hooks,
   host permissions, denial, and action-specific approval.
3. Perform the second-project test and the seven-stage isolated demonstration
   only when prerequisites and human approvals are available.
4. Record each command, environment, actual output, status, and evidence in
   `agentic-sdlc-implementation-report.md`. Report **PASSED**, **FAILED**,
   **SKIPPED**, and **NOT VERIFIED** separately; use **BLOCKED** for work
   prevented by missing prerequisites. Do not invent CI or platform results.

## 7. Completion Criteria

- T01–T09 have documented results or explicit blockers, and all required
  AS-AC-01–09 checks have current, traceable evidence.
- Independent host safety and approval enforcement have actually been tested;
  otherwise the framework remains **BLOCKED / NOT READY FOR SIGN-OFF**.
- Manual handoffs, second-project reuse, and all seven stages are demonstrated
  with recorded human approvals and relevant test evidence.
- Administrator-only controls and unverified GitHub settings are clearly
  identified. No real Git action is taken without action-specific approval.
- Application source, existing application tests, and `README.adoc` remain
  unchanged. The implementation report lists modified files, tests, results,
  administrator setup, runtime limitations, and remaining blockers.
- The human reviews and approves the plan and each subsequent stage or
  consequential action separately.
