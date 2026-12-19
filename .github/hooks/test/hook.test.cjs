'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');
const test = require('node:test');

const hook = path.resolve(__dirname, '..', 'hook.cjs');

function fixture(t) {
  const base = fs.realpathSync(process.env.HOOK_TEST_TMP || os.tmpdir());
  const root = fs.mkdtempSync(path.join(base, 'copilot-hooks-test-'));
  t.after(() => {
    assert.equal(path.dirname(root), base);
    assert.ok(path.basename(root).startsWith('copilot-hooks-test-'));
    fs.rmSync(root, { recursive: true });
  });
  for (const dir of ['.github/hooks', '.github/agents', '.github/skills/sample', '.github/instructions']) {
    fs.mkdirSync(path.join(root, dir), { recursive: true });
  }
  fs.writeFileSync(path.join(root, '.github/agents/example.agent.md'),
    '---\ndescription: Example\n---\n# Agent\n');
  fs.writeFileSync(path.join(root, '.github/skills/sample/SKILL.md'),
    '---\nname: sample\ndescription: Example skill\n---\n# Skill\n');
  fs.writeFileSync(path.join(root, '.github/instructions/java.instructions.md'),
    "---\napplyTo: '**/*.java'\n---\n# Instructions\n");
  return root;
}

function invoke(root, event, input) {
  return spawnSync(process.execPath, [hook, event], {
    cwd: root, input: JSON.stringify(input), encoding: 'utf8'
  });
}

function result(root, event, input) {
  const run = invoke(root, event, input);
  assert.equal(run.status, 0, run.stderr);
  return JSON.parse(run.stdout);
}

test('pre-tool requests approval for shells, protected targets, and uncertain tools', t => {
  const root = fixture(t);
  assert.deepEqual(result(root, 'preToolUse', { toolName: 'view' }), {});
  assert.deepEqual(result(root, 'preToolUse', {
    toolName: 'edit', toolArgs: { path: '.github/agents/example.agent.md' }
  }), {});
  for (const input of [
    { toolName: 'bash', toolArgs: { command: 'echo hello' } },
    { toolName: 'edit', toolArgs: { path: 'README.adoc' } },
    { toolName: 'edit', toolArgs: { path: 'complete/src/main/java/A.java' } },
    { toolName: 'edit', toolArgs: { path: 'doc-sync/src/test/java/ATest.java' } },
    { toolName: 'edit', toolArgs: { path: '.github/hooks/hook.cjs' } },
    { toolName: 'edit', toolArgs: { path: '../outside.java' } },
    { toolName: 'edit', toolArgs: { unknown: 'path' } },
    { toolName: 'apply_patch', toolArgs: {} },
    { toolName: 'unknown_tool', toolArgs: {} }
  ]) {
    assert.equal(result(root, 'preToolUse', input).permissionDecision, 'ask');
  }
  assert.equal(result(root, 'preToolUse', {
    toolName: 'bash', toolArgs: { command: 'git reset --hard' }
  }).permissionDecision, 'deny');
});

test('post-tool validates configuration and reports malformed YAML and metadata', t => {
  const root = fixture(t);
  const edit = { toolName: 'edit', toolArgs: { path: 'ignored' } };
  assert.match(result(root, 'postToolUse', edit).additionalContext, /PASSED/);
  const files = [
    ['.github/agents/example.agent.md', '---\ndescription: [invalid\n---\n'],
    ['.github/skills/sample/SKILL.md', '---\nname: sample\ndescription: [invalid\n---\n'],
    ['.github/skills/sample/SKILL.md', '---\nname: wrong\ndescription: valid\n---\n'],
    ['.github/instructions/java.instructions.md', '---\napplyTo: [invalid\n---\n'],
    ['.github/instructions/java.instructions.md', '---\napplyTo: [java]\n---\n']
  ];
  for (const [file, contents] of files) {
    const target = path.join(root, file);
    const original = fs.readFileSync(target, 'utf8');
    fs.writeFileSync(target, contents);
    const output = result(root, 'postToolUse', edit);
    assert.match(output.additionalContext, /FAILED/);
    assert.ok(output.additionalContext.includes(file));
    fs.writeFileSync(target, original);
  }
  const audit = fs.readFileSync(path.join(root, '.github/hooks/logs/audit.jsonl'), 'utf8');
  assert.ok(audit.includes('"outcome":"validation-failed"'));
  assert.deepEqual(result(root, 'postToolUse', { toolName: 'view' }), {});
});

test('lifecycle guidance and audit log exclude prompt and tool arguments', t => {
  const root = fixture(t);
  const secret = 'fixture-secret-never-log';
  const start = result(root, 'sessionStart', { initialPrompt: secret });
  assert.match(start.additionalContext, /PASSED, FAILED, SKIPPED, and NOT VERIFIED/);
  result(root, 'preToolUse', { toolName: 'bash', toolArgs: { command: `echo ${secret}` } });
  result(root, 'postToolUse', { toolName: 'edit', toolArgs: { content: secret } });
  result(root, 'postToolUseFailure', { error: secret });
  result(root, 'sessionEnd', {});
  const text = fs.readFileSync(path.join(root, '.github/hooks/logs/audit.jsonl'), 'utf8');
  assert.ok(!text.includes(secret));
  const rows = text.trim().split('\n').map(line => JSON.parse(line));
  assert.deepEqual(rows.map(row => row.event),
    ['sessionStart', 'preToolUse', 'postToolUse', 'postToolUseFailure', 'sessionEnd']);
  assert.ok(rows.some(row => row.outcome === 'validation-passed'));
  assert.ok(rows.every(row => Object.keys(row).sort().join(',') === 'event,outcome,timestamp'));
});

test('invalid input fails explicitly without a success response', t => {
  const root = fixture(t);
  const run = spawnSync(process.execPath, [hook, 'preToolUse'],
    { cwd: root, input: '{', encoding: 'utf8' });
  assert.equal(run.status, 2);
  assert.equal(run.stdout, '');
  assert.match(run.stderr, /failed/i);
});

test('audit failures fail explicitly rather than claiming success', t => {
  const root = fixture(t);
  fs.writeFileSync(path.join(root, '.github/hooks/logs'), 'not a directory');
  const run = invoke(root, 'preToolUse', { toolName: 'edit', toolArgs: { path: 'README.adoc' } });
  assert.equal(run.status, 2);
  assert.equal(run.stdout, '');
  assert.match(run.stderr, /failed/i);
});

test('configured platform command handles a synthetic event', t => {
  const root = fixture(t);
  fs.copyFileSync(hook, path.join(root, '.github/hooks/hook.cjs'));
  const config = JSON.parse(fs.readFileSync(path.resolve(__dirname, '..', 'agentic-sdlc.json'), 'utf8'));
  const entry = config.hooks.preToolUse[0];
  const windows = process.platform === 'win32';
  const command = windows ? entry.powershell : entry.bash;
  const run = spawnSync(windows ? 'powershell.exe' : 'bash',
    windows ? ['-NoProfile', '-Command', command] : ['-c', command],
    { cwd: root, input: JSON.stringify({ toolName: 'view' }), encoding: 'utf8' });
  assert.equal(run.status, 0, run.stderr);
  assert.deepEqual(JSON.parse(run.stdout), {});
});
