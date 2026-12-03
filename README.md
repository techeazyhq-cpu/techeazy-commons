<!--
  Copyright 2026 Vasantha Kumar

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      http://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.

  @author Vasantha Kumar <vasantha.kumar@hotmail.com>
-->

# techeazy-commons

Shared Java libraries, Gradle build conventions and tooling for every TechEazyHQ product (OneGreenHealth, the Consent Manager, notification-service and the products to come). Reusing one tested implementation saves time and cost, and keeps standards and behaviour consistent across active and future products.

Licensed under the [Apache License 2.0](LICENSE).

## What is here

| Path | What | Coordinates or command |
|---|---|---|
| `kit-dom` | Domain building blocks: aggregate root that collects domain events, the specification pattern Also `@GuardedData(classification)`: marks a port that reaches data needing the access policy (and, for D3 and D4, the consent check). | `com.techeazyhq.kit:kit-dom` |
| `kit-web` | Spring WebFlux cross-cutting: **RFC 9457 `problem+json` errors from a layered error dictionary**, FHIR `OperationOutcome` answers, correlation IDs `TlsGuard.require` refuses to let a service start with no TLS keystore or password, and, outside a development run, with a well-known password, a keystore that does not open, a missing private key, an expired certificate, or a **self-signed or localhost** certificate (a development key). `DatastoreTransportGuard` refuses, at start-up, a datastore connection setting that is plaintext or does not verify the certificate: PostgreSQL (R2DBC and JDBC) needs `sslmode=verify-full`, MongoDB `tls=true` or `mongodb+srv` with no invalid-certificate option, Redis `rediss://`, Pulsar `pulsar+ssl://` or https, other peers https; a development run is the only exception and a message never holds the URL. | `com.techeazyhq.kit:kit-web` |
| `kit-test` | Architecture tests (the Clean Architecture dependency rule as a normal test) and a PostgreSQL Testcontainers base `LayeredArchitectureTest` also enforces **no handler reaches `@GuardedData` data without the guards** (`GuardedDataRule`): a use case or interface class that depends on a marked port must depend on the service's access guard, and on its consent guard for D3 and D4; adapters and the composition root are exempt. **Vendor-free persistence** (`VendorNeutralPersistenceRule`, in the same base test): database code (a driver, an SQL or document client, migrations, a vendor-bound kit adapter) may live only in `<base>.infra.<vendor>` adapter packages, such as `infra.postgres` or `infra.mongo`, or the composition root, and no vendor adapter depends on another, so a second database vendor is a new adapter package, not a change to the core. `persistence.TenantIsolationContract`: the test every tenant-scoped adapter passes, run with the database's own safeguards (row-level security) out of the way, so isolation is the adapter's and survives a move to a vendor without them. | `com.techeazyhq.kit:kit-test` |
| `kit-claims` | The caller's **claims** (tenant, roles, purpose of use, and the **product's own attributes**, such as a hospital's facilities or a bank's branches, each a named set of plain tokens) as one validated value, and a strict parser for the claims of an already verified token; the claim names and the attributes are configured per product and identity provider. **A token is for exactly one tenant:** `ClaimNames.tenantFromExactlyOne(claim)` reads the tenant from a claim that lists the user's tenants (Keycloak's `organization`: a list, or a map keyed by alias); none is `no-tenant`, several is `several-tenants` (never picked), and the plain shape still refuses a list. No dependencies | `com.techeazyhq.kit:kit-claims` |
| `kit-latency` | A **latency test kit**: thread-safe timing samples with nearest-rank percentiles, SLO presets (p95 300 ms reads and 600 ms writes, p99 1 s and 2 s, with a 70% budget rule), a gate that fails a build when a service is too slow, and a per-step Markdown and JSON report. A test dependency only; no dependencies | `com.techeazyhq.kit:kit-latency` |
| `kit-synthetic` | The reserved **synthetic-subject identity space**: a synthetic id is a v8 UUID starting `53594e00` ("SYN"), its reference is `syn:<id>`; one definition of what "synthetic" means so generators, stubs and checks agree. No dependencies | `com.techeazyhq.kit:kit-synthetic` |
| `kit-consent` | The **Consent Port**: `check`, `request`, `onConsentEvent` with ids-only values and three answers (allow with its basis, deny with a reason code, unavailable); a fail-closed **enforcer** (only an allow proceeds, every failure is "try later"); a call-site **guard** with per-site purposes and timeouts; a contract test for every adapter (test fixtures). No consent feature: a product's adapter calls a Consent Manager | `com.techeazyhq.kit:kit-consent` |
| `kit-consent-web` | Purpose of use and consent **on the wire** (WebFlux): a filter that requires exactly one `X-Purpose-Of-Use` header on protected paths (default `/api/**`) and validates it against the product's `PurposeCatalogue`, failing closed with `purpose-required` or `purpose-invalid`; and the handler that answers a consent stop as a 403 `consent-denied` or a retryable 503 `consent-unavailable` with `Retry-After`. The four error codes are in kit-web's base dictionary | `com.techeazyhq.kit:kit-consent-web` |
| `kit-request-context` | **Who is calling, for the life of one request** (WebFlux): `RequestContext` (the claims of the verified token, the token and the correlation id, in the Reactor context, never a default tenant), a filter that puts it there after Spring Security, and `OutboundHttp`: HTTPS and HTTP/2 only, relaying the caller's token, correlation id and purpose to **internal hosts only** and failing if there is no context **Outbound calls are bounded** (TM-15, `OutboundPolicy`, `Resilience`): a connect timeout and an attempt timeout (a hung peer is released at it), bounded retries with doubling backoff and jitter only for calls that are safe to repeat (GET, HEAD, OPTIONS, PUT, DELETE, and a POST or PATCH with an `Idempotency-Key`), and a circuit breaker per host that fails calls at once with `DependencyUnavailableException` (kit-web: a retryable 503 `dependency-unavailable`) while a dependency is down. **The caller's own token is never passed on** (#613): a call to an internal service carries a token **exchanged** (OAuth 2.0 Token Exchange, RFC 8693, `Rfc8693TokenExchange`) for that service's audience and the scopes of the call, so a token that leaks from one hop opens one door; the exchanged token is kept until shortly before it expires; if it cannot be obtained the call is not made and there is no fallback; internal services (`OutboundTarget`, parsed from a setting) need a `TokenExchange`. | `com.techeazyhq.kit:kit-request-context` |
| `kit-breakglass` | **Break-glass emergency access, after the access**: `BreakGlassRecord` (who, whose record, what, a reason code, the justification; the justification is sensitive data and never reaches an event, a log line or `toString()`; `toEvent()` is ids and codes only) and the `ReviewQueue` that holds every use until **someone other than the accessor** reviews it, due **24 hours** after the access, final, tenant-scoped; an unjustified one escalates. `InMemoryReviewQueue` is the reference adapter. Whether an override is allowed is the product's policy | `com.techeazyhq.kit:kit-breakglass` |
| `kit-access` | **The Policy Enforcement Point**: `PolicyEnforcementPoint.enforce(input)` asks a `PolicyDecisionPoint` and stops the request unless the answer is an allow. **Deny by default; no answer is never an allow** (an error, an empty or not-understood answer, a timeout and `undetermined` are `AccessUnavailableException`); an allow with an obligation nobody can meet is refused, and an `ObligationHandler` that fails stops the access (an access that could not be audited did not happen) | `com.techeazyhq.kit:kit-access` |
| `kit-access-web` | The PDP over HTTP: `OpaDecisionPoint` asks an OPA server or sidecar (cleartext only on the loopback), and `AccessProblemWebExceptionHandler` answers a deny as 403 `forbidden` (no reasons sent) and an unavailable decision as a retryable 503 `access-unavailable` with `Retry-After`. The new code is in kit-web's base dictionary | `com.techeazyhq.kit:kit-access-web` |
| `kit-fieldcrypt` | **Field-level encryption** for a product's most sensitive columns and document fields (PostgreSQL or MongoDB): AES-256-GCM envelope encryption with a fresh data key per value, wrapped under a **per-tenant key held outside the database** (a `KeyEncryptionKeys` port; a cloud KMS adapter implements it). The sealed value is bound to its key, column and row, so it does not open if moved; any change is refused with one error; **destroying the tenant key erases the data** (crypto-shredding, backups included). `BlindIndex` gives equality search without revealing values | `com.techeazyhq.kit:kit-fieldcrypt` |
| `kit-leakcheck` | **The leak test**: plant recognisable sensitive values (`Seeds`) in a service's tests, collect what its logs, events, traces and error bodies say, and `LeakScanner.assertClean` fails when any seeded value is there, as written or mangled (lower case, URL-encoded, base64 at any alignment, hex, digits only, unicode escapes). A failure names the surface, the label and the class, never the value. A check with nothing seeded refuses to pass. Source-agnostic: it scans the text a test collects | `com.techeazyhq.kit:kit-leakcheck` |
| `kit-cqrs` | **CQRS where reads and writes differ** (STD-CQRS-01 to 05): an `EventLog` that is also the transactional outbox (a change and its thin event commit together), an `OutboxRelay` that publishes in order, at least once, and stops at the first failure; `ProjectionRunner` builds read models **idempotently and in order per aggregate** (a missing event stops it, never skipped), atomically with its position, and **rebuilds from scratch** from the log, by itself when the projection logic version changes; `VersionToken` + `ReadYourWrites` so a query waits (bounded) for its own write or says STALE; `Reconciliation` compares a projection with its source (keys, never values) and `ReconciliationJob` runs that comparison on a schedule per tenant (skips while the projection lags, confirms a difference with a second look, one failing tenant never hides another, alerts name keys only); lag for both. In-memory reference adapters. No event sourcing assumed | `com.techeazyhq.kit:kit-cqrs` |
| `kit-cqrs-r2dbc` | The PostgreSQL (R2DBC) adapters: `CqrsSchema.DDL` for the log, relay cursor and projection positions; `R2dbcEventLog` appends on the caller's transaction. By default it **serialises appends with an advisory lock so the sequence is the commit order** (one commit at a time for every tenant; an optional bound on the wait refuses with a retryable `AppendContendedException`); `R2dbcEventLog.concurrent(db, gapTolerance)` takes **no lock**, so tenants do not wait for each other (measured with 32 tenants: p50 150 ms to 7 ms, 205 to 1850 appends/s), and keeps the guarantee on the read side: **a reader never moves past a sequence gap younger than the tolerance**, so no late commit is skipped (needs the `appended_at` column, `CqrsSchema.ADD_APPENDED_AT`); a second writer of a version, or a gap, is a `VersionConflictException`; compare-and-set cursor; positions that commit with the projection | `com.techeazyhq.kit:kit-cqrs-r2dbc` |
| `kit-saga` | **Orchestrated sagas** for processes across services (STD-SAGA-01 to 05): `SagaEngine` runs a `SagaDefinition` of steps with action and compensation; state is persisted, every attempt of a step carries the **same idempotency key** (different for undo), steps have timeouts and bounded retries with backoff, a step that cannot succeed makes the engine **compensate in reverse order** (a timed-out step too, it may have taken effect), what cannot be undone goes to a **manual-intervention queue** owned by the definition's team (`resolve`: retry or mark compensated), a waiting step continues on a `signal` from an event, a dead worker's step is retried after its deadline, and only one worker moves a saga (compare-and-set). `report()` is the dashboard and the stuck-saga alert. No transaction is open during a call to another service. A saga has at least two steps. A **forward-only** saga (must complete, nothing to undo: consent withdrawal, erasure) goes to the manual queue at the failed step instead of being compensated, and the team retries or marks it completed. In-memory store | `com.techeazyhq.kit:kit-saga` |
| `kit-saga-r2dbc` | The PostgreSQL store: `SagaSchema.DDL`, `R2dbcSagaStore` (single statements, compare-and-set on the version; saga data is ids and short facts, stored as JSON text) | `com.techeazyhq.kit:kit-saga-r2dbc` |
| `kit-mongo` | **Tenant-isolated MongoDB** (STD-DB-04; MongoDB has no row-level security): `TenantDocuments` takes the tenant on **every** call and never hands out the raw collection, so a read, update or delete is always the caller's filter AND the tenant; filters that run code are refused; field names are plain and the library's own cannot be set; `upsertIfNewer` writes a read model idempotently. `MongoSchema.ensure` creates the collection with a validator that **requires** a tenant UUID and a unique `(tenantId, id)` index, so even a tool that bypasses the library cannot store a document with no tenant. `TenantDatabases` is the database-per-tenant tier; its collections are **bound** to their tenant, so a call naming another tenant is refused and nothing of one tenant is written into or read through another's database. `TenantIsolationSuiteTest` is the cross-tenant release gate, run against both layouts (a shared collection and a database per tenant). `MongoMigrations`: ordered, checksummed, applied once (two instances starting together cannot both run a step), a changed or unknown applied step stops the start-up | `com.techeazyhq.kit:kit-mongo` |
| `kit-resource-server` | **Which bearer tokens a service accepts**: `TokenValidation.decoder` checks the signature (RS256 only; none and symmetric are refused), the lifetime, an `iss` that is **exactly** the configured issuer and an `aud` that **contains the service's own audience** (a token for another client of the realm, or for no one, is a 401). `TokenValidation.require` is called at start-up: a service not told its issuer (https, or loopback for a developer) and its audience **does not start**, so no deployment can run without the check. A service can also require **how the person signed in** (`amr`, for example `otp` for a second factor): a good token whose sign-in was weaker is refused as `insufficient_user_authentication` (RFC 9470), told apart from a bad token by `AuthenticationMethodValidator.isInsufficient` | `com.techeazyhq.kit:kit-resource-server` |
| `kit-ratelimit` | **One tenant, or one stolen token, cannot starve the others** (TM-14): a token bucket per **tenant** and per **caller** (`TokenBuckets`, bounded memory), applied after authentication by `RateLimitWebFilter`; over the limit is a 429 `rate-limit-exceeded` problem with `Retry-After`, before any work is done, and the answer never says which limit was hit; a tenant at its limit slows no other tenant. `RequestTimeoutWebFilter` gives every request a time budget (503 `request-timeout`), with streaming routes exempt. Per instance, in memory: with N instances the allowance is about N times the limit. kit-web adds the codes `payload-too-large` (a body over the codec limit is a 413 problem) and `request-timeout` | `com.techeazyhq.kit:kit-ratelimit` |
| `kit-notify` | **The Notification Port**: send an SMS, e-mail, WhatsApp message or app push through the TechEazyHQ notification-service. `Notification` checks the service's rules before sending (a template or a text, never both; an idempotency key always; push data limits; OTP validity) and its `toString()` never holds the recipient or the content. `NotificationServiceClient` is the client-API adapter: API key, an `Idempotency-Key` on every send, a fresh NS1-HMAC-SHA256 signature per attempt over the exact body, and retries only on 429 (its `Retry-After`), 5xx, timeouts and failed connections; any other answer is a final `NotificationRefusedException` with the service's code; cleartext on the loopback only. Test fixtures: `RecordingNotificationPort` and the `NotificationPortContract` every adapter passes | `com.techeazyhq.kit:kit-notify` |
| `web/design-system` | **Design tokens and accessible base components** for every product's web frontend (WCAG 2.2 AA): `--tz-*` tokens in light and dark, branded per product with a contrast check that refuses a pair below AA; Button, TextField, Checkbox, Select, Dialog, Alert, Link on React Aria Components; tested with axe and keyboard, focus, target-size, reflow and forced-colour tests in Chromium, Firefox and WebKit, plus a manual checklist ([design system](docs/design-system.md)) | `@techeazy/design-system`, from a sibling checkout (`file:`) |
| `web/i18n` | **Languages and language packs** for every product's web frontend: messages with values and plurals (an ICU MessageFormat subset, `Intl.PluralRules`), one pack per language and namespace loaded when chosen with the fallback language bundled, `lang` and `dir` on the page, the choice kept, one store shared by a micro-frontend shell and its remotes through a React provider, numbers and dates for the locale, and a pack check that refuses a missing or left-over key, a dropped value or an incomplete plural ([i18n](docs/i18n.md)) | `@techeazy/i18n`, from a sibling checkout (`file:`) |
| `build-logic` | Gradle convention plugins: `techeazy.spring-service`, `techeazy.clean-arch` | plugin ids with the same names |
| `tools/error-dictionary` | CI check and catalogue generator for a product's error dictionary | `node tools/error-dictionary/error-dictionary.mjs --config <file>` |
| `tools/license-headers` | Checks (and with `--fix` adds) the Apache 2.0 header on every tracked source file | `node tools/license-headers/license-headers.mjs` |
| `tools/contract` | Contract checks for any product: `schema-compat.mjs` (FULL, BACKWARD or FORWARD compatibility of event JSON Schemas against the released ones; with `--class-key` a data class that goes up is breaking) and `spectral-base.yaml` (the API standards as a Spectral ruleset: named and secured operations, 401 and 403 documented, errors as `application/problem+json`, https servers). A product extends the ruleset with its own rules and runs oasdiff on its OpenAPI document | `node tools/contract/schema-compat.mjs <released> <current>` |
| `infra/common` | **The shared third-party servers** every product uses on a developer's machine, once: PostgreSQL (a database each), Redis (an index each), Pulsar (a tenant each), Keycloak (realms each), OPA (a policy package each) and Mailpit, on the network `common`; each product's database, roles and tenant created on every start; scripts for a product to load its realms and policies; the Kubernetes namespaces with a policy that admits only the products ([common infrastructure](docs/common-infrastructure.md)) | `docker compose -f infra/common/compose.yml up -d --wait` |
| `infra/maven-repo` | A local Maven repository in Docker for these libraries | `docker compose -f infra/maven-repo/compose.yml up -d` |

## Build and test

Requires JDK 21 and, for the tools, Node 20 or newer. Docker is needed only for the local Maven repository and for the Testcontainers-based tests in products.

```bash
./gradlew build                                              # compile, test, javadoc and sources jars
node --test tools/error-dictionary/error-dictionary.test.mjs
node --test tools/contract/schema-compat.test.mjs
node --test tools/transport/transport.test.mjs
bash web/ci.sh                                               # the web libraries, in Docker (docs/design-system.md, docs/i18n.md)
```

### Transport checks (`tools/transport`)

The transport standard (TLS 1.2 or higher, HTTP/2, no cleartext) as two checks a product runs in CI, with one **exceptions register** for third-party peers that cannot comply yet.

```bash
node ../techeazy-commons/tools/transport/cleartext-urls.mjs --register docs/standards/transport-exceptions.json
node ../techeazy-commons/tools/transport/tls-scan.mjs --endpoints transport-endpoints.json --register docs/standards/transport-exceptions.json
```

- `cleartext-urls.mjs` fails on any `http://` URL in a tracked file except loopback, reserved names, and identifiers (licence, XML and schema namespaces, FHIR and terminology systems). A test that checks cleartext is refused marks its line `transport:allow-cleartext <why>`. A finding names file, line and host, never the URL.
- `tls-scan.mjs` scans running endpoints: TLS 1.2+, HTTP/2 by ALPN, a certificate that verifies and has 14+ days left, HSTS, TLS 1.0/1.1 refused (reported `unverified` if the scanner cannot offer them), and a cleartext port that serves nothing (or only redirects).
- The register (`{ exceptions: [{ id, host, allows, owner, reason, reviewBy }] }`): each entry needs an owner, a reason and a review date; an entry past its date fails, and a `cleartext-url` entry nothing uses any more fails, so the register only shrinks.

## Use it in a product

The libraries are distributed through a local Maven repository in Docker, see [docs/distribution.md](docs/distribution.md). In short:

```kotlin
// settings.gradle.kts of the product
pluginManagement {
    repositories {
        maven { url = uri("http://localhost:8083/snapshots"); isAllowInsecureProtocol = true }
        gradlePluginPortal()
        mavenCentral()
    }
}

// a service module's build.gradle.kts
plugins {
    id("techeazy.spring-service") version "0.1.0-SNAPSHOT"
    id("techeazy.clean-arch") version "0.1.0-SNAPSHOT"
}
dependencies {
    implementation("com.techeazyhq.kit:kit-web:0.1.0-SNAPSHOT")
    implementation("com.techeazyhq.kit:kit-dom:0.1.0-SNAPSHOT")
}
```

Standards that every product follows through these libraries are in [docs/standards](docs/standards).

## Rules for this repository

1. **Nothing product-specific.** No product names, tenant concepts or domain rules; those belong in the product.
2. **Backward compatible within a major version.** Released error codes, plugin ids and public types do not change; deprecate instead.
3. **Tested.** Every library has tests; every tool has tests; architecture rules run as tests.
4. **Apache 2.0 header on every source file**, enforced by `tools/license-headers`.
5. **Changes by pull request** from a feature branch.
