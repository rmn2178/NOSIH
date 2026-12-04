/**
 * Zero-dependency Node.js test suite (`node --test tests/ui_web3_a11y.test.mjs`)
 * verifying:
 *  1. Pure-JS Keccak-256, ABI encoders, revert decoders & address validators in `ui/web3.js`
 *  2. WCAG 2.1 AA structural landmarks, table headers, canvas fallback & ARIA in `ui/index.html`
 *  3. High-contrast & reduced-motion rules in `ui/styles.css`
 *  4. Static XSS/CSP security invariants across `ui/*.js` and `ui/index.html`
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const ROOT = path.resolve(__dirname, '..');
const require = createRequire(import.meta.url);
const web3 = require(path.join(ROOT, 'ui', 'web3.js'));

test('ui/web3.js keccak256 and function selectors match official Ethereum vectors', () => {
  assert.equal(
    web3.keccak256(''),
    '0xc5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470'
  );
  assert.equal(web3.selector('transfer(address,uint256)'), '0xa9059cbb');
  assert.equal(web3.selector('approve(address,uint256)'), '0x095ea7b3');
});

test('ui/web3.js validates Ethereum addresses and bytes32 conversions', () => {
  assert.equal(web3.isValidAddress('0x70997970C51812dc3A010C7d01b50e0d17dc79C8'), true);
  assert.equal(web3.isValidAddress('0x1234'), false);
  assert.equal(web3.isValidAddress('not-an-address'), false);
  const b32 = web3.toBytes32('novacore');
  assert.match(b32, /^0x[0-9a-f]{64}$/i);
});

test('ui/web3.js core governance and OpenFund encoders produce valid hex calldata', () => {
  const idA = '0x' + '11'.repeat(32);
  const idB = '0x' + '22'.repeat(32);
  const addr = '0x70997970C51812dc3A010C7d01b50e0d17dc79C8';

  for (const data of [
    web3.encoders.registerProject({ name: 'NovaCore', repoUrl: 'https://github.com/nosih/core', license: 'Apache-2.0', genesisCommit: idA, fingerprintRoot: idB, nonce: 1 }),
    web3.encoders.registerFork({ parentId: idA, name: 'NovaCloud', repoUrl: 'https://github.com/nosih/fork', license: 'Apache-2.0', genesisCommit: idB, fingerprintRoot: idA, nonce: 2 }),
    web3.encoders.proposeAgreement({ childId: idB, parentId: idA, bps: 1000, termsCid: 'ipfs://terms' }),
    web3.encoders.acceptAgreement({ childId: idB, parentId: idA }),
    web3.encoders.declareIndependent({ childId: idB, parentId: idA, reasonCid: 'ipfs://independent' }),
    web3.encoders.ping(idA),
    web3.encoders.flagInactive(idA),
    web3.encoders.claimMaintainer(idA),
    web3.encoders.registerPolicy({ projectId: idA, successors: [addr], inactivityThreshold: 90 * 86400, challengePeriod: 14 * 86400, policyCid: 'ipfs://policy' }),
  ]) {
    assert.match(data, /^0x[0-9a-f]+$/i);
    assert.ok(data.length >= 10);
  }
});

test('ui/web3.js decodeRevertData resolves known custom error selectors', () => {
  const selectors = Object.keys(web3.errorSelectors || {});
  assert.ok(selectors.length > 0, 'errorSelectors map must be populated');
  const firstSel = selectors[0];
  const decoded = web3.decodeRevertData(firstSel);
  assert.ok(decoded && decoded.length > 0);
});

test('ui/web3.js explorer and chain label helpers return deterministic values', () => {
  assert.equal(typeof web3.getChainLabel(11155111), 'string');
  assert.ok(web3.getChainLabel(11155111).length > 0);
  const txUrl = web3.getExplorerUrl(11155111, '0x' + 'ab'.repeat(32));
  assert.ok(txUrl.startsWith('https://'));
});

test('ui/index.html meets core WCAG 2.1 AA structural landmarks and table semantics', () => {
  const html = fs.readFileSync(path.join(ROOT, 'ui', 'index.html'), 'utf8');
  assert.ok(html.includes('lang="en"'), 'HTML document must declare lang="en"');
  assert.ok(html.includes('skip-link'), 'HTML must provide a skip-to-content link');
  assert.ok(html.includes('<main'), 'HTML must contain a <main> landmark');
  assert.ok(html.includes('role="tablist"'), 'Navigation tabs must use role="tablist"');
  assert.ok(html.includes('aria-live='), 'UI must provide an aria-live region');
  assert.ok(html.includes('a11y.js'), 'UI must load modular a11y.js');
  assert.ok(html.includes('<th scope="col"'), 'Data table headers must include scope="col"');
  assert.ok(html.includes('aria-describedby="graph-canvas-help"'), 'Canvas must link keyboard help');
});

test('ui/index.html provides aria-labels for symbol-only buttons', () => {
  const html = fs.readFileSync(path.join(ROOT, 'ui', 'index.html'), 'utf8');
  for (const label of ['Zoom in lineage graph', 'Zoom out lineage graph', 'Previous timeline event', 'Next timeline event']) {
    assert.ok(html.includes(`aria-label="${label}"`), `Missing aria-label: ${label}`);
  }
});

test('ui/styles.css honors prefers-reduced-motion, prefers-contrast, and focus-visible', () => {
  const css = fs.readFileSync(path.join(ROOT, 'ui', 'styles.css'), 'utf8');
  assert.ok(css.includes('prefers-reduced-motion'));
  assert.ok(css.includes('prefers-contrast'));
  assert.ok(css.includes(':focus-visible'));
});

test('UI source files contain zero eval, inline event handlers, or blocking alert/prompt dialogs', () => {
  const html = fs.readFileSync(path.join(ROOT, 'ui', 'index.html'), 'utf8');
  assert.equal(/on(?:click|change|input|submit|keydown)\s*=/i.test(html), false);
  for (const name of ['app.js', 'graph.js', 'viz.js', 'web3.js', 'a11y.js']) {
    const src = fs.readFileSync(path.join(ROOT, 'ui', name), 'utf8');
    assert.equal(/eval\s*\(/.test(src), false, `eval() found in ${name}`);
    assert.equal(/(?:alert|confirm|prompt)\s*\(/.test(src), false, `blocking dialog found in ${name}`);
  }
});
