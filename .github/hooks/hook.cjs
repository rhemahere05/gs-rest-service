'use strict';

const fs = require('node:fs');
const path = require('node:path');

const READ_ONLY = new Set(['view', 'read', 'read_file', 'glob', 'grep', 'rg',
  'web_fetch', 'web_search', 'ask_user']);
const SHELL = new Set(['bash', 'powershell', 'shell', 'terminal', 'run_in_terminal']);
const EDIT = new Set(['edit', 'create']);
const PROTECTED = ['complete/src', 'initial/src', 'complete-kotlin/src',
  'initial-kotlin/src', 'doc-sync/src', '.github/hooks'];

function audit(root, event, outcome) {
  const directory = path.join(root, '.github', 'hooks', 'logs');
  try {
    fs.mkdirSync(directory);
  } catch (error) {
    if (error.code !== 'EEXIST') throw error;
  }
  const dir = fs.lstatSync(directory);
  if (!dir.isDirectory() || dir.isSymbolicLink()) throw new Error('Unsafe audit directory');
  const file = path.join(directory, 'audit.jsonl');
  try {
    if (fs.lstatSync(file).isSymbolicLink()) throw new Error('Unsafe audit file');
  } catch (error) {
    if (error.code !== 'ENOENT') throw error;
  }
  const flags = fs.constants.O_WRONLY | fs.constants.O_APPEND | fs.constants.O_CREAT |
    (fs.constants.O_NOFOLLOW || 0);
  const fd = fs.openSync(file, flags, 0o600);
  try {
    fs.writeFileSync(fd, JSON.stringify({ timestamp: new Date().toISOString(), event, outcome }) + '\n');
  } finally {
    fs.closeSync(fd);
  }
}

function realTarget(file) {
  let current = file;
  const missing = [];
  while (true) {
    try {
      return path.join(fs.realpathSync(current), ...missing.reverse());
    } catch (error) {
      if (error.code !== 'ENOENT') throw error;
      const parent = path.dirname(current);
      if (parent === current) throw error;
      missing.push(path.basename(current));
      current = parent;
    }
  }
}

function protectedTarget(root, target) {
  const base = fs.realpathSync(root);
  const actual = realTarget(path.resolve(root, target));
  const relative = path.relative(base, actual).replace(/\\/g, '/').toLowerCase();
  if (relative === '..' || relative.startsWith('../') || path.isAbsolute(relative)) return true;
  return relative === 'readme.adoc' ||
    PROTECTED.some(prefix => relative === prefix || relative.startsWith(prefix + '/'));
}

function preDecision(root, input) {
  if (typeof input.toolName !== 'string' || !input.toolName) {
    throw new Error('Missing toolName');
  }
  const name = input.toolName.toLowerCase();
  if (READ_ONLY.has(name)) return {};
  if (SHELL.has(name)) {
    const args = input.toolArgs;
    const command = args && typeof args === 'object' && typeof args.command === 'string'
      ? args.command : '';
    if (/\bgit\s+(?:-\S+\s+)*reset\s+--hard\b/i.test(command) ||
        /\bgit\s+(?:-\S+\s+)*clean\s+-[a-z]*f/i.test(command) ||
        /\brm\s+-[a-z]*r[a-z]*f/i.test(command) ||
        /\brm\s+-[a-z]*f[a-z]*r/i.test(command)) {
      return { permissionDecision: 'deny', permissionDecisionReason: 'Recognized destructive command blocked.' };
    }
    return { permissionDecision: 'ask', permissionDecisionReason: 'Shell commands require human approval.' };
  }
  if (EDIT.has(name) && input.toolArgs && typeof input.toolArgs === 'object') {
    const args = input.toolArgs;
    const paths = ['path', 'filePath', 'file_path'].filter(key => typeof args[key] === 'string');
    if (paths.length === 1 && args[paths[0]]) {
      try {
        if (!protectedTarget(root, args[paths[0]])) return {};
      } catch {
        // An unresolved path must not be treated as safe.
      }
    }
  }
  return { permissionDecision: 'ask', permissionDecisionReason: 'Protected or uncertain action requires human approval.' };
}

function filesUnder(dir, predicate, result) {
  const stat = fs.lstatSync(dir);
  if (!stat.isDirectory() || stat.isSymbolicLink()) throw new Error('Unsafe configuration directory');
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const file = path.join(dir, entry.name);
    if (entry.isSymbolicLink()) throw new Error('Linked configuration paths are not supported');
    if (entry.isDirectory()) filesUnder(file, predicate, result);
    else if (entry.isFile() && predicate(file)) result.push(file);
  }
}

function validate(root) {
  let YAML;
  try {
    YAML = require('yaml');
  } catch {
    return ['YAML parser unavailable; install the hook dependencies.'];
  }
  const errors = [];
  const groups = [
    ['agents', file => file.endsWith('.agent.md'), 'agent'],
    ['skills', file => path.basename(file) === 'SKILL.md', 'skill'],
    ['instructions', file => file.endsWith('.instructions.md'), 'instruction']
  ];
  for (const [directory, predicate, type] of groups) {
    const files = [];
    try {
      filesUnder(path.join(root, '.github', directory), predicate, files);
    } catch {
      errors.push(`${directory}: cannot safely read configuration directory`);
      continue;
    }
    for (const file of files.sort()) {
      const label = path.relative(root, file).replace(/\\/g, '/');
      try {
        const text = fs.readFileSync(file, 'utf8');
        const match = text.match(/^---\r?\n([\s\S]*?)\r?\n---(?:\r?\n|$)/);
        if (!match) {
          if (type !== 'instruction' || text.startsWith('---')) {
            errors.push(`${label}: missing or malformed frontmatter`);
          }
          continue;
        }
        const document = YAML.parseDocument(match[1], { uniqueKeys: true });
        if (document.errors.length) {
          errors.push(`${label}: invalid YAML frontmatter`);
          continue;
        }
        const data = document.toJS();
        if (!data || typeof data !== 'object' || Array.isArray(data)) {
          errors.push(`${label}: frontmatter must be a mapping`);
        } else if (type === 'skill' &&
          (typeof data.name !== 'string' || data.name !== path.basename(path.dirname(file)) ||
           !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(data.name) || data.name.length > 64 ||
           typeof data.description !== 'string' || !data.description.trim() ||
           data.description.length > 1024)) {
          errors.push(`${label}: invalid skill name or description`);
        } else if (type === 'agent' &&
          (typeof data.description !== 'string' || !data.description.trim())) {
          errors.push(`${label}: missing agent description`);
        } else if (type === 'instruction' && data.applyTo !== undefined &&
          typeof data.applyTo !== 'string') {
          errors.push(`${label}: applyTo must be a string`);
        }
      } catch {
        errors.push(`${label}: cannot safely read or parse configuration`);
      }
    }
  }
  return errors;
}

function main(root, event, input) {
  if (event === 'preToolUse') {
    const decision = preDecision(root, input);
    audit(root, event, decision.permissionDecision || 'no-decision');
    return decision;
  }
  if (event === 'postToolUse') {
    if (typeof input.toolName !== 'string' || !input.toolName) throw new Error('Missing toolName');
    if (READ_ONLY.has(input.toolName.toLowerCase())) {
      audit(root, event, 'not-applicable');
      return {};
    }
    const errors = validate(root);
    audit(root, event, errors.length ? 'validation-failed' : 'validation-passed');
    return { additionalContext: errors.length
      ? `Configuration validation FAILED:\n${errors.join('\n')}`
      : 'Configuration frontmatter validation PASSED for the checked fields.' };
  }
  if (event === 'sessionStart') {
    audit(root, event, 'started');
    return { additionalContext: [
      'For relevant verification from the repository root, consult doc-sync/USAGE.md:',
      'Windows: .\\complete\\mvnw.cmd -f .\\doc-sync\\pom.xml -Pdoc-check verify',
      'Windows: .\\complete\\mvnw.cmd -f .\\complete\\pom.xml test',
      'Ubuntu: ./complete/mvnw -f ./doc-sync/pom.xml -Pdoc-check verify',
      'Ubuntu: ./complete/mvnw -f ./complete/pom.xml test',
      'Run only authorized checks. Report PASSED, FAILED, SKIPPED, and NOT VERIFIED separately; never invent results.'
    ].join('\n') };
  }
  if (event === 'postToolUseFailure' || event === 'sessionEnd') {
    audit(root, event, event === 'sessionEnd' ? 'ended' : 'tool-failed');
    return {};
  }
  throw new Error('Unsupported hook event');
}

if (require.main === module) {
  try {
    const event = process.argv[2];
    const input = JSON.parse(fs.readFileSync(0, 'utf8'));
    if (!input || typeof input !== 'object' || Array.isArray(input)) throw new Error('Invalid event');
    process.stdout.write(JSON.stringify(main(process.cwd(), event, input)));
  } catch (error) {
    process.stderr.write('Agentic hook failed; inspect hook setup and audit permissions.\n');
    process.exitCode = 2;
  }
}

module.exports = { main, preDecision, protectedTarget, validate };
