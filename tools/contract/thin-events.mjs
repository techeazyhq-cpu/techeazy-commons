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

/**
 * Thin events: an event carries ids, codes and times, never a value worth protecting. Events are kept, replayed and read by every
 * consumer of a topic, so a sensitive value put in one is copied everywhere and cannot be taken back. This checks the event schemas
 * (JSON Schema) and fails on any property that could carry such a value:
 *
 *   node thin-events.mjs <dir-or-file>... [--class-key x-class] [--max-class D1] [--max-length 128] [--deny words.txt]
 *
 *  - every property, at any depth, carries a data class (`--class-key`) no higher than `--max-class` (the digits at the end, D0 to D4);
 *  - every string is bounded: an id or time format (uuid, date-time, date, time), an enum or a const, or an anchored pattern with a
 *    maxLength of at most `--max-length`. A free string is where a note, a name or a diagnosis would go;
 *  - every object names its properties: a free-form map (additionalProperties or patternProperties with a schema) is refused, and so
 *    is an object with no properties; every array says what its items are;
 *  - no property is named for personal or clinical content (a word of `--deny`, one per line, or the built-in list: name, phone,
 *    address, diagnosis, medication, result, reason, ...), unless it is a reference: its name ends in Id, Ids or Ref. A code of a
 *    diagnosis reveals the diagnosis, so `diagnosisCode` is refused too.
 * A schema that passes cannot hold free text, so an event that would carry a clinical value fails here, before it is written.
 * Exit 1 with the problems, one per line, naming the file and the path in the schema.
 */

import { readFileSync, readdirSync, statSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

export const DENIED_WORDS = [
  'name', 'names', 'firstname', 'surname', 'nickname', 'note', 'notes', 'comment', 'comments', 'remark', 'remarks', 'text',
  'message', 'narrative', 'summary', 'address', 'street', 'pincode', 'zip', 'postcode', 'phone', 'mobile', 'email', 'contact',
  'dob', 'birth', 'birthdate', 'age', 'gender', 'sex', 'aadhaar', 'pan', 'passport',
  'diagnosis', 'diagnoses', 'condition', 'conditions', 'problem', 'problems', 'symptom', 'symptoms', 'complaint', 'complaints',
  'allergy', 'allergies', 'medication', 'medications', 'medicine', 'medicines', 'drug', 'drugs', 'dose', 'dosage', 'prescription',
  'prescriptions', 'result', 'results', 'observation', 'observations', 'vital', 'vitals', 'finding', 'findings', 'reason',
  'specialty', 'speciality', 'procedure', 'procedures', 'history', 'pregnancy', 'disability', 'treatment', 'therapy', 'icd',
  'snomed', 'loinc',
];
const BOUNDED_FORMATS = new Set(['uuid', 'date-time', 'date', 'time']);
const REFERENCE = /(Id|Ids|Ref|Refs)$/;
const COMBINATORS = ['oneOf', 'anyOf', 'allOf'];

const classOf = (value) => {
  const m = /(\d+)$/.exec(String(value ?? ''));
  return m ? Number(m[1]) : undefined;
};
const words = (name) => name.replace(/([a-z0-9])([A-Z])/g, '$1 $2').split(/[^A-Za-z0-9]+/).filter(Boolean).map((w) => w.toLowerCase());
const types = (s) => (s.type === undefined ? [] : Array.isArray(s.type) ? s.type : [s.type]);

/** Why a string schema could hold free text, or undefined when it cannot. */
function unbounded(s, maxLength) {
  if (s.enum !== undefined || s.const !== undefined) return undefined;
  if (BOUNDED_FORMATS.has(s.format)) return undefined;
  if (s.pattern !== undefined) {
    if (!String(s.pattern).startsWith('^') || !String(s.pattern).endsWith('$')) return 'its pattern is not anchored (^...$)';
    if (typeof s.maxLength !== 'number' || s.maxLength > maxLength) return `its pattern has no maxLength of at most ${maxLength}`;
    return undefined;
  }
  return 'a free string: give it an id or time format, an enum, or an anchored pattern with a maxLength';
}

/** Checks one value schema at `path`; `name` is the property it is the value of, if any. */
function value(s, path, name, o, out) {
  if (s === true || s === undefined || s === null || typeof s !== 'object') {
    out.push(`${path}: says nothing of its value, so it can hold anything`);
    return;
  }
  if (s.$ref !== undefined) {
    out.push(`${path}: a $ref is not followed here; write the property out`);
    return;
  }
  for (const key of COMBINATORS) (s[key] ?? []).forEach((branch, i) => value(branch, `${path}/${key}/${i}`, name, o, out));
  const t = types(s);
  if (t.length === 0 && s.enum === undefined && s.const === undefined && !COMBINATORS.some((k) => s[k])) {
    out.push(`${path}: has no type`);
  }
  if (t.includes('string')) {
    const why = unbounded(s, o.maxLength);
    if (why) out.push(`${path}: ${why}`);
  }
  if (t.includes('object')) object(s, path, o, out);
  if (t.includes('array')) {
    if (s.items === undefined || s.items === true) out.push(`${path}: an array that does not say what its items are`);
    else value(s.items, `${path}/items`, name, o, out);
  }
}

function object(s, path, o, out) {
  if (s.patternProperties !== undefined) out.push(`${path}: patternProperties make a free-form map`);
  if (s.additionalProperties !== undefined && typeof s.additionalProperties === 'object') {
    out.push(`${path}: additionalProperties with a schema make a free-form map`);
  }
  const props = s.properties ?? {};
  if (Object.keys(props).length === 0) out.push(`${path}: an object with no properties`);
  for (const [name, p] of Object.entries(props)) {
    const at = `${path}/properties/${name}`;
    if (o.classKey) {
      const c = classOf(p?.[o.classKey]);
      if (c === undefined) out.push(`${at}: has no data class (${o.classKey})`);
      else if (c > o.maxClass) out.push(`${at}: class D${c} is above D${o.maxClass}; send a reference (an id) instead`);
    }
    if (!REFERENCE.test(name)) {
      const hit = words(name).find((w) => o.denied.has(w));
      if (hit) out.push(`${at}: named for '${hit}', which is personal or clinical content; an event carries a reference (…Id) instead`);
    }
    value(p, at, name, o, out);
  }
}

/** The problems with one event schema; empty when it is thin. */
export function problems(schema, { classKey = 'x-class', maxClass = 'D1', maxLength = 128, denied = DENIED_WORDS } = {}) {
  const o = { classKey, maxClass: classOf(maxClass), maxLength, denied: new Set(denied.map((w) => w.toLowerCase())) };
  const out = [];
  if (!types(schema).includes('object')) out.push('#: an event is an object');
  object(schema, '#', o, out);
  return out;
}

function schemaFiles(dir) {
  return readdirSync(dir).filter((f) => f.endsWith('.json')).sort();
}

function main(argv) {
  const flags = {};
  const paths = [];
  for (let i = 0; i < argv.length; i++) {
    if (argv[i].startsWith('--')) flags[argv[i]] = argv[++i];
    else paths.push(argv[i]);
  }
  if (paths.length === 0) {
    console.error('usage: thin-events.mjs <dir-or-file>... [--class-key x-class] [--max-class D1] [--max-length 128] [--deny words.txt]');
    return 2;
  }
  const options = { classKey: flags['--class-key'] ?? 'x-class', maxClass: flags['--max-class'] ?? 'D1' };
  if (flags['--max-length']) options.maxLength = Number(flags['--max-length']);
  if (flags['--deny']) options.denied = readFileSync(flags['--deny'], 'utf8').split(/\r?\n/).map((w) => w.trim()).filter((w) => w && !w.startsWith('#'));
  const found = [];
  let count = 0;
  for (const p of paths) {
    const files = statSync(p).isDirectory() ? schemaFiles(p).map((f) => join(p, f)) : [p];
    for (const file of files) {
      count++;
      problems(JSON.parse(readFileSync(file, 'utf8')), options).forEach((m) => found.push(`${file}: ${m}`));
    }
  }
  if (found.length > 0) {
    console.error(`${found.length} problem(s): these events could carry a value that must not be in an event:`);
    found.forEach((m) => console.error(`  ${m}`));
    return 1;
  }
  console.log(`${count} event schema(s) are thin: ids, codes and times only.`);
  return 0;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  process.exit(main(process.argv.slice(2)));
}
