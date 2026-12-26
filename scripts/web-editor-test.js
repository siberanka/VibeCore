// Tests the codec, YAML and model functions of docs/web-editor/index.html without a browser:
//   node scripts/web-editor-test.js            run the checks
//   node scripts/web-editor-test.js --fixtures also write the files the Java test reads
'use strict';
const assert = require('assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const crypto = require('crypto');

const root = path.join(__dirname, '..');
const page = fs.readFileSync(path.join(root, 'docs/web-editor/index.html'), 'utf8').replace(/\r\n/g, '\n');
const codec = page.slice(page.indexOf('/*<codec>*/'), page.indexOf('/*</codec>*/'));
const context = vm.createContext({ TextEncoder, TextDecoder, Blob, CompressionStream, DecompressionStream, btoa, atob });
vm.runInContext(codec + '\nthis.api = { parseYaml, emitYaml, encodeCode, decodeCode, gridToOps, opsToGrid, moveSlot, expandSlots, allowedPath };', context);
const api = context.api;
const same = v => JSON.parse(JSON.stringify(v));
let count = 0;
const tests = [];
const test = (name, body) => tests.push([name, body]);

const resources = path.join(root, 'src/main/resources');
const bundled = [];
for (const folder of ['menus', 'screens', 'holograms', 'huds', 'badges', 'popups', 'shops']) {
  for (const file of fs.readdirSync(path.join(resources, folder)).filter(f => f.endsWith('.yml')).sort()) bundled.push(folder + '/' + file);
}

test('every bundled design reads and writes back unchanged', () => {
  for (const file of bundled) {
    const first = api.parseYaml(fs.readFileSync(path.join(resources, file), 'utf8'));
    assert.deepStrictEqual(same(api.parseYaml(api.emitYaml(first))), same(first), file);
  }
});
test('hostile YAML is refused', () => {
  for (const bad of ['a: &x 1\nb: *x', 'a: !!java.lang.Object {}', '<<: {a: 1}', '__proto__: {x: 1}', 'a: 1\na: 2',
    '\ta: 1', 'a: [1, 2', 'a: "open', 'x: ' + '['.repeat(40) + ']'.repeat(40)]) {
    assert.throws(() => api.parseYaml(bad), bad);
  }
  assert.strictEqual(Object.prototype.x, undefined);
});
test('strings that look like other types stay strings', () => {
  const doc = { a: 'true', b: '12', c: 'null', d: '', e: 'x: y # z', f: '- item', g: 'line\nbreak "q" \\', h: '\u0000\u2028', 'on': 'yes', '==': '==' };
  assert.deepStrictEqual(same(api.parseYaml(api.emitYaml(doc))), doc);
});
test('codes round trip and are checked', async () => {
  const files = [['menus/web.yml', new TextEncoder().encode('schema-version: 1\n')], ['assets/images/a.png', new Uint8Array([1, 2, 3])]];
  const code = await api.encodeCode(files);
  assert.match(code, /^VC1:\d+:/);
  const back = await api.decodeCode(code);
  assert.deepStrictEqual(same(back.map(f => [f[0], [...f[1]]])), files.map(f => [f[0], [...f[1]]]));
  const size = Number(code.split(':')[1]);
  for (const bad of [code.replace(':' + size + ':', ':' + (size - 1) + ':'), code.replace(':' + size + ':', ':' + (size + 1) + ':'),
    code.replace('VC1', 'VC2'), code.slice(0, -8), 'VC1:99999999:AAAA', 'x'.repeat(300000)]) {
    await assert.rejects(api.decodeCode(bad));
  }
  await assert.rejects(api.encodeCode([['../x.yml', new Uint8Array(1)]]));
  await assert.rejects(api.encodeCode([['config.yml', new Uint8Array(1)]]));
  await assert.rejects(api.encodeCode([['variables.yml', new Uint8Array(1)]]));
});
test('painting operations reproduce a grid', () => {
  for (let run = 0; run < 200; run++) {
    const width = 1 + run % 17;
    const height = 4 + run % 7;
    const grid = Array.from({ length: width * height }, () => ['', '#112233', '#ffffff80'][crypto.randomInt(3)]);
    assert.deepStrictEqual(same(api.opsToGrid(api.gridToOps(grid, width, height), width, height)), grid);
  }
  assert.strictEqual(api.gridToOps(new Array(64).fill('#000000'), 8, 8).length, 1);
  assert.strictEqual(api.opsToGrid([{ line: [0, 0, 1, 1], color: '#000000' }], 4, 4), null);
});
test('moving a menu slot swaps and keeps the other slots', () => {
  const items = { a: { slot: 0 }, b: { slots: ['1-2', 5] } };
  api.moveSlot(items, 0, 5);
  assert.deepStrictEqual(same(items), { a: { slot: 5 }, b: { slots: [0, 1, 2] } });
  api.moveSlot(items, 5, 8);
  assert.strictEqual(items.a.slot, 8);
  assert.deepStrictEqual(same(api.expandSlots(items.b)), [0, 1, 2]);
});
test('the page cannot reach the network or build markup from data', () => {
  assert.ok(!/innerHTML|outerHTML|insertAdjacentHTML|document\.write|\beval\(|new Function/.test(page));
  assert.ok(!/(src|href)=["']https?:|fetch\(|XMLHttpRequest|WebSocket|sendBeacon|@import|url\(http/.test(page));
  assert.ok(page.includes("default-src 'none'") && page.includes("connect-src 'none'"));
  for (const tag of ['script', 'style']) {
    const body = page.slice(page.indexOf(`<${tag}>`) + tag.length + 2, page.indexOf(`</${tag}>`));
    assert.ok(page.includes(`${tag}-src 'sha256-${crypto.createHash('sha256').update(body).digest('base64')}'`), tag + ' hash; run scripts/web-editor-csp.js');
  }
  assert.ok(!/ style="/.test(page), 'no inline style attributes');
});

/* files made by the editor's own writer, for the Java loaders */
async function fixtures() {
  const out = path.join(root, 'src/test/resources/web-editor');
  fs.mkdirSync(out, { recursive: true });
  const files = bundled.map(file => [file, new TextEncoder().encode(api.emitYaml(api.parseYaml(fs.readFileSync(path.join(resources, file), 'utf8'))))]);
  fs.writeFileSync(path.join(out, 'bundled.vc1'), await api.encodeCode(files.slice(0, 32)) + '\n');
  const grid = new Array(32 * 9).fill('');
  for (let i = 3; i < 20; i++) grid[32 * 2 + i] = '#8b5cf6';
  const made = [
    ['menus/webmade.yml', { 'schema-version': 1, title: '<dark_gray>Web made', rows: 3, items: {
      one: { slot: 4, material: 'emerald', name: '<green>Hi "there"', lore: ['a: b', '# not a comment'], glow: true,
        actions: { left: [{ emit: { type: 'message', text: 'yes' } }] },
        states: [{ when: { compare: { left: { var: 'example/clicks' }, op: '>=', right: 1 } }, name: 'State' }] } } }],
    ['screens/webmade.yml', { 'schema-version': 1, width: 4, height: 2.5, distance: 3, elements: [
      { key: 'widget1', type: 'button', x: 0.35, y: 0.4, width: 0.3, height: 0.1, text: 'Button', click: [{ emit: { type: 'close' } }] }] }],
    ['holograms/webmade.yml', { 'schema-version': 1, billboard: 'center', slides: [{ seconds: 5, elements: [
      { text: 'Hello', offset: [0, 0.5, 0] }, { item: { material: 'diamond', scale: 0.5 }, offset: [1, 0, 0] }] }] }],
    ['huds/webmade.yml', { 'schema-version': 1, priority: 0, elements: { element1: { type: 'text', anchor: 'center', x: 3, y: -4, text: 'Text' } } }],
    ['badges/webmade.yml', { 'schema-version': 1, name: 'Web', style: { text: 'VIP', preset: 'gold', width: 32, rows: 9,
      layers: [{ type: 'frame' }, { type: 'text' }, { type: 'painting', ops: api.gridToOps(grid, 32, 9) }] } }]
  ].map(([file, doc]) => [file, new TextEncoder().encode(api.emitYaml(doc))]);
  fs.writeFileSync(path.join(out, 'webmade.vc1'), await api.encodeCode(made) + '\n');
}

(async () => {
  for (const [name, body] of tests) {
    try { await body(); count++; }
    catch (failure) { console.error('FAIL ' + name + ': ' + failure.message); process.exitCode = 1; }
  }
  if (process.argv.includes('--fixtures')) await fixtures();
  console.log(`web editor: ${count}/${tests.length} checks passed`);
})();
