# Agentic SDLC Design Review

## Executive Summary

**Review scope:** `agentic-sdlc-requirements.md`, `agentic-sdlc-verification-report.md`,
`agentic-hooks-report.md`, `architecture.md`, all seven custom-agent definitions,
all four skills, repository-wide and scoped instructions, hook configuration,
hook implementation and fixture tests.

**Transition status:** The Architecture Assessment to Design Review transition
was explicitly approved. That approval does not accept any architecture or
runtime risk and does not establish that any AS-FR, AS-NFR, or AS-AC is met.

**Design-review status: BLOCKED / NOT READY FOR SIGN-OFF.** The repository
contains complete-looking static definitions and isolated synthetic hook tests,
but the selected runtime controls have not been independently exercised.

The primary blockers are:

1. Protected-file safety fail-closed behavior is not verified. The
   `preToolUse` timeout is explicitly documented as fail-open in
   `agentic-hooks-report.md`, and `hook.cjs` is not an independent host
   boundary. Failures, unavailable hooks, and host behavior can bypass the
   intended prompt.
2. VS Code Copilot discovery and runtime inclusion of agents, skills,
   instructions, and hooks are not verified.
3. Human approval for stage transitions and commit/push/PR/merge actions is
   defined in prompts and agent text, but no host approval control was
   independently demonstrated.
4. Manual handoff, action-specific approval context, automated handoff support,
   and isolated second-Java-project reuse are not verified.

Evidence classification:

- **Observed static evidence:** agent, skill, instruction, hook JSON, and source
  files structurally inspectable.
- **Observed synthetic evidence:** six isolated Node fixtures and selected
  frontmatter/path probes passed. Fixtures show script behavior only.
- **Observed session evidence:** the seven agents and four skills were invoked
  through this session's tools and read-only reviews passed. These calls did
  not verify VS Code discovery, lifecycle hooks, instruction inclusion,
  handoffs, or enforcement.
- **Actual target-runtime evidence:** NOT VERIFIED for VS Code Copilot,
  approval dialogs, real hook lifecycle events, or the fresh target workspace.

Preserved limitations: the historical verification reports 59 doc-sync tests
passed and 3 symlink tests SKIPPED, 2 application tests passed, while Ubuntu,
GitHub Actions, and platform-dependent behavior remain NOT VERIFIED. Three
symlink skips and unavailable evidence must not be presented as current passes.

## Findings and Severity

### AS-DR-01 — Protected-hook timeout and failures can bypass safety

- **Severity:** Critical
- **Description:** `preToolUse` is configured with `timeoutSec: 10` in
  `.github/hooks/agentic-sdlc.json`. The hooks report states that a command
  timeout falls through to normal permissions; it states that a pre-tool
  command-hook error denies the tool, while other hook failures can be
  non-blocking. The implementation also uses `ask`,
  `deny`, and `no-decision` decisions only when the script itself is reached
  and returns normally. It has no independently verified compensating control
  that blocks the protected action after timeout, malformed input, missing
  Node, an unavailable hook, or a host error. The YAML dependency is used by
  post-tool validation rather than the pre-tool decision.
- **Impact:** Protected `README.adoc`, application source/test trees,
  `doc-sync/src`, and `.github/hooks` edits or shell actions may proceed
  because the safety decision was not enforced. Commit, push, PR, and merge
  shell actions are only handled as general shell approval requests; direct
  or altered tool forms can produce `ask` or `no-decision` rather than a
  guaranteed deny. Safety is not fail-closed under the required AS-FR-05.
- **Recommended correction:** Before reliance, identify the supported host
  mechanism that guarantees fail-closed pre-tool and timeout handling.
  Independently test timeout, crash, invalid output, missing Node/dependency,
  disabled/unavailable hook, and host-denial scenarios in a fresh isolated
  VS Code workspace. Stop and block the protected action unless the host
  independently proves the block. Do not rely on model instructions or script
  fixtures as the compensating control.
- **Requirements:** AS-FR-05, AS-FR-11, AS-NFR-03, AS-NFR-05, AS-AC-05
- **Verification status:** NOT VERIFIED; blocked. Synthetic fixtures are
  evidence of script decisions only, not lifecycle or fail-closed enforcement.
- **Repository evidence:** `.github/hooks/agentic-sdlc.json`,
  `.github/hooks/hook.cjs` `preDecision()` and `main()`,
  `.github/hooks/test/hook.test.cjs`, `agentic-hooks-report.md` Security
  limitations, `agentic-sdlc-requirements.md` AS-FR-05/Section 7.

### AS-DR-02 — Host approval enforcement is not verified

- **Severity:** Critical
- **Description:** Every agent definition contains approval/checkpoint text,
  and repository instructions say to use host approval controls. The hook
  returns `ask`, but `ask` is a request, not evidence that a human denied or
  approved it or that the action is blocked. No commit/push/PR/merge or stage
  transition was exercised through the target host.
- **Impact:** An approval text or pre-tool prompt can be misunderstood as
  authorization or enforcement. The workflow may appear to have stage or
  action gates where there is no host-level control.
- **Recommended correction:** In an isolated representative workspace, test
  unapproved stage transitions and each unapproved commit, push, PR creation,
  and merge action; verify denial. Repeat with action-specific approval and
  verify only that one action proceeds. Identify the exact host control and
  unsupported/disabled behavior.
- **Requirements:** AS-FR-06, AS-FR-10, AS-FR-12, AS-NFR-03, AS-AC-06
- **Verification status:** NOT VERIFIED / BLOCKED.
- **Repository evidence:** `.github/copilot-instructions.md`; all seven
  `.github/agents/*.agent.md` approval sections; hook `SHELL` handling and
  `preDecision()` synthetic probes; verification report Section 8.

### AS-DR-03 — Manual handoffs have no runtime-proven context mechanism

- **Severity:** High
- **Description:** Agent definitions specify separate roles; the historical
  verification invoked them independently for read-only reviews. The
  requirements approve manual agent handoffs initially, but the repository
  does not prove a supported manual procedure that carries artifacts, open
  decisions, and approval status. The verification report's seven invocations
  were parallel, independent session calls, not a handoff chain.
- **Impact:** A receiving role may lack approved scope, unresolved decisions,
  prior findings, or stage-specific approval evidence. A user selection or
  artifact mention could be mistaken for an approved transition.
- **Recommended correction:** Define and demonstrate a manual handoff package:
  source artifacts, approved requirements/plan, open risks, acceptance status,
  exact previous approval, and target stage. Test that an unapproved transition
  is blocked and that a receiving role rejects absent context.
- **Requirements:** AS-FR-07, AS-FR-12, AS-AC-07, AS-AC-08
- **Verification status:** NOT VERIFIED.
- **Repository evidence:** agent required-input/completion sections;
  `agentic-sdlc-requirements.md` AS-FR-07/Sections 8 and 9;
  `agentic-sdlc-verification-report.md` Sections 2 and 6.

### AS-DR-04 — VS Code discovery and runtime inclusion are unverified

- **Severity:** High
- **Description:** Static checks show parseable seven-agent YAML, four skill
  frontmatter blocks, and three scoped instruction files. None of their target
  picker discovery or runtime inclusion was observed. The verification report
  also records that VS Code/Copilot configuration was not independently
  verified by this session.
- **Impact:** The framework may exist as files while remaining undiscoverable,
  unloaded, or unsupported in the target environment. No role or skill
  invocation can be claimed simply from file existence or session-tool loading.
- **Recommended correction:** In the target trusted VS Code workspace, record
  VS Code and Copilot versions, extension/account state, harness, permissions,
  and settings. Verify the agent picker, explicit skill invocation, repository
  instruction inclusion, matching/nonmatching scoped instructions, and hook
  lifecycle event execution.
- **Requirements:** AS-FR-01 through AS-FR-05, AS-FR-11, AS-NFR-06,
  AS-AC-01 through AS-AC-05
- **Verification status:** NOT VERIFIED.
- **Repository evidence:** `.github/agents/`, `.github/skills/`,
  `.github/instructions/`, `.github/copilot-instructions.md`, and
  `agentic-sdlc-verification-report.md` Sections 2–5.

### AS-DR-05 — Skill invocation and second-project reuse are not demonstrated

- **Severity:** High
- **Description:** Four skills were loaded through this session's skill tool,
  but no VS Code slash/menu invocation or per-agent skill-load event was
  observed. No isolated second Java Spring Boot project or fixture was tested.
  Most skill workflows are general, but repository-specific commands remain in
  `maven-test-verification` and `documentation-sync`, and the Spring API skill
  does not itself establish portability.
- **Impact:** AS-NFR-01 and AS-AC-03 cannot be signed off. A skill or role
  may depend on this repository's paths, artifacts, or build conventions.
- **Recommended correction:** Select an isolated second Java Spring Boot
  project and agreed skill. Confirm explicit invocation and specified output
  in both projects. Exercise all seven roles with project-neutral inputs.
  Remove or clearly scope repository-specific command examples.
- **Requirements:** AS-FR-02, AS-FR-01, AS-NFR-01, AS-NFR-02, AS-AC-03
- **Verification status:** NOT VERIFIED.
- **Repository evidence:** `.github/skills/*/SKILL.md`;
  `maven-test-verification` and `documentation-sync` repository command
  examples; verification report Section 3.

### AS-DR-06 — Agent responsibilities are clear but not an enforceable boundary

- **Severity:** High
- **Description:** The seven role definitions state tools, restrictions, and
  outputs; role names and responsibilities do not overlap materially. However,
  tool declarations and instructions are configuration text, not proof of host
  permission enforcement. Read-only invocations were performed through this
  session, and prohibited-tool attempts and permission behavior were not tested.
- **Impact:** A role may invoke an out-of-scope edit or consequential action
  if the host does not enforce declared tool permissions or approval.
- **Recommended correction:** Verify the target host honors each agent's tool
  list and denies forbidden tools/actions. Test a representative in-scope
  request for each role and, if supported, an out-of-scope attempt. Record
  unavailable tools as limitations.
- **Requirements:** AS-FR-01, AS-NFR-02, AS-NFR-03, AS-AC-02
- **Verification status:** PARTIALLY VERIFIED statically/session-only;
  target-runtime behavior NOT VERIFIED.
- **Repository evidence:** all `.github/agents/*.agent.md`;
  `agentic-sdlc-verification-report.md` Sections 2 and 6.

### AS-DR-07 — Instructions are evidence from static pattern matching, not runtime inclusion

- **Severity:** Medium
- **Description:** Repository-wide instructions and the Java, testing, and
  Markdown scoped instruction files exist. Static samples used Python
  `pathlib`, not the VS Code glob engine. Java/testing overlap is recognized,
  and no direct conflict was identified; runtime matching, precedence, and
  automatic inclusion/exclusion remain unknown.
- **Impact:** A matching file or role session may not receive the intended
  instructions, or overlapping instructions may be interpreted unpredictably.
- **Recommended correction:** Observe instruction inclusion on matching Java,
  test, Markdown, and nonmatching README.adoc/POM or source samples in a live
  VS Code session. Record inclusion/exclusion and conflict resolution.
- **Requirements:** AS-FR-03, AS-FR-04, AS-NFR-02, AS-AC-04
- **Verification status:** Static matching PASSED; target runtime NOT VERIFIED.
- **Repository evidence:** `.github/copilot-instructions.md`;
  `.github/instructions/java.instructions.md`,
  `testing.instructions.md`, `documentation.instructions.md`;
  verification report Section 4.

### AS-DR-08 — Post-tool validation and audit evidence are limited

- **Severity:** Medium
- **Description:** Synthetic fixture tests pass malformed agent/skill/
  instruction YAML and audit/error cases. Post-tool validation checks only
  selected frontmatter fields and cannot undo an edit. Audit logs are
  local, best-effort, mode 0600 for the opened file in this implementation,
  not tamper-proof, and their directory/file safety behavior depends on host
  filesystem conditions. Lifecycle execution was not observed.
- **Impact:** Configurations can remain invalid or be altered after an edit;
  validation and audit context can be lost or unavailable and must not be
  used as an approval or safety record.
- **Recommended correction:** Treat post-tool validation as diagnostic only.
  Add supported lifecycle tests and independent integrity/permissions policy
  review if audit evidence is required. Do not use `audit.jsonl` as the sole
  approval record.
- **Requirements:** AS-FR-05, AS-FR-09, AS-NFR-02, AS-NFR-05, AS-AC-05,
  AS-AC-09
- **Verification status:** Synthetic tests PASSED; runtime lifecycle NOT
  VERIFIED.
- **Repository evidence:** `hook.cjs` `validate()`, `audit()`, and
  `postToolUse` branch; `.github/hooks/test/hook.test.cjs`.

### AS-DR-09 — Historical platform and skipped-test uncertainty is preserved but not resolved

- **Severity:** Medium
- **Description:** Existing verification evidence is historical and the
  report explicitly labels 59 doc-sync tests passed, 3 symlink tests skipped,
  and 2 application tests passed. Ubuntu and actual GitHub Actions execution
  remain NOT VERIFIED.
- **Impact:** Release claims for Windows/Ubuntu, CI, and symlink/host
  replacement behavior would be unsupported.
- **Recommended correction:** Record fresh authorized executions by
  platform. Preserve current SKIPPED and NOT VERIFIED labels. Do not count
  historical skips or inaccessible CI evidence as passes.
- **Requirements:** AS-FR-09, AS-NFR-05, AS-AC-08, AS-AC-09
- **Verification status:** Historical evidence is not current execution;
  Ubuntu/Actions NOT VERIFIED.
- **Repository evidence:** `agentic-sdlc-requirements.md` Known limitations;
  `agentic-sdlc-verification-report.md` Sections 7 and 9.

### AS-DR-10 — The framework is not end-to-end demonstrated

- **Severity:** Medium
- **Description:** The existing session produced independent read-only
  reviews, but did not implement an approved plan, run Maven in the target
  workflow, create a second-project fixture, demonstrate all seven stages,
  or prepare a new PR description in that workflow. That historical demonstration
  did not record a complete sequence of stage approvals; the current transition
  to Design Review was separately approved, as noted in the executive summary.
- **Impact:** AS-AC-08 and the seven-stage demonstration cannot be accepted.
- **Recommended correction:** In an isolated representative workspace,
  execute Requirements through PR preparation with explicit approval before
  every transition. Run relevant Maven/JUnit checks, produce limitation-aware
  evidence, and stop before any real commit/PR unless separately approved.
- **Requirements:** AS-FR-12, AS-FR-06 through AS-FR-10, AS-NFR-04, AS-AC-08
- **Verification status:** NOT VERIFIED.
- **Repository evidence:** `agentic-sdlc-verification-report.md` Sections 6
  and 8; `agentic-sdlc-requirements.md` AS-AC-08.

## Recommended Corrections

1. **Establish host-enforced fail-closed safety** before using
   `preToolUse` as a protected-action control. Verify timeout, missing
   Node runtime, malformed response, disabled hook, and host unavailable cases.
2. **Verify action-specific host approvals** for every stage transition,
   commit, push, PR creation, and merge in a fresh trusted VS Code session.
3. **Demonstrate the manual handoff procedure** and preserve the exact prior
   approval status and outstanding decisions in the receiving role context.
4. **Record VS Code/Copilot runtime capabilities** and observe actual agent,
   skill, instruction, and hook behavior.
5. **Test one skill and all seven roles in an isolated second Java Spring
   Boot project** while avoiding capstone-specific paths.
6. **Keep post-tool validation and audits classified as diagnostics** until
   independent lifecycle and integrity evidence exists.
7. **Run or re-record platform and Maven evidence** in the target
   environment, preserving SKIPPED and NOT VERIFIED statuses.
8. **Preserve the approved scope/architecture boundary** and do not interpret
   the approved transition as acceptance of unresolved risks.

## Requirements Traceability

| Identifier | Design coverage | Evidence | Current status |
|---|---|---|---|
| AS-FR-01 | Seven agent definitions with role, tools, inputs, restrictions, approvals | `.github/agents/*.agent.md` | Static PASSED; behavior and enforcement NOT VERIFIED |
| AS-FR-02 | Four reusable skill definitions with purpose and workflow | `.github/skills/*/SKILL.md` | Session-loaded; VS Code invocation and portability NOT VERIFIED |
| AS-FR-03 | Repository-wide instruction file | `.github/copilot-instructions.md` | Static PASSED; runtime inclusion NOT VERIFIED |
| AS-FR-04 | Three scoped instruction files | `.github/instructions/*.instructions.md` | Static pattern samples PASSED; runtime inclusion NOT VERIFIED |
| AS-FR-05 | Hook configuration and pre/post/lifecycle implementation | `.github/hooks/agentic-sdlc.json`, `hook.cjs` | Synthetic fixtures PASSED; fail-closed runtime BLOCKED |
| AS-FR-06 | Agent/repository approval text | Agent and repository instruction approval sections | Prompt-level only; host enforcement NOT VERIFIED |
| AS-FR-07 | Manual handoff requested; no supported mechanism verified | Requirements and verification reports | NOT VERIFIED |
| AS-FR-08 | Agent artifact scopes and preservation text | Agent role instructions | Static design; this review created only the authorized design-review file |
| AS-FR-09 | Status language and historical evidence distinctions | Verification reports and skills | Static/historical evidence; fresh end-to-end execution NOT VERIFIED |
| AS-FR-10 | PR role and action-specific approval text | `.github/agents/pr.agent.md` | NOT VERIFIED; no action executed |
| AS-FR-11 | Capability documentation and open runtime decisions | Requirements/report/hook report | NOT VERIFIED target runtime |
| AS-FR-12 | Seven roles and stage approval requirement | Seven agent definitions and requirements | Demonstration NOT VERIFIED |
| AS-NFR-01 | General skill workflows, plus repository-specific examples | Four skills | Second-project reuse NOT VERIFIED |
| AS-NFR-02 | Explicit tools and independently editable text | Agent/skill/instruction files | Static maintainability; host enforcement NOT VERIFIED |
| AS-NFR-03 | Least-privilege text and host-control warning | Repository instructions, agent restrictions | Host boundary NOT VERIFIED |
| AS-NFR-04 | Traceability in reviews and reports | This review, existing SDLC artifacts | Partially demonstrated; uncertain evidence explicitly marked |
| AS-NFR-05 | Visible failure handling and status reporting | Hook script and reports | Synthetic failures passed; host fail-closed BLOCKED |
| AS-NFR-06 | VS Code with Copilot target | Requirements report | Target versions/configuration only partially observed |
| AS-AC-01 | Agent discovery | Verification report Section 2 | NOT VERIFIED |
| AS-AC-02 | Agent behavior and restrictions | Seven session read-only invocations | Partial/static; full behavior NOT VERIFIED |
| AS-AC-03 | Skill reuse and second-project role exercise | Skills/static session evidence | NOT VERIFIED |
| AS-AC-04 | Repository/scoped instruction inclusion | Static pattern samples | NOT VERIFIED at runtime |
| AS-AC-05 | Hook lifecycle, failures, timeout, and audit | Synthetic fixture suite | NOT VERIFIED; fail-closed blocked |
| AS-AC-06 | Stage/action approval enforcement | Agent and hook prompt text | NOT VERIFIED / blocked |
| AS-AC-07 | Manual handoff context | Independent session calls | NOT VERIFIED |
| AS-AC-08 | Full seven-stage isolated demonstration | No end-to-end run | NOT VERIFIED |
| AS-AC-09 | Status honesty for skipped/unverified evidence | Existing verification/report language | Historical reporting PASSED; future behavior NOT VERIFIED |

## Implementation Priorities

1. **P0 — Safety and approval:** verify an actual independent host
   fail-closed block and action/stage approval enforcement.
2. **P0 — Target runtime:** verify VS Code/Copilot discovery and lifecycle.
3. **P1 — Handoffs:** define and test manual context transfer and approval
   status before considering automation.
4. **P1 — Reuse:** test a second Java Spring Boot project and remove
   project-specific coupling.
5. **P1 — Instructions/hooks:** verify live inclusion/exclusion and lifecycle
   behavior, including failures.
6. **P2 — Demonstration:** run the isolated seven-stage workflow and fresh
   Maven/platform verification.
7. **P2 — Historical constraints:** preserve symlink, Ubuntu, and GitHub
   Actions limitations until independently refreshed.

## Final Design-Review Status

**STATUS: BLOCKED / NOT READY FOR UNCONDITIONAL SIGN-OFF.**

The design review distinguishes static/session/synthetic evidence from actual
target-runtime evidence. It has not accepted or verified unresolved risks.
The explicit approval to proceed from Architecture Assessment to Design Review
is recorded above and does not constitute acceptance of any finding or
unresolved architecture risk.

No actual hook lifecycle, host approval, manual handoff, second-project reuse,
or end-to-end stage demonstration is claimed. The preToolUse timeout fail-open
is a critical blocker and model instructions are not treated as an enforcement
boundary. Historical 59-pass/3-skip evidence and NOT VERIFIED platform results
remain preserved and clearly separated from current verification.

Human decision required:

- Accept the findings and outstanding risks; or
- Reject/return the design for correction; or
- Authorize a separate target-runtime verification exercise.
