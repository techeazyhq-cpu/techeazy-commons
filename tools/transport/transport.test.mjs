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

// node --test tools/transport
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import http from 'node:http';
import http2 from 'node:http2';
import https from 'node:https';
import { mkdirSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { scan } from './cleartext-urls.mjs';
import { scanEndpoint } from './tls-scan.mjs';

const HTTP = 'http' + '://'; // so this file holds no cleartext URL itself
const TODAY = '2026-11-29';
const exception = (over = {}) => ({ id: 'partner', host: 'lab.partner.in', allows: ['cleartext-url'], owner: 'Integrations team',
  reason: 'The partner sandbox has no certificate', reviewBy: '2027-03-01', ...over });

function project(files) {
  const root = mkdtempSync(join(tmpdir(), 'transport-'));
  for (const [name, text] of Object.entries(files)) {
    mkdirSync(join(root, name, '..'), { recursive: true });
    writeFileSync(join(root, name), text);
  }
  return { root, files: Object.keys(files) };
}
const run = (files, exceptions = []) => { const p = project(files); return scan({ ...p, register: { version: 1, exceptions }, today: TODAY }); };

test('https, loopback, identifiers and reserved names pass', () => {
  assert.deepEqual(run({
    'a.yaml': 'url: https://api.example.in\nlocal: http://localhost:8080 http://127.0.0.1:9 http://[::1]:80\n',
    'b.xml': '<p xmlns="http://maven.apache.org/POM/4.0.0" x="http://www.w3.org/2001/XMLSchema"/>',
    'c.md': 'FHIR system http://hl7.org/fhir/sid/x and http://terminology.hl7.org/CodeSystem/y, see http://example.com/a',
    'd.sh': 'curl http://host.docker.internal:9000',
  }), []);
});

test('an http:// URL to a real host fails, naming file, line and host but not the URL', () => {
  const p = run({ 'src/App.java': 'class A {\n  String u = "${HTTP}user:secret@pay.example-bank.in/charge?token=abc";\n}' });
  assert.equal(p.length, 1);
  assert.match(p[0], /src\/App\.java:2: http:\/\/ to pay\.example-bank\.in/);
  assert.ok(!p[0].includes('secret') && !p[0].includes('token'));
});

test('a registered exception allows the host; an unused one fails', () => {
  assert.deepEqual(run({ 'a.yaml': `peer: ${HTTP}lab.partner.in/x` }, [exception()]), []);
  const p = run({ 'a.yaml': 'peer: https://lab.partner.in/x' }, [exception()]);
  assert.ok(p.some((m) => m.includes('exception partner') && m.includes('remove it')));
});

test('a wildcard exception covers subdomains only', () => {
  assert.deepEqual(run({ 'a.yaml': `peer: ${HTTP}sandbox.partner.in` }, [exception({ host: '*.partner.in' })]), []);
  assert.equal(run({ 'a.yaml': `peer: ${HTTP}partner.in` }, [exception({ host: '*.partner.in' })]).filter((m) => m.startsWith('a.yaml')).length, 1);
});

test('an exception needs an owner, a reason, a valid review date that has not passed', () => {
  const p = run({ 'a.yaml': `peer: ${HTTP}lab.partner.in` }, [exception({ owner: '', reason: 'short', reviewBy: '2026-01-01' })]);
  assert.ok(p.some((m) => m.includes('needs an owner')));
  assert.ok(p.some((m) => m.includes('needs a reason')));
  assert.ok(p.some((m) => m.includes('review date 2026-01-01 has passed')));
  assert.ok(run({ 'a.yaml': 'x: https://a.in' }, [exception({ reviewBy: 'soon' })]).some((m) => m.includes('YYYY-MM-DD')));
  assert.ok(run({ 'a.yaml': 'x: https://a.in' }, [exception({ allows: ['everything'] })]).some((m) => m.includes('not something an exception can allow')));
});

test('a test that checks cleartext is refused says so, with a reason, on the line or above', () => {
  assert.deepEqual(run({ 'T.java': 'new Client("http://bad.internal"); // transport:allow-cleartext the client must refuse cleartext' }), []);
  assert.deepEqual(run({ 'T.java': '// transport:allow-cleartext the client must refuse cleartext\nnew Client("http://bad.internal");' }), []);
  assert.equal(run({ 'T.java': 'new Client("http://bad.internal"); // transport:allow-cleartext' }).length, 1);
});

test('lockfiles are not scanned', () => {
  assert.deepEqual(run({ 'pnpm-lock.yaml': `resolution: ${HTTP}registry.old.example-mirror.in/x.tgz` }), []);
});

// ---- the live scan, against servers started here with a throwaway certificate ----

function selfSigned() {
  const dir = mkdtempSync(join(tmpdir(), 'tlsscan-'));
  try {
    execFileSync('openssl', ['req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-keyout', join(dir, 'k.pem'), '-out', join(dir, 'c.pem'),
      '-days', '30', '-subj', '/CN=localhost', '-addext', 'subjectAltName=DNS:localhost,IP:127.0.0.1'], { stdio: 'ignore' });
  } catch { return null; }
  return { dir, key: readFileSync(join(dir, 'k.pem')), cert: readFileSync(join(dir, 'c.pem')), ca: join(dir, 'c.pem') };
}
const pki = selfSigned();
const listen = (server) => new Promise((r) => server.listen(0, '127.0.0.1', () => r(server.address().port)));
const status = (checks, id) => checks.find((c) => c.id === id)?.status;

test('a conforming HTTP/2 endpoint passes', { skip: !pki }, async () => {
  const server = http2.createSecureServer({ key: pki.key, cert: pki.cert, allowHTTP1: true, minVersion: 'TLSv1.2' }, (req, res) => {
    res.setHeader('strict-transport-security', 'max-age=31536000; includeSubDomains');
    res.end('ok');
  });
  const port = await listen(server);
  try {
    const checks = await scanEndpoint({ host: 'localhost', port, ca: pki.ca });
    assert.equal(status(checks, 'tls-version'), 'pass');
    assert.equal(status(checks, 'h2'), 'pass');
    assert.equal(status(checks, 'certificate'), 'pass');
    assert.equal(status(checks, 'hsts'), 'pass');
    assert.notEqual(status(checks, 'legacy-tls'), 'fail');
  } finally { server.close(); }
});

test('an endpoint without HTTP/2 or HSTS fails those checks, and an exception waives only what it names', { skip: !pki }, async () => {
  const server = https.createServer({ key: pki.key, cert: pki.cert, minVersion: 'TLSv1.2' }, (req, res) => res.end('ok'));
  const port = await listen(server);
  try {
    const checks = await scanEndpoint({ host: 'localhost', port, ca: pki.ca });
    assert.equal(status(checks, 'h2'), 'fail');
    const waived = await scanEndpoint({ host: 'localhost', port, ca: pki.ca },
      { exceptions: [{ id: 'old-peer', host: 'localhost', allows: ['h2'], owner: 'Integrations', reason: 'peer is HTTP/1.1 only', reviewBy: '2027-03-01' }] });
    assert.equal(status(waived, 'h2'), 'waived');
    assert.ok(waived.find((c) => c.id === 'h2').detail.includes('owner Integrations'));
  } finally { server.close(); }
});

test('a certificate the scanner does not trust fails; a closed port fails the connection', { skip: !pki }, async () => {
  const server = http2.createSecureServer({ key: pki.key, cert: pki.cert }, (req, res) => res.end('ok'));
  const port = await listen(server);
  try {
    assert.equal(status(await scanEndpoint({ host: 'localhost', port }), 'certificate'), 'fail');
  } finally { server.close(); }
  const closed = await scanEndpoint({ host: '127.0.0.1', port: 1 });
  assert.equal(status(closed, 'tls-version'), 'fail');
});

test('a cleartext port that serves content fails; one that only redirects passes when allowed', { skip: !pki }, async () => {
  const serving = http.createServer((req, res) => res.end('hello'));
  const redirecting = http.createServer((req, res) => { res.writeHead(301, { location: 'https://localhost/' }); res.end(); });
  const servingPort = await listen(serving);
  const redirectPort = await listen(redirecting);
  const tlsServer = http2.createSecureServer({ key: pki.key, cert: pki.cert }, (req, res) => { res.setHeader('strict-transport-security', 'max-age=31536000'); res.end('ok'); });
  const port = await listen(tlsServer);
  try {
    assert.equal(status(await scanEndpoint({ host: 'localhost', port, ca: pki.ca, cleartextPort: servingPort }), 'cleartext-port'), 'fail');
    assert.equal(status(await scanEndpoint({ host: 'localhost', port, ca: pki.ca, cleartextPort: redirectPort }), 'cleartext-port'), 'fail');
    assert.equal(status(await scanEndpoint({ host: 'localhost', port, ca: pki.ca, cleartextPort: redirectPort, cleartext: 'redirect-only' }), 'cleartext-port'), 'pass');
  } finally { serving.close(); redirecting.close(); tlsServer.close(); }
});
