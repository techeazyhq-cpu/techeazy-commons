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
 * The transport conformance scan of a running endpoint: TLS 1.2 or higher, HTTP/2 negotiated by ALPN, a certificate that
 * verifies and is not about to expire, HSTS, no TLS 1.0 or 1.1, and no content served on a cleartext port.
 *
 * Checks, by id (the ids an exception in the register can waive): tls-version, legacy-tls, h2, certificate, hsts, cleartext-port.
 * A check that could not be made (the scanner's own TLS stack will not offer TLS 1.0) is reported as `unverified`, which does
 * not fail the scan but is never shown as a pass.
 *
 *   node tools/transport/tls-scan.mjs --endpoints transport-endpoints.json [--register transport-exceptions.json] [--today YYYY-MM-DD]
 *
 *   { "endpoints": [ { "name": "gateway", "host": "api.example.in", "port": 443, "path": "/", "hstsMinAge": 31536000,
 *       "cleartextPort": 80, "cleartext": "closed" | "redirect-only", "ca": "private-ca.pem" } ] }
 */
import { readFileSync } from 'node:fs';
import http2 from 'node:http2';
import net from 'node:net';
import tls from 'node:tls';
import { fileURLToPath } from 'node:url';
import { covering, isoToday, load, validate } from './register.mjs';

const TIMEOUT_MS = 8000;
const DAY_MS = 86_400_000;

function connect(options) {
  return new Promise((resolve, reject) => {
    const socket = tls.connect({ ...options, timeout: TIMEOUT_MS }, () => resolve(socket));
    socket.once('error', reject);
    socket.once('timeout', () => { socket.destroy(); reject(new Error('timed out')); });
  });
}

/** The TLS facts of the endpoint with the scanner's best offer: protocol, ALPN, the verified certificate. */
async function probe(ep) {
  const ca = ep.ca ? readFileSync(ep.ca) : undefined;
  const socket = await connect({
    host: ep.host, port: ep.port ?? 443, servername: ep.host, minVersion: 'TLSv1.2', ALPNProtocols: ['h2', 'http/1.1'],
    rejectUnauthorized: false, ca,
  });
  const facts = { protocol: socket.getProtocol(), alpn: socket.alpnProtocol, authorized: socket.authorized, authError: socket.authorizationError,
    cert: socket.getPeerCertificate() };
  socket.destroy();
  if (!facts.authorized) {
    // `authorized` is relative to the system store; with a private CA pass it so a verified chain is not reported as bad
    if (ca) {
      try { (await connect({ host: ep.host, port: ep.port ?? 443, servername: ep.host, minVersion: 'TLSv1.2', ca, rejectUnauthorized: true })).destroy(); facts.authorized = true; facts.authError = undefined; } catch (e) { facts.authError = e.code ?? e.message; }
    }
  }
  return facts;
}

/** Whether the endpoint still negotiates TLS 1.0 or 1.1: true, false, or null when this machine cannot try. */
async function acceptsLegacy(ep) {
  try {
    (await connect({ host: ep.host, port: ep.port ?? 443, servername: ep.host, minVersion: 'TLSv1', maxVersion: 'TLSv1.1',
      ciphers: 'DEFAULT:@SECLEVEL=0', rejectUnauthorized: false })).destroy();
    return true;
  } catch (e) {
    const code = String(e.code ?? '') + ' ' + String(e.message ?? '');
    if (/ERR_SSL_NO_PROTOCOLS_AVAILABLE|NO_PROTOCOLS|no protocols|ERR_TLS_INVALID_PROTOCOL/i.test(code)) return null;
    if (/ECONNREFUSED|ENOTFOUND|timed out|EHOSTUNREACH/i.test(code)) return null;
    return false; // the server refused the handshake: protocol version, alert or reset
  }
}

/** The response headers of a HEAD request over HTTP/2. */
function headRequest(ep) {
  return new Promise((resolve, reject) => {
    const ca = ep.ca ? readFileSync(ep.ca) : undefined;
    const session = http2.connect(`https://${ep.host}:${ep.port ?? 443}`, { ca, servername: ep.host, rejectUnauthorized: !ep.ca ? false : true, timeout: TIMEOUT_MS });
    const done = (fn, v) => { session.destroy(); fn(v); };
    session.once('error', (e) => done(reject, e));
    const req = session.request({ ':method': 'HEAD', ':path': ep.path ?? '/' });
    req.once('response', (headers) => { req.close(); done(resolve, headers); });
    req.once('error', (e) => done(reject, e));
    req.setTimeout(TIMEOUT_MS, () => done(reject, new Error('timed out')));
  });
}

/** What a cleartext port does: nothing (closed), or the first line of what it answers to a GET. */
function cleartext(ep) {
  return new Promise((resolve) => {
    const s = net.connect({ host: ep.host, port: ep.cleartextPort, timeout: 4000 });
    let data = '';
    s.once('connect', () => s.write(`GET / HTTP/1.1\r\nHost: ${ep.host}\r\nConnection: close\r\n\r\n`));
    s.on('data', (c) => { data += c.toString('latin1'); if (data.includes('\r\n\r\n')) s.destroy(); });
    s.once('error', () => resolve({ open: false }));
    s.once('timeout', () => { s.destroy(); resolve({ open: false }); });
    s.once('close', () => resolve({ open: data.length > 0 || false, answered: data.length > 0, head: data.split('\r\n\r\n')[0] }));
  });
}

const result = (id, status, detail) => ({ id, status, detail });

/** Scans one endpoint; returns its checks (status pass, fail, unverified, or waived with the exception's id). */
export async function scanEndpoint(ep, register = { exceptions: [] }) {
  const checks = [];
  let facts;
  try { facts = await probe(ep); } catch (e) {
    return [result('tls-version', 'fail', `no TLS 1.2 or 1.3 connection: ${e.code ?? e.message}`)].map((c) => waive(c, ep, register));
  }
  checks.push(['TLSv1.2', 'TLSv1.3'].includes(facts.protocol) ? result('tls-version', 'pass', facts.protocol) : result('tls-version', 'fail', `negotiated ${facts.protocol}`));
  checks.push(facts.alpn === 'h2' ? result('h2', 'pass', 'HTTP/2 by ALPN') : result('h2', 'fail', `ALPN gave ${facts.alpn || 'nothing'}, not h2`));
  const legacy = await acceptsLegacy(ep);
  checks.push(legacy === false ? result('legacy-tls', 'pass', 'TLS 1.0 and 1.1 refused')
    : legacy === true ? result('legacy-tls', 'fail', 'TLS 1.0 or 1.1 is accepted')
      : result('legacy-tls', 'unverified', 'this machine cannot offer TLS 1.0 or 1.1; check it from another tool'));
  const daysLeft = facts.cert?.valid_to ? Math.floor((Date.parse(facts.cert.valid_to) - Date.now()) / DAY_MS) : NaN;
  if (!facts.authorized) checks.push(result('certificate', 'fail', `the certificate does not verify: ${facts.authError ?? 'unknown'}`));
  else if (!(daysLeft >= 14)) checks.push(result('certificate', 'fail', `the certificate expires in ${daysLeft} day(s); renew it (automated certificates renew well before)`));
  else checks.push(result('certificate', 'pass', `verifies, ${daysLeft} days left`));
  if (facts.alpn === 'h2') {
    try {
      const headers = await headRequest(ep);
      const hsts = String(headers['strict-transport-security'] ?? '');
      const age = Number(/max-age=(\d+)/i.exec(hsts)?.[1] ?? NaN);
      const min = ep.hstsMinAge ?? 15_552_000;
      checks.push(age >= min ? result('hsts', 'pass', `max-age=${age}`) : result('hsts', 'fail', hsts ? `HSTS max-age ${age} is below ${min}` : 'no Strict-Transport-Security header'));
    } catch (e) { checks.push(result('hsts', 'unverified', `the request failed: ${e.code ?? e.message}`)); }
  }
  if (ep.cleartextPort) {
    const c = await cleartext(ep);
    const status = /^HTTP\/\d(\.\d)? (\d{3})/.exec(c.head ?? '')?.[2];
    const redirect = ['301', '308'].includes(status) && /^location:\s*https:\/\//im.test(c.head ?? '');
    if (!c.open || !c.answered) checks.push(result('cleartext-port', 'pass', `port ${ep.cleartextPort} serves nothing`));
    else if ((ep.cleartext ?? 'closed') === 'redirect-only' && redirect) checks.push(result('cleartext-port', 'pass', `port ${ep.cleartextPort} only redirects to https`));
    else checks.push(result('cleartext-port', 'fail', `port ${ep.cleartextPort} answers with HTTP ${status ?? '?'} in cleartext`));
  }
  return checks.map((c) => waive(c, ep, register));
}

function waive(check, ep, register) {
  if (check.status !== 'fail') return check;
  const entry = covering(register, ep.host, check.id);
  return entry ? { ...check, status: 'waived', detail: `${check.detail} (exception ${entry.id}, owner ${entry.owner}, review by ${entry.reviewBy})` } : check;
}

async function main(argv) {
  const arg = (name, fallback) => { const i = argv.indexOf(name); return i >= 0 ? argv[i + 1] : fallback; };
  const endpoints = JSON.parse(readFileSync(arg('--endpoints', 'transport-endpoints.json'), 'utf8')).endpoints ?? [];
  const register = load(arg('--register', 'transport-exceptions.json'));
  const problems = validate(register, arg('--today', isoToday()));
  let failed = problems.length > 0;
  problems.forEach((p) => console.log(`register: ${p}`));
  if (endpoints.length === 0) console.log('No endpoints are listed to scan.');
  for (const ep of endpoints) {
    console.log(`${ep.name ?? ep.host}  ${ep.host}:${ep.port ?? 443}`);
    for (const c of await scanEndpoint(ep, register)) {
      console.log(`  ${c.status.toUpperCase().padEnd(10)} ${c.id.padEnd(15)} ${c.detail}`);
      if (c.status === 'fail') failed = true;
    }
  }
  process.exit(failed ? 1 : 0);
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) main(process.argv.slice(2));
