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
 * The exceptions register for the transport standard: the few places where a product knowingly talks to something that is
 * not HTTPS with HTTP/2 (a third-party peer that cannot, yet). Every entry names a host, what it allows, an owner, a reason
 * and a review date; an entry past its review date fails the build, so an exception cannot be forgotten.
 *
 *   { "version": 1, "exceptions": [
 *     { "id": "lab-partner", "host": "lab.partner.example.in", "allows": ["cleartext-url"],
 *       "owner": "Integrations team", "reason": "The partner's sandbox has no certificate", "reviewBy": "2027-03-01" } ] }
 *
 * `host` is exact or `*.suffix`. `allows` is any of the values in ALLOWS.
 */
import { existsSync, readFileSync } from 'node:fs';

/** cleartext-url: an http:// URL in the source; the others waive one check of tls-scan.mjs for that host. */
export const ALLOWS = ['cleartext-url', 'tls-version', 'legacy-tls', 'h2', 'hsts', 'certificate', 'cleartext-port'];

const HOST = /^(\*\.)?[a-z0-9]([a-z0-9.-]*[a-z0-9])?$/;
const DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Reads the register; a missing file is an empty register. */
export function load(file) {
  if (!file || !existsSync(file)) return { version: 1, exceptions: [] };
  return JSON.parse(readFileSync(file, 'utf8'));
}

/** The problems with the register itself: who owns each entry, why, and whether its review is overdue. */
export function validate(register, today) {
  const problems = [];
  const ids = new Set();
  for (const [i, e] of (register.exceptions ?? []).entries()) {
    const at = `exception ${e.id ?? `#${i + 1}`}`;
    if (!e.id) problems.push(`${at}: it needs an id`);
    else if (ids.has(e.id)) problems.push(`${at}: the id is used twice`);
    ids.add(e.id);
    if (!HOST.test(e.host ?? '')) problems.push(`${at}: the host must be a name, exact or *.suffix`);
    if (!Array.isArray(e.allows) || e.allows.length === 0) problems.push(`${at}: it must say what it allows`);
    else for (const a of e.allows) if (!ALLOWS.includes(a)) problems.push(`${at}: "${a}" is not something an exception can allow (${ALLOWS.join(', ')})`);
    if (!e.owner || !String(e.owner).trim()) problems.push(`${at}: it needs an owner`);
    if (!e.reason || String(e.reason).trim().length < 10) problems.push(`${at}: it needs a reason`);
    if (!DATE.test(e.reviewBy ?? '') || Number.isNaN(Date.parse(e.reviewBy))) problems.push(`${at}: reviewBy must be a date, YYYY-MM-DD`);
    else if (e.reviewBy < today) problems.push(`${at}: its review date ${e.reviewBy} has passed; renew it with a reason or remove it`);
  }
  return problems;
}

/** The entry that covers the host and allows `what`, if any. */
export function covering(register, host, what) {
  const h = host.toLowerCase();
  return (register.exceptions ?? []).find((e) => (e.allows ?? []).includes(what)
    && typeof e.host === 'string' && (e.host.startsWith('*.') ? h.endsWith(e.host.slice(1)) : h === e.host.toLowerCase()));
}

export const isoToday = () => new Date().toISOString().slice(0, 10);
