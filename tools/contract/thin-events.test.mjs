#!/usr/bin/env node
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
 */

import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { problems } from './thin-events.mjs';

const o = { classKey: 'x-class' };
const thin = () => ({
  type: 'object',
  required: ['evtId', 'tenantId'],
  properties: {
    evtId: { type: 'string', format: 'uuid', 'x-class': 'D1' },
    occurredAt: { type: 'string', format: 'date-time', 'x-class': 'D1' },
    tenantId: { type: 'string', format: 'uuid', 'x-class': 'D1' },
    patientId: { type: 'string', format: 'uuid', 'x-class': 'D1' },
    kind: { type: 'string', enum: ['created', 'archived'], 'x-class': 'D1' },
    code: { type: 'string', pattern: '^[A-Z0-9_]{1,32}$', maxLength: 32, 'x-class': 'D1' },
    version: { type: 'integer', minimum: 1, 'x-class': 'D0' },
    facilityIds: { type: 'array', items: { type: 'string', format: 'uuid' }, maxItems: 50, 'x-class': 'D1' },
  },
});
const has = (found, text) => assert.ok(found.some((m) => m.includes(text)), `expected "${text}" in:\n${found.join('\n')}`);
const withProp = (name, p) => {
  const s = thin();
  s.properties[name] = p;
  return problems(s, o);
};

test('an event of ids, codes and times is thin', () => {
  assert.deepEqual(problems(thin(), o), []);
});

test('an event with a clinical value is refused: tagged above D1, or named for it, or free text', () => {
  has(withProp('reasonText', { type: 'string', maxLength: 500, 'x-class': 'D4' }), 'class D4 is above D1');
  has(withProp('diagnosisCode', { type: 'string', pattern: '^[A-Z][0-9.]{1,6}$', maxLength: 8, 'x-class': 'D1' }), "named for 'diagnosis'");
  has(withProp('remarkable', { type: 'string', 'x-class': 'D1' }), 'a free string');
});

test('a person is refused as well: a name, a phone, an address, in any case or form', () => {
  has(withProp('displayName', { type: 'string', enum: ['x'], 'x-class': 'D1' }), "named for 'name'");
  has(withProp('mobile_number', { type: 'string', format: 'uuid', 'x-class': 'D1' }), "named for 'mobile'");
  has(withProp('ADDRESS', { type: 'string', format: 'uuid', 'x-class': 'D1' }), "named for 'address'");
});

test('a reference to clinical content is what an event should carry', () => {
  assert.deepEqual(withProp('diagnosisId', { type: 'string', format: 'uuid', 'x-class': 'D1' }), []);
  assert.deepEqual(withProp('prescriptionRef', { type: 'string', format: 'uuid', 'x-class': 'D1' }), []);
});

test('every property carries a class, and only up to the maximum', () => {
  has(withProp('extra', { type: 'string', format: 'uuid' }), 'has no data class (x-class)');
  has(withProp('extra', { type: 'string', format: 'uuid', 'x-class': 'D2' }), 'class D2 is above D1');
  assert.deepEqual(problems((() => { const s = thin(); s.properties.extra = { type: 'string', format: 'uuid', 'x-class': 'D2' }; return s; })(),
    { ...o, maxClass: 'D2' }), []);
});

test('a string is bounded only by an id format, an enum or const, or an anchored pattern with a short maxLength', () => {
  has(withProp('ref1', { type: 'string', format: 'email', 'x-class': 'D1' }), 'a free string');
  has(withProp('ref1', { type: 'string', pattern: '[A-Z]+', maxLength: 10, 'x-class': 'D1' }), 'not anchored');
  has(withProp('ref1', { type: 'string', pattern: '^.*$', 'x-class': 'D1' }), 'no maxLength');
  has(withProp('ref1', { type: 'string', pattern: '^.*$', maxLength: 4000, 'x-class': 'D1' }), 'no maxLength of at most 128');
  assert.deepEqual(withProp('ref1', { type: 'string', const: 'v1', 'x-class': 'D1' }), []);
  assert.deepEqual(withProp('ref1', { type: ['string', 'null'], format: 'uuid', 'x-class': 'D1' }), []);
});

test('nested objects and arrays are held to the same rules', () => {
  has(withProp('party', { type: 'object', 'x-class': 'D1', properties: { phone: { type: 'string', format: 'uuid', 'x-class': 'D1' } } }),
    '#/properties/party/properties/phone');
  has(withProp('codes', { type: 'array', 'x-class': 'D1', items: { type: 'string' } }), '#/properties/codes/items: a free string');
  has(withProp('codes', { type: 'array', 'x-class': 'D1' }), 'does not say what its items are');
  has(withProp('bag', { type: 'object', 'x-class': 'D1', additionalProperties: { type: 'string' } }), 'free-form map');
  has(withProp('bag', { type: 'object', 'x-class': 'D1' }), 'an object with no properties');
  has(withProp('bag', { 'x-class': 'D1' }), 'has no type');
  has(withProp('either', { 'x-class': 'D1', oneOf: [{ type: 'string', format: 'uuid' }, { type: 'string' }] }), 'oneOf/1: a free string');
  has(withProp('linked', { $ref: '#/$defs/x', 'x-class': 'D1' }), 'a $ref is not followed');
});

test('a product names its own words to deny instead of the built-in ones', () => {
  const s = thin();
  s.properties.ward = { type: 'string', format: 'uuid', 'x-class': 'D1' };
  assert.deepEqual(problems(s, o), []);
  has(problems(s, { ...o, denied: ['ward'] }), "named for 'ward'");
});

test('from the command line: exit 0 for thin events, 1 with each problem named, 2 without a path', () => {
  const dir = mkdtempSync(join(tmpdir(), 'thin-events-'));
  const cli = fileURLToPath(new URL('./thin-events.mjs', import.meta.url));
  const run = (...args) => {
    try {
      return { code: 0, out: execFileSync(process.execPath, [cli, ...args], { encoding: 'utf8', stdio: 'pipe' }) };
    } catch (e) {
      return { code: e.status, out: `${e.stdout}${e.stderr}` };
    }
  };
  try {
    writeFileSync(join(dir, 'Thin.schema.json'), JSON.stringify(thin()));
    assert.equal(run(dir).code, 0);
    const fat = thin();
    fat.properties.diagnosis = { type: 'string', 'x-class': 'D4' };
    writeFileSync(join(dir, 'Fat.schema.json'), JSON.stringify(fat));
    const r = run(dir);
    assert.equal(r.code, 1);
    assert.match(r.out, /Fat\.schema\.json: #\/properties\/diagnosis: class D4/);
    assert.doesNotMatch(r.out, /Thin\.schema\.json/);
    writeFileSync(join(dir, 'words.txt'), '# ours\nward\n');
    const ward = thin();
    ward.properties.wardRoom = { type: 'string', format: 'uuid', 'x-class': 'D1' };
    writeFileSync(join(dir, 'Fat.schema.json'), JSON.stringify(ward));
    assert.match(run(dir, '--deny', join(dir, 'words.txt')).out, /named for 'ward'/);
    assert.equal(run().code, 2);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});
