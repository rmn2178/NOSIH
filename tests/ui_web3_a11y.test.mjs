/**
 * Zero-dependency Node.js test suite (`node --test tests/ui_web3_a11y.test.mjs`)
 * verifying:
 *  1. Pure-JS Keccak-256 & Solidity ABI encoding in `ui/web3.js`
 *  2. WCAG 2.1 AA accessibility invariants in `ui/index.html` and `ui/styles.css`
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

test('ui/web3.js keccak256 matches official Ethereum test vectors', () => {
  // Keccak-256("") = c5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470
  assert.equal(
    web3.keccak256(''),
    '0xc5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470'
  );

  // ERC-20 transfer(address,uint256) selector = 0xa9059cbb
  assert.equal(web3.selector('transfer(address,uint256)'), '0xa9059cbb');

  // ERC-20 approve(address,uint256) selector = 0x095ea7b3
  assert.equal(web3.selector('approve(address,uint256)'), '0x095ea7b3');
});

test('ui/web3.js encoders produce valid 0x-prefixed hex calldata', () => {
  const commitHash = '0x' + '11'.repeat(32);
  const fpHash = '0x' + '22'.repeat(32);
  const calldata = web3.encoders.registerProject(commitHash, fpHash, 'https://github.com/nosih/core');

  assert.match(calldata, /^0x[0-9a-f]+$/i);
  assert.ok(calldata.length > 10, 'encoded calldata must include 4-byte selector and args');

  const pingData = web3.encoders.ping(commitHash);
  assert.match(pingData, /^0x[0-9a-f]{72}$/i);
});

test('ui/web3.js explorer and chain label helpers return deterministic values', () => {
  assert.equal(typeof web3.getChainLabel(11155111), 'string');
  assert.ok(web3.getChainLabel(11155111).length > 0);
  const txUrl = web3.getExplorerUrl(11155111, '0x' + 'ab'.repeat(32));
  assert.ok(txUrl.startsWith('https://'));
});

test('ui/index.html meets core WCAG 2.1 AA structural landmarks', () => {
  const html = fs.readFileSync(path.join(ROOT, 'ui', 'index.html'), 'utf8');
  assert.ok(html.includes('lang="en"'), 'HTML document must declare lang="en"');
  assert.ok(html.includes('skip-link'), 'HTML must provide a skip-to-content link');
  assert.ok(html.includes('<main'), 'HTML must contain a <main> landmark');
  assert.ok(html.includes('role="tablist"'), 'Navigation tabs must use role="tablist"');
  assert.ok(html.includes('aria-live='), 'UI must provide an aria-live region for status updates');
  assert.ok(html.includes('a11y.js'), 'UI must load the modular a11y.js keyboard navigation helper');
});

test('ui/styles.css honors prefers-reduced-motion and prefers-contrast', () => {
  const css = fs.readFileSync(path.join(ROOT, 'ui', 'styles.css'), 'utf8');
  assert.ok(css.includes('prefers-reduced-motion'), 'CSS must honor prefers-reduced-motion');
  assert.ok(css.includes('prefers-contrast'), 'CSS must honor prefers-contrast');
  assert.ok(css.includes(':focus-visible'), 'CSS must define visible keyboard focus rings');
});
