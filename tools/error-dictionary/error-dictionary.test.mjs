/*
 * Copyright 2026 Vasantha Kumar
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * @author Vasantha Kumar <vasantha.kumar@hotmail.com>
 */

// node --test tools/error-dictionary
import assert from 'node:assert/strict';
import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { check, renderOpenApi, renderTypeScript } from './error-dictionary.mjs';

const entry = (over = {}) => ({
  code: 'demo-thing-not-found', kind: 'problem', status: 404, category: 'not-found', title: 'Thing not found',
  description: 'No thing has that id.', action: 'Use the id returned when the thing was created.', retryable: false,
  raisedBy: ['demo-svc'], fhirIssueType: 'not-found', ...over,
});

/** A product with one dictionary and one Java source file. */
function product({ entries = [entry()], java = 'throw new DomRuleViolation(404, "demo-thing-not-found", "x");', baseline } = {}) {
  const root = mkdtempSync(join(tmpdir(), 'errdict-'));
  mkdirSync(join(root, 'src'), { recursive: true });
  writeFileSync(join(root, 'dictionary.json'), JSON.stringify({ version: 1, product: 'demo', entries }));
  writeFileSync(join(root, 'src', 'Thing.java'), `class Thing { void f() { ${java} } }`);
  const config = { product: 'demo', dictionaries: ['dictionary.json'], sourceRoots: ['src'], services: ['demo-svc'], logPrefix: 'DEMO' };
  if (baseline) {
    writeFileSync(join(root, 'released.json'), JSON.stringify({ version: 1, codes: baseline }));
    config.baseline = 'released.json';
  }
  return { root, config };
}

test('a consistent product passes', () => {
  const { root, config } = product();
  const r = check(config, root);
  assert.deepEqual(r.problems, []);
  assert.deepEqual(r.warnings, []);
});

test('a code raised but not listed fails', () => {
  const { root, config } = product({ java: 'throw new DomRuleViolation(404, "demo-unknown", "x");' });
  const r = check(config, root);
  assert.ok(r.problems.some((p) => p.includes('demo-unknown') && p.includes('not in the dictionary')));
});

test('a raise with another status than the dictionary fails', () => {
  const { root, config } = product({ java: 'throw new DomRuleViolation(409, "demo-thing-not-found", "x");' });
  const r = check(config, root);
  assert.ok(r.problems.some((p) => p.includes('One name, one status')));
});

test('a base code can be raised without being in the product dictionary', () => {
  const { root, config } = product({ java: 'throw new DomRuleViolation(404, "demo-thing-not-found", "x"); Problems.body("quota-exceeded", null, null);' });
  assert.deepEqual(check(config, root).problems, []);
});

test('a listed product code that nothing raises is a warning, not a failure', () => {
  const { root, config } = product({ entries: [entry(), entry({ code: 'demo-thing-archived', status: 409, category: 'conflict', fhirIssueType: 'conflict' })] });
  const r = check(config, root);
  assert.deepEqual(r.problems, []);
  assert.ok(r.warnings.some((w) => w.startsWith('demo-thing-archived')));
});

test('a problem URN built by hand fails', () => {
  const { root, config } = product({ java: 'String t = "urn:demo:problem:demo-thing-not-found";' });
  const r = check(config, root);
  assert.ok(r.problems.some((p) => p.includes('by hand')));
});

test('a FHIR issue type that is not in the value set fails', () => {
  const { root, config } = product({ entries: [entry({ fhirIssueType: 'whatever' })] });
  assert.ok(check(config, root).problems.some((p) => p.includes('FHIR issue type')));
});

test('a title with a full stop, or a retryable 404, fails', () => {
  const { root, config } = product({ entries: [entry({ title: 'Thing not found.', retryable: true })] });
  const problems = check(config, root).problems.join('\n');
  assert.match(problems, /no full stop/);
  assert.match(problems, /only 429 and 503/);
});

test('a released code that disappears or changes status fails', () => {
  const gone = product({ entries: [entry({ code: 'demo-renamed' })], java: 'throw new DomRuleViolation(404, "demo-renamed", "x");', baseline: { 'demo-thing-not-found': { status: 404 } } });
  assert.ok(check(gone.config, gone.root).problems.some((p) => p.includes('released, but now missing')));
  const changed = product({ baseline: { 'demo-thing-not-found': { status: 410 } } });
  assert.ok(check(changed.config, changed.root).problems.some((p) => p.includes('released with status 410')));
});

test('the catalogue lists base and product codes and carries the license header', () => {
  const { root, config } = product();
  const { rendered } = check(config, root);
  assert.match(rendered, /`demo-thing-not-found`/);
  assert.match(rendered, /`quota-exceeded`/);
  assert.match(rendered, /Licensed under the Apache License/);
  assert.match(rendered, /urn:demo:problem:quota-exceeded/);
});

const hi = (title = 'वस्तु नहीं मिली') => ({ hi: { title } });

test('with languages configured, a problem with no title in that language fails', () => {
  const { root, config } = product();
  config.languages = ['hi'];
  const problems = check(config, root).problems;
  assert.ok(problems.some((p) => p.includes('demo-thing-not-found') && p.includes('no hi title')));
  const ok = product({ entries: [entry({ translations: hi() })] });
  ok.config.languages = ['hi'];
  assert.deepEqual(check(ok.config, ok.root).problems, []);
});

test('a title in another script than its language, or with a full stop, fails', () => {
  const copy = product({ entries: [entry({ translations: hi('Thing not found') })] });
  copy.config.languages = ['hi'];
  assert.ok(check(copy.config, copy.root).problems.some((p) => p.includes('not written in the script')));
  const stop = product({ entries: [entry({ translations: hi('वस्तु नहीं मिली.') })] });
  stop.config.languages = ['hi'];
  assert.ok(check(stop.config, stop.root).problems.some((p) => p.includes('no full stop')));
});

test('personal data or a placeholder in a text fails, and the failure names the field, not the value', () => {
  for (const [field, value, what] of [
    ['description', 'Mail anita.rao@example.com about it.', 'an e-mail address'],
    ['action', 'Call 98765 43210 to fix it.', 'a phone or identity number'],
    ['description', 'Aadhaar 123456789012 was not found.', 'a phone or identity number'],
    ['description', 'Record 12345678 was not found.', 'a long number'],
    ['description', 'Applicant ABCDE1234F is unknown.', 'a PAN-like identifier'],
  ]) {
    const { root, config } = product({ entries: [entry({ [field]: value })] });
    const found = check(config, root).problems.filter((p) => p.includes('personal data'));
    assert.equal(found.length, 1, value);
    assert.ok(found[0].includes(what) && found[0].includes(field), found[0]);
    assert.ok(!found[0].includes('anita') && !found[0].includes('9876') && !found[0].includes('ABCDE'), 'the message never repeats the value');
  }
  const { root, config } = product({ entries: [entry({ title: 'Thing {name} not found' })] });
  assert.ok(check(config, root).problems.some((p) => p.includes('no placeholder')));
});

test('the TypeScript file and the OpenAPI fragment hold every problem code, with titles in each language', () => {
  const { root, config } = product({ entries: [entry({ translations: hi() })] });
  config.languages = ['hi'];
  const { entries } = check(config, root);
  const ts = renderTypeScript(entries, config);
  assert.match(ts, /\| 'demo-thing-not-found'/);
  assert.match(ts, /'demo-thing-not-found': \{ status: 404, category: 'not-found', retryable: false, title: \{ en: 'Thing not found', hi: 'वस्तु नहीं मिली' \} \}/);
  assert.match(ts, /export type ErrorLanguage = 'en' \| 'hi';/);
  assert.match(ts, /Licensed under the Apache License/);
  assert.ok(!ts.includes('TZ-ERRDICT'), 'log codes are not API problems');
  const yaml = renderOpenApi(entries, config);
  assert.match(yaml, /^ {8}- demo-thing-not-found$/m);
  assert.match(yaml, /demo-thing-not-found: \{ status: 404, category: not-found, retryable: false \}/);
});

test('a title with a quote is escaped in the TypeScript file', () => {
  const { root, config } = product({ entries: [entry({ title: "Patient's thing not found" })] });
  assert.match(renderTypeScript(check(config, root).entries, config), /en: 'Patient\\'s thing not found'/);
});
