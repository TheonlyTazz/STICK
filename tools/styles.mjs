import { mkdirSync, readFileSync, readdirSync, renameSync, watch, writeFileSync } from 'node:fs';
import { dirname, join, relative, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import * as sass from 'sass';

const project = dirname(dirname(fileURLToPath(import.meta.url)));
const rootDirs = ['', 'interop'].map(module => ({
  sourceRoot: resolve(project, module, 'src/main/scss'),
  assetsRoot: resolve(project, module, 'src/main/resources/assets')
}));
const check = process.argv.includes('--check');
const watchMode = process.argv.includes('--watch');

if (process.argv.slice(2).some((arg) => !['--check', '--watch'].includes(arg)) || (check && watchMode)) {
  console.error('Usage: node tools/styles.mjs [--check | --watch]');
  process.exit(2);
}

function entries(root) {
  return readdirSync(root, { withFileTypes: true })
    .flatMap((entry) => {
      const file = join(root, entry.name);
      if (entry.isDirectory()) return entries(file);
      if (entry.isFile() && !entry.name.startsWith('_') && entry.name.endsWith('.scss')) return [file];
      return [];
    });
}

function compileAll() {
  const sources = rootDirs.flatMap(({ sourceRoot, assetsRoot }) =>
    entries(sourceRoot).sort().map(source => ({ source, sourceRoot, assetsRoot })));
  if (sources.length === 0) throw new Error('No SCSS entry points found.');
  const results = sources.map(({ source, sourceRoot, assetsRoot }) => {
    const input = relative(sourceRoot, source).split(sep);
    const namespace = input.shift();
    if (!/^[a-z0-9_.-]+$/.test(namespace) || input.length === 0 ||
        input.some((part) => !/^[a-z0-9_-][a-z0-9_.-]*$/.test(part))) {
      throw new Error(`Invalid asset path under src/main/scss: ${relative(sourceRoot, source)}`);
    }
    const asset = resolve(assetsRoot, namespace, 'stick', input.join('/').replace(/\.scss$/, '.css'));
    const output = sass.compile(source, { style: 'expanded', charset: false }).css.trimEnd() + '\n';
    return { asset, output };
  });
  // Validate/compile every entry first. A Sass error leaves previous CSS intact.
  let replaced = 0;
  let stale = false;
  for (const { asset, output } of results) {
    let current;
    try {
      current = readFileSync(asset, 'utf8');
    } catch (error) {
      if (error.code !== 'ENOENT') throw error;
    }
    if (output === current) continue;
    if (check) {
      console.error(`Stale stylesheet: ${relative(project, asset)}`);
      stale = true;
      continue;
    }
    mkdirSync(dirname(asset), { recursive: true });
    const temporary = `${asset}.tmp-${process.pid}`;
    writeFileSync(temporary, output, 'utf8');
    renameSync(temporary, asset);
    replaced++;
  }
  if (stale) throw new Error('Run npm run styles and commit the regenerated CSS.');
  console.log(`STICK: ${results.length} stylesheet(s) checked; ${replaced} written.`);
}

function run() {
  try {
    compileAll();
    return true;
  } catch (error) {
    console.error(error.message);
    return false;
  }
}

if (watchMode) {
  let timer;
  for (const { sourceRoot } of rootDirs) {
    const watcher = watch(sourceRoot, { recursive: true }, () => {
      clearTimeout(timer);
      timer = setTimeout(run, 125);
    });
    watcher.on('error', (error) => { console.error(error.message); process.exitCode = 1; });
  }
  run();
  console.log('Watching SCSS. CSS is updated only after a successful compile (Ctrl+C to stop).');
} else if (!run()) process.exitCode = 1;
