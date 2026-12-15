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


# Common infrastructure: the shared third-party servers (`infra/common`)

Every TechEazyHQ product (OneGreenHealth, the Consent Manager, notification-service and the ones to come) depends on the same third-party servers. On a developer's machine and on a development or test cluster they run **once**, in a project or namespace named **`common`**, and each product is a separate project or namespace that uses them. This file is the contract both sides rely on: names, ports, and each product's share.

## The servers

| Server | Name on the `common` network (Kubernetes: `<name>.common.svc.cluster.local`) | Host port (127.0.0.1) | Version |
|---|---|---|---|
| PostgreSQL | `postgres:5432` | 5432 | 16 (alpine) |
| Redis | `redis:6379` | 6379 | 7 (alpine) |
| Apache Pulsar (standalone) | `pulsar:6650`, admin `pulsar:8080` | 6650, admin **8180** | 4.0.7 |
| Keycloak | `keycloak:8080` | 8080 | 26.0 |
| OPA | `opa:8181` | 8181 | 1.20.1 |
| Object store (Versity Gateway, S3 API) | `objects:7070` | 7070 | 1.0.16 |
| Key service (OpenBao, Transit) | `keys:8200` | 8200 | 2.4.4 |
| Mailpit | SMTP `mailpit:1025`, UI 8025 | 1025, 8025 | 1.31.0 |

```bash
docker compose -f infra/common/compose.yml up -d --wait     # from a product: -f ../techeazy-commons/infra/common/compose.yml
docker compose -f infra/common/compose.yml stop             # keeps everything; `down` without -v also keeps the data
```

The versions are the newest any product needs: Keycloak 26 for OneGreenHealth's Organizations, Pulsar 4.0 (Pulsar 3.x clients connect to it). The object store is Versity Gateway on a directory: it speaks the S3 API that a cloud's object storage speaks, and MinIO no longer publishes images. Its development key is `common` / `common_dev_secret`, path-style addressing, region `us-east-1`. The key service is OpenBao with a transit mount per product (`keys.conf`), for tenant keys (kit-kms-openbao). Unlike OpenBao's dev mode it keeps its keys on the volume `techeazy-common-keys`, so data sealed before a restart still opens: `openbao/start.sh` initialises it once, keeps the unseal key on that same volume and unseals it on every start, which is for development only. Its development token is `common_dev_keys` (root policy); a product gives its services narrower tokens with the policies kit-kms-openbao ships. A product that registers secrets at run time, such as a tenant's credentials for a service, adds a KV version 2 mount to `kv.conf` and uses `OpenBaoKv` with two tokens (registration: write and destroy; reading: read only). Wiping the volume destroys every key, and with them everything sealed under them. A product that needs a newer server moves it here, and every product is tested on it before the change merges.

## Each product's share

| Product | PostgreSQL database (owner / app role) | Redis database | Pulsar | Keycloak | OPA | Bucket | Transit mount |
|---|---|---|---|---|---|---|---|
| Consent Manager | `consent_manager` (`cm`) | 0 (sandbox 1) | tenants `cm`, `cm-sbx` | its realms and providers | `consent.*` | | |
| notification-service | `notification` (`notification` / `notification_app`) | 2 | `public/default`, kept 60 minutes / 1024 MB | none | none | | |
| OneGreenHealth | `ogh` (`ogh_owner` / `ogh_app`) | 3 | tenant `ogh` | realms `ogh-staff`, `ogh-patients`, `ogh-admin` | `ogh.*` | `ogh-documents` | `ogh-transit` |
| Keycloak itself | `keycloak` (`keycloak`) | | | | | | |

**What `common` creates** on every start, if missing, and never changes or drops: the databases and roles in `databases.conf` (`db-init`), the Pulsar tenants in `pulsar-tenants.conf` (`pulsar-init`) the buckets in `buckets.conf` (the object store, as it starts) the transit mounts in `keys.conf` and the KV version 2 mounts in `kv.conf` (the key service, as it starts). Each database is closed to `PUBLIC`, so a product's roles reach its own database only. A product added later gets its share on the next `up`, without wiping a volume.

**What a product loads itself**, because it is the product's content: its schema (its migrations, as the owner role), its Pulsar namespaces and topics, its realms (`bin/load-realms.sh`, which leaves an existing realm alone unless `--replace`), and its policies (`bin/load-policy.sh <product> <file.rego>...`, under the product's own package names). OPA keeps policies loaded over its API in memory: load them again after OPA restarts. A product's Keycloak extensions are mounted with `KEYCLOAK_PROVIDERS=<dir>` when `common` starts.

## Rules

- **One `common` per machine.** A product's own copy of these servers, or another project named `common`, must be stopped first: `docker compose -p common down` (without `-v`, which keeps its data). The volumes here are named `techeazy-common-*`, so they never mix with another project's.
- **Start `common` first, stop it last.** Compose cannot wait for a health check in another project. `down` on `common` removes the network, and containers created before that still point at the old one: recreate them (`up -d --force-recreate`).
- **Development only.** The passwords are throwaway values, the traffic is plaintext, and the ports listen on 127.0.0.1 (`COMMON_BIND=0.0.0.0` to reach them from a phone on the same network). A Redis index and a shared superuser are namespaces, not security boundaries. Real environments keep each product's datastores apart, managed by the cloud provider.
- **Never `down -v` for one product.** It deletes every product's data. To reset one product, drop its schema, realm or tenant.

## Kubernetes

`k8s/namespaces.yaml` creates the namespaces `common`, `consent-manager`, `notification` and `onegreenhealth`, and a network policy that admits traffic into `common` only from itself and those product namespaces. A product's chart reaches the servers as `<name>.common.svc.cluster.local`, the same names as compose. The Helm chart that runs the servers in `common` is today the Consent Manager's `deploy/helm/common`. Moving it here, with this file's databases and tenants, comes with the deployment work, which is parked for now.

## Adding a product

1. Add its database line to `databases.conf`, its tenant to `pulsar-tenants.conf` and, if it keeps files, its bucket to `buckets.conf`, if it seals fields, its transit mount to `keys.conf`, and choose a Redis index and an OPA package prefix (the table above).
2. Add its namespace to `k8s/namespaces.yaml` and to the network policy's list.
3. In the product: point its settings at the names above, and give it a script that starts `common` and loads its realms and policies.
