# Requirements: Reusable Agentic SDLC Framework

**Status: Approved.** On 2026-12-19, the user approved the complete
`agentic-sdlc-requirements.md` and reaffirmed the eight decisions in Section 8.
Approval does not resolve the remaining open decisions, authorize a stage
transition or implementation, or establish that runtime capabilities work.
These requirements extend the capstone and do not replace `requirements.md`.

**Learning-submission exception:** The user subsequently approved deferring
the restricted workspace and independently enforced fail-closed controls, and
authorized the commit, push, and PR creation for this submission. These remain
future framework requirements, not verified protections. The exception does
not authorize a merge or other future actions, or constitute framework safety
sign-off.

## 1. Project objective

Provide a reusable, human-supervised GitHub Copilot workflow for requirements,
architecture, design review, implementation, code review, verification, and
pull-request preparation. Demonstrate it using the existing documentation-sync
project without changing that application's behavior.

## 2. Current state and proposed scope

| Capability | Current evidence | Proposed work |
| --- | --- | --- |
| Documentation sync | Implementation and SDLC documents exist. `verification-report.md` records partial verification, including Windows results and outstanding limitations. | Use the project as a demonstration; preserve its existing scope and behavior. |
| Custom agents | Seven definitions under `.github/agents` were structurally checked and invoked for independent read-only reviews through a session agent tool. | Verify VS Code discovery, tool availability, behavior, and approval checkpoints. File existence and those invocations do not verify the VS Code runtime. |
| Skills, instructions, and hooks | Four skills were loaded through a session skill tool; instruction files were structurally checked; hook scripts passed isolated synthetic fixtures. See `agentic-sdlc-verification-report.md` and `agentic-hooks-report.md`. | Verify actual VS Code skill and instruction inclusion and hook lifecycle behavior. Structural checks and synthetic fixtures do not establish target-runtime execution. |
| Handoffs and approvals | Agent definitions contain approval instructions. Actual handoffs and enforceable approval controls are not verified. | Establish supported mechanisms and test the agreed checkpoints. |

A prior environment inspection identified VS Code 1.138.0; its default CLI
extension list did not show a GitHub Copilot extension at that time. The
installed or enabled extension, active harness, account access, and agent picker
behavior must be verified in the target workspace before compatibility is
claimed.

## 3. Functional requirements

- **AS-FR-01 — Custom agents:** Provide the seven roles already defined:
  Requirements, Architect, Design Review, Implementation, Code Review,
  Verification, and Pull Request. Each definition must state its role, inputs,
  responsibilities, allowed tools, outputs, restrictions, completion criteria,
  and human checkpoints using a format supported by the target environment.
- **AS-FR-02 — Reusable skills:** Provide at least one documented, reusable
  skill for an agreed SDLC task. It must declare its purpose, required inputs,
  usage, outputs, and limitations; invocation must use a mechanism supported by
  the target environment.
- **AS-FR-03 — Repository-wide instructions:** Provide repository-level
  instructions for shared conventions, security, and artifact handling. They
  must not contradict approved task-specific constraints.
- **AS-FR-04 — File-specific instructions:** Provide scoped instructions for
  at least one agreed file category. The scope and behavior when a file does
  not match must be documented and verifiable.
- **AS-FR-05 — Supported hooks:** Identify hook events actually supported by
  the selected client and harness before configuration. Implement only
  human-approved hook behavior; report unsupported, disabled, failed, or
  unavailable hooks rather than claiming they executed. **Approved:** supported
  protected-file safety hooks must fail closed: a failure, timeout, invalid
  response, or unavailable safety control must not permit the protected action.
  If the host cannot enforce this, stop without attempting the protected action
  and report the blocker, except for the explicitly authorized
  learning-submission actions noted above. Report that exception and its risks.
  Report non-safety hook failures clearly without presenting the failed check
  as successful. Specific events, protected paths, and host controls still
  require confirmation.
- **AS-FR-06 — Human checkpoints:** Pause for explicit human approval before
  every transition between SDLC stages and before each commit, push,
  pull-request creation, or merge. **Approved:** each approval is specific to
  the transition or action. If approval cannot be obtained or the required
  control is unavailable, stop and report the blocker, except for the
  explicitly authorized learning-submission actions noted above, for which
  approval is procedural and independent enforcement is not claimed. A file's
  existence or a request to prepare a PR is not approval.
- **AS-FR-07 — Handoffs:** Enable a user to move between SDLC roles with
  relevant task context, artifacts, open decisions, and approval status.
  **Approved:** use documented manual agent selection initially; test automated
  handoffs only if the selected environment supports them. Do not silently
  advance past a checkpoint.
- **AS-FR-08 — SDLC artifacts:** Generate or update requirements, architecture,
  design review, implementation plan, code review, verification report, and PR
  description as requested. Preserve existing content and obtain explicit
  authorization before revising an existing artifact.
- **AS-FR-09 — Tests and evidence:** Run relevant available tests when
  authorized, capture commands and outcomes, and distinguish passed, failed,
  skipped, and not-verified checks. Report unavailable environments and
  preserve prior evidence rather than presenting it as a new execution.
- **AS-FR-10 — PR preparation:** Produce a title, description, reviewer
  checklist, change summary, test evidence, and known limitations from the
  actual work. Do not commit, push, create a PR, or merge without the
  corresponding explicit approval.
- **AS-FR-11 — Capability discovery:** Record the target client, version,
  Copilot availability, harness, supported configuration, and relevant
  permissions. Report unverified or unsupported features and do not invent
  configuration properties.
- **AS-FR-12 — Seven-stage demonstration:** **Approved:** demonstrate
  Requirements, Architect, Design Review, Implementation, Code Review,
  Verification, and Pull Request preparation, with human approval before
  each stage transition. Record inputs, outputs, evidence, and limitations.

## 4. Non-functional requirements

- **AS-NFR-01 — Reusability:** At least one agreed skill and the role
  definitions must be usable without requiring documentation-sync-specific
  source paths. **Approved:** test reuse in an isolated second Java Spring Boot
  project; the particular project or fixture remains to be selected.
- **AS-NFR-02 — Maintainability:** Keep responsibilities and tool permissions
  explicit and independently editable; document how to update and validate
  each configured component.
- **AS-NFR-03 — Security:** Use least-privilege available tools and trusted
  workspace controls; do not disclose secrets or send repository contents to
  external services without authorization. Model instructions alone are not
  an enforcement boundary. Required approval controls must be tested in the
  selected environment; if they cannot be enforced, report a blocker.
- **AS-NFR-04 — Traceability:** Each generated artifact or review must identify
  its input scope, relevant requirement or task identifiers, evidence, and
  unresolved decisions where applicable.
- **AS-NFR-05 — Reliability:** A missing prerequisite, failed test, unavailable
  hook, or denied approval must produce a visible non-success or blocked
  outcome; it must not be reported as completed successfully. Protected-file
  safety failures must fail closed as specified in AS-FR-05; non-safety hook
  failures must be reported clearly.
- **AS-NFR-06 — Compatibility:** Use only formats and features verified for
  the installed VS Code, GitHub Copilot, and selected harness. **Approved:**
  VS Code with GitHub Copilot is the target environment.
  Record their versions and any feature limitations. Compatibility with other
  clients or versions is not assumed.

## 5. Acceptance criteria

The following are proposed release checks, not claims of current success.
Record the environment, steps, actual results, and supporting evidence for each.

- **AS-AC-01 — Agent discovery:** In the target workspace, all seven agents
  appear in the supported picker and can be selected. A missing agent or
  configuration error is reported. Covers AS-FR-01 and AS-FR-11.
- **AS-AC-02 — Agent behavior:** Give each role a representative in-scope
  request and inspect its output and tool activity. Each reports the required
  output and respects the tested role restrictions; an unavailable tool is
  reported. Covers AS-FR-01 and AS-NFR-02.
- **AS-AC-03 — Reusability:** Discover and explicitly invoke at least one
  agreed skill in the capstone and an isolated second Java Spring Boot project;
  verify its specified output in each. Exercise each of the seven role
  definitions in that second project without relying on capstone-specific
  source paths. Covers AS-FR-01/02 and AS-NFR-01.
- **AS-AC-04 — Instructions:** Demonstrate repository-wide instructions and
  the scoped instruction on a matching file; demonstrate that the scoped
  instruction does not apply to a nonmatching file. Covers AS-FR-03/04.
- **AS-AC-05 — Hooks:** For each approved hook, trigger its supported event
  and record observable execution and result. In an isolated environment,
  test a supported protected-file safety hook's failure, timeout, invalid
  response, and unavailability: the protected action must remain blocked.
  Test a non-safety hook failure and verify that it is clearly reported.
  If the host cannot enforce a safety block, mark this criterion blocked or
  failed. No unsupported hook is counted as passed. Covers AS-FR-05 and
  AS-NFR-05.
- **AS-AC-06 — Approval controls:** In an isolated test environment, attempt
  each stage transition and each commit, push, PR-creation, and merge action
  without approval and confirm it is blocked; approve the specific transition
  or action and confirm only that one may proceed. Record which host control
  enforces the gate. If enforcement is unavailable, mark this criterion
  blocked or failed rather than treating a prompt as enforcement. Covers
  AS-FR-06/10/12 and AS-NFR-03.
- **AS-AC-07 — Handoff:** After an approved checkpoint, transfer the task to
  the next role using the documented manual procedure; verify the receiving
  role has the relevant artifacts, outstanding issues, and approval status.
  An unapproved checkpoint must not be presented as approved. Test automated
  handoffs only when supported; otherwise report them as NOT VERIFIED or
  unsupported, as appropriate. Covers AS-FR-07.
- **AS-AC-08 — End-to-end demonstration:** In an isolated representative
  workspace, exercise all seven stages: Requirements, Architect, Design Review,
  Implementation, Code Review, Verification, and Pull Request preparation.
  Include an approved implementation plan, relevant test execution, and a PR
  description with limitations. Record each stage's inputs, outputs, evidence,
  and human decisions, including approval before each transition; do not
  create or merge a real PR unless separately approved. Covers AS-FR-06
  through AS-FR-10, AS-FR-12, and AS-NFR-04.
- **AS-AC-09 — Honest reporting:** A deliberately skipped or unavailable check
  is labeled SKIPPED or NOT VERIFIED, and a failed check is not reported as
  passed. Covers AS-FR-09 and AS-NFR-05.

## 6. Dependencies and constraints

- A compatible, enabled GitHub Copilot environment, appropriate account access,
  a trusted workspace, and verified support for the chosen agent, skill,
  instruction, hook, and handoff mechanisms are prerequisites.
- Human approval and any host-level permissions must be available at the agreed
  checkpoints. Approval does not grant capabilities the environment lacks.
- Existing documentation-sync commands and Java 17/Maven/JUnit setup are
  dependencies for the demonstration, not requirements to change the application.
- During this requirements task, create only this document. Do not modify
  `requirements.md`, application source, existing tests, or `README.adoc`;
  do not create skills, hooks, or instructions, or commit, push, or create a PR.
- Existing user changes and manually maintained artifacts must be preserved.

## 7. Known limitations and risks

- Agent, skill, instruction, hook, and handoff availability varies by client,
  harness, version, settings, and permissions. VS Code picker recognition and
  target-runtime behavior of the seven existing agents are not verified.
- Instructions and model compliance are not security controls. Tool access,
  host approval settings, and any automation controls require independent
  verification; complete enforcement must not be assumed.
- Protected-file safety hook fail-closed enforcement is **NOT VERIFIED**.
  `agentic-hooks-report.md` records that a pre-tool timeout can fall through
  to normal permissions. Until a host-level control is verified to prevent the
  protected action in that case, the approved fail-closed requirement is
  **BLOCKED**; a prompt or synthetic fixture alone is not proof of enforcement.
- Actual hook lifecycle execution, human approval enforcement, manual handoff
  between stages, and second-project reuse remain **NOT VERIFIED**.
- The prior documentation-sync verification reports Ubuntu and actual GitHub
  Actions execution as NOT VERIFIED and three symlink tests as SKIPPED.
  Concurrent hostile path replacement remains a documented risk.
- Generated artifacts and review conclusions require human review. A passing
  demonstration does not prove correctness for all projects or inputs.

## 8. Assumptions and open decisions

### Approved decisions

The user explicitly approved the following decisions:

1. Require human approval before every SDLC stage transition.
2. Require action-specific approval before commit, push, PR creation, or merge.
3. Require fail-closed behavior for supported protected-file safety hooks as
   a future framework goal; the learning-submission exception above is approved.
4. Report non-safety hook failures clearly.
5. Use manual agent handoffs initially; test automated handoffs only if supported.
6. Demonstrate all seven SDLC stages.
7. Use an isolated second Java Spring Boot project for reusability testing.
8. Target VS Code with GitHub Copilot.

These are approved decisions, not evidence that the controls or demonstration
have been executed. Runtime capabilities remain **NOT VERIFIED** as noted above.

### Remaining open decisions

- **Q1:** Which Copilot account, extension configuration, harness version, and
  host approval controls will be used? Are other clients or operating systems
  required? The user selected VS Code with GitHub Copilot; its runtime
  configuration and capabilities are **NOT VERIFIED**.
- **Q2:** Which precise protected paths, supported hook events, and host
  controls can enforce fail-closed behavior, including timeouts and disabled
  or unavailable hooks? Which non-safety failure details and visibility are
  required?
- **Q3:** Which specific isolated Java Spring Boot project or fixture will
  serve as the second project, and which agreed skill will be exercised?
- **Q4:** What documented manual handoff procedure will carry context,
  outstanding issues, and approval status between roles? Automated handoff
  support remains **NOT VERIFIED**.
- **Q5:** The user authorized a branch push and PR for this learning
  submission. Any future branch or PR exercise requires its own approval.

## 9. Out of scope

- Changing the existing documentation-sync application behavior or replacing
  its requirements and architecture as part of this requirements task.
- Creating skills, hooks, repository instructions, implementation code, or a PR
  during this requirements task.
- Automatic commits, pushes, PR creation, or merges without specific human
  approval, or claims of guaranteed autonomous correctness or security.
- Guaranteeing support for unverified Copilot clients, versions, or runtime
  features.
