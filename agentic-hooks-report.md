# Agentic SDLC hooks report

## Status

**PARTIALLY VERIFIED.** The configuration and scripts have been tested with
isolated synthetic events on Windows. Actual VS Code lifecycle execution,
interactive approvals, and enforcement are **NOT VERIFIED**; fixture results
do not establish that the hooks work in the target session.

The user identified the target as the VS Code Copilot session target, reported
that Copilot and workspace trust are enabled, and reported that PowerShell 7
is available in that agent environment. These are user reports, not
independently verified by this session.

## Environment and supported mechanisms

- **Observed here:** Windows, VS Code 1.138.0, Node.js 24.11.1, and npm 11.6.3.
  The default VS Code profile's extension list did not show a GitHub Copilot
  extension; `copilot` and `pwsh` were not found on this session's PATH.
  Other profiles and execution environments were not inspected.
- **Documented:** The VS Code Copilot session target supports agent hooks in
  preview. Repository hooks use `.github/hooks/*.json`. Workspace trust,
  user settings, organization policies, and runtime dependencies affect
  whether hooks execute.
- **Command format:** Version 1 JSON with a `hooks` map. Entries use `bash` and
  `powershell` command strings, `cwd`, and `timeoutSec`. Events arrive as JSON
  on stdin; the scripts return JSON on stdout.
- **Documented events:** `sessionStart`, `sessionEnd`,
  `userPromptSubmitted`, `userPromptTransformed`, `preToolUse`,
  `permissionRequest`, `postToolUse`, `postToolUseFailure`, `agentStop`,
  `subagentStart`, `subagentStop`, `preCompact`, `notification`, and
  `errorOccurred`. Surface support and behavior vary. Event aliases can select
  different payload formats; the legacy Local harness has a different contract.

## Implemented hooks

| Purpose | Events | Behavior |
| --- | --- | --- |
| Pre-action safety | `preToolUse` | Requests approval for every shell command, protected or unresolved edit, and unknown tool. It denies selected recognizable destructive command forms. Simple edits to identifiable unprotected paths make no permission decision. Protected paths include `README.adoc`, existing project source and test trees, and the hook directory. |
| Post-edit validation | `postToolUse` | After non-read-only tools, scans agent, skill, and instruction files and reports malformed YAML and selected required fields via additional context. This is not a complete Copilot schema validator and cannot undo an edit. |
| Verification guidance | `sessionStart` | Supplies Windows and Ubuntu Maven verification commands and directs the agent to distinguish PASSED, FAILED, SKIPPED, and NOT VERIFIED. Guidance cannot guarantee accurate reporting. |
| Audit logging | `sessionStart`, `preToolUse`, `postToolUse`, `postToolUseFailure`, `sessionEnd` | Appends timestamp, event, and fixed outcome only to ignored `.github/hooks/logs/audit.jsonl`, including validation outcomes. Prompts, tool arguments, results, and credentials are not intentionally recorded. |

`agentic-sdlc.json` is the hook configuration; `hook.cjs` contains the logic.
`package.json` and `package-lock.json` pin the `yaml` parser used for real YAML
validation. Install Node.js 18 or later and the hook dependencies before use:

```powershell
npm ci --prefix .\.github\hooks --ignore-scripts
```

On Ubuntu, use `npm ci --prefix .github/hooks --ignore-scripts`. The hook
directory's `.gitignore` excludes `node_modules` and audit logs. Missing
dependencies are reported as validation failures; missing Node.js can prevent
the hook command from running. No hook commits, pushes, creates a pull request,
or merges.

## Test evidence

| Check | Result |
| --- | --- |
| `npm --prefix .github\hooks test` | **PASSED**, exit 0: six isolated Node tests, zero failures or skips. |
| Pre-action fixtures | **PASSED:** no-decision for a read and an identifiable unprotected edit; approval requested for shell, protected and uncertain edits, and unknown tools; a synthetic `git reset --hard` input returned `deny`. The destructive command was not executed. |
| Validation fixtures | **PASSED:** valid frontmatter passed; malformed agent, skill, and instruction YAML, invalid skill metadata, and a non-string instruction pattern reported failures. |
| Audit and error fixtures | **PASSED:** lifecycle and validation outcomes were recorded without a synthetic secret; malformed input and audit-write failure returned exit 2. |
| Windows command fixture | **PASSED:** Windows PowerShell ran the configured pre-tool command against a synthetic read event in an isolated fixture. This was not a VS Code lifecycle invocation or a PowerShell 7 verification. |
| Configuration and existing frontmatter | **PASSED by local structural check:** JSON version, selected event arrays, command fields and paths; the existing agent, skill, and instruction frontmatter passed the script's checks. |
| Protected files | **PASSED within Git's tracked scope:** no tracked differences or untracked files were reported under `README.adoc` and the application and tool source trees. |
| Actual hook lifecycle and approvals | **NOT VERIFIED:** no supported lifecycle event or approval dialog was exercised in the target VS Code session. |
| Ubuntu and GitHub Actions | **NOT VERIFIED** for this work. No Maven tests were run. |

## Security limitations

- The hook's `ask` output is not proof of human approval. Test actual host
  behavior with both approved and denied actions in an isolated workspace.
  If the host cannot prompt, stop rather than assuming approval.
- Command matching detects only selected destructive spellings. Shell commands
  and unknown tools request approval, but alternative tools, indirect actions,
  altered configuration, disabled hooks, or unsupported payloads can bypass
  the intended protection. Hooks are not a security boundary.
- A command-hook `preToolUse` error is documented as denying the tool, but a
  timeout falls through to normal permissions. Other hook failures can be
  non-blocking. Post-tool validation cannot reverse an edit.
- Audit logging is local, best-effort, and not tamper-proof. File permissions,
  retention, concurrent replacement, and access controls depend on the host;
  no complete protection against concurrent path replacement is claimed.
  Review and remove logs according to local policy.
- Validation checks YAML syntax and selected metadata, not every supported
  field, tool name, instruction pattern, or runtime behavior.

Before relying on these hooks, start a fresh trusted VS Code Copilot session,
confirm discovery and actual event execution, and test approval, denial,
malformed configuration, and audit behavior in an isolated workspace. Verify
Ubuntu independently. Existing platform and symlink limitations in
`verification-report.md` remain unchanged.

## References

- [VS Code agent hooks](https://code.visualstudio.com/docs/agent-customization/hooks)
- [GitHub Copilot hooks reference](https://docs.github.com/en/copilot/reference/hooks-reference)
- [GitHub Copilot CLI hooks](https://docs.github.com/en/copilot/how-tos/copilot-cli/customize-copilot/use-hooks)
