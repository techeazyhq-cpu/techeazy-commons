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
 * @author Vasantha Kumar <vasantha.kumar@hotmail.com>
 */

/**
 * Rejects `http://` URLs in a product's tracked files (the transport standard: no cleartext between services or to the world).
 *
 * Not a violation, because they are names and not requests: the licence URL, XML and JSON-schema namespaces, FHIR canonical
 * and code-system URIs, loopback addresses (a developer's own machine) and reserved names (example.*, *.test, *.invalid,
 * *.localhost, host.docker.internal). A test that checks cleartext is refused marks its line with
 * `transport:allow-cleartext <why>` (on the line or the one above). Anything else must be https, or be registered in the exceptions register with an owner, a reason and a
 * review date. A registered exception that no file uses any more fails too, so the register shrinks as peers move to TLS.
 * A finding names the file, the line and the host, never the full URL (it may carry a credential).
 *
 *   node tools/transport/cleartext-urls.mjs [--register transport-exceptions.json] [--root .] [--today YYYY-MM-DD]
 */
import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { covering, isoToday, load, validate } from './register.mjs';

const URL_RE = /\bhttp:\/\/(?:[^\s"'<>`/?#@]*@)?(\[[0-9a-f:.]+\]|[^\s"'<>)\]}`,;\/:?#@]+)/gi;
const LOOPBACK = /^(localhost|host\.docker\.internal|127(\.\d{1,3}){3}|\[::1\]|0\.0\.0\.0)$/i;
const RESERVED = /(^|\.)(example\.(com|org|net|in)|localhost|test|invalid|example)$/i;
/** Hosts whose http:// URLs are identifiers: licence, XML and schema namespaces, FHIR and terminology systems. */
const IDENTIFIER_HOSTS = [
  'www.apache.org', 'www.w3.org', 'json-schema.org', 'maven.apache.org', 'www.springframework.org', 'schemas.xmlsoap.org',
  'xmlns.jcp.org', 'java.sun.com', 'www.opengis.net', 'hl7.org', 'terminology.hl7.org', 'snomed.info', 'loinc.org',
  'unitsofmeasure.org', 'www.ama-assn.org', 'who.int', 'www.nlm.nih.gov', 'ndhm.gov.in', 'abdm.gov.in', 'nrces.in',
];
/** A line that deliberately uses cleartext (a test that the code refuses it) says so, and why, on the line or the one above. */
const MARKER = /transport:allow-cleartext\s+\S.{9,}/;
const SKIP = [/(^|\/)pnpm-lock\.yaml$/, /(^|\/)package-lock\.json$/, /(^|\/)yarn\.lock$/, /\.lock$/, /^gradle\/wrapper\//, /\.min\.js$/,
  /\.(png|jpe?g|gif|ico|pdf|zip|jar|class|woff2?|ttf|eot|bin|keystore|p12|jks)$/i];

function isIdentifierOrLocal(host) {
  const h = host.toLowerCase();
  return LOOPBACK.test(h) || RESERVED.test(h) || IDENTIFIER_HOSTS.includes(h);
}

/** Scans `files` (relative to root) and checks the findings against the register. */
export function scan({ root, files, register, today = isoToday() }) {
  const problems = validate(register, today);
  const used = new Set();
  for (const file of files) {
    if (SKIP.some((p) => p.test(file))) continue;
    let text;
    try { text = readFileSync(join(root, file), 'utf8'); } catch { continue; }
    if (text.includes('\u0000')) continue;
    const lines = text.split('\n');
    lines.forEach((line, i) => {
      if (MARKER.test(line) || (i > 0 && MARKER.test(lines[i - 1]))) return;
      for (const m of line.matchAll(URL_RE)) {
        const host = m[1];
        if (isIdentifierOrLocal(host)) continue;
        const entry = covering(register, host, 'cleartext-url');
        if (entry) { used.add(entry.id); continue; }
        problems.push(`${file}:${i + 1}: http:// to ${host}; use https, or register an exception with an owner, a reason and a review date`);
      }
    });
  }
  for (const e of register.exceptions ?? []) {
    if ((e.allows ?? []).includes('cleartext-url') && !used.has(e.id)) {
      problems.push(`exception ${e.id}: no file uses http:// to ${e.host} any more; remove it`);
    }
  }
  return problems;
}

function main(argv) {
  const arg = (name, fallback) => { const i = argv.indexOf(name); return i >= 0 ? argv[i + 1] : fallback; };
  const root = arg('--root', process.cwd());
  const registerName = arg('--register', 'transport-exceptions.json').replace(/\\/g, '/');
  const register = load(join(root, registerName));
  const files = execFileSync('git', ['ls-files'], { cwd: root, encoding: 'utf8', maxBuffer: 1 << 28 }).split('\n').filter(Boolean)
    .filter((f) => f !== registerName);
  const problems = scan({ root, files, register, today: arg('--today', isoToday()) });
  if (problems.length === 0) {
    console.log(`No cleartext http:// URLs (${(register.exceptions ?? []).length} registered exception(s)).`);
  } else {
    console.log(`${problems.length} transport problem(s):`);
    problems.forEach((p) => console.log(`  ${p}`));
    process.exit(1);
  }
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) main(process.argv.slice(2));
