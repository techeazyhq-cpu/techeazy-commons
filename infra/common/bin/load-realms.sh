#!/usr/bin/env bash
# Copyright 2026 Vasantha Kumar
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#
# @author Vasantha Kumar <vasantha.kumar@hotmail.com>
#
# Loads a product's realms into common's Keycloak. A realm that exists is left alone (its users and their ids are kept),
# unless --replace is given: then it is deleted and imported again, for when the realm's code changed.
#
#   ../techeazy-commons/infra/common/bin/load-realms.sh [--replace] identity/dev/*.json
#
# Env: KEYCLOAK_URL (http://localhost:8080), KEYCLOAK_ADMIN / KEYCLOAK_ADMIN_PASSWORD (admin / admin, as compose.yml).
set -euo pipefail
KC=${KEYCLOAK_URL:-http://localhost:8080}
replace=false
if [ "${1:-}" = "--replace" ]; then replace=true; shift; fi
[ $# -gt 0 ] || { echo "usage: load-realms.sh [--replace] <realm.json>..." >&2; exit 2; }

token=$(curl -fsS "$KC/realms/master/protocol/openid-connect/token" -d grant_type=password -d client_id=admin-cli \
  --data-urlencode "username=${KEYCLOAK_ADMIN:-admin}" --data-urlencode "password=${KEYCLOAK_ADMIN_PASSWORD:-admin}" \
  | sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p')
[ -n "$token" ] || { echo "no admin token from $KC: is common's Keycloak up?" >&2; exit 1; }
auth="Authorization: Bearer $token"

for file in "$@"; do
  # the realm's name: the first "realm" key, which is the top-level one in an exported or generated realm
  realm=$(grep -o '"realm"[[:space:]]*:[[:space:]]*"[^"]*"' "$file" | head -1 | sed 's/.*"\([^"]*\)"$/\1/')
  [ -n "$realm" ] || { echo "$file: no \"realm\" name" >&2; exit 1; }
  status=$(curl -s -o /dev/null -w '%{http_code}' -H "$auth" "$KC/admin/realms/$realm")
  if [ "$status" = 200 ] && ! $replace; then echo "realm $realm: exists (--replace to import it again)"; continue; fi
  if [ "$status" = 200 ]; then curl -fsS -X DELETE -H "$auth" "$KC/admin/realms/$realm"; fi
  code=$(curl -s -o /tmp/load-realms.$$ -w '%{http_code}' -X POST -H "$auth" -H 'Content-Type: application/json' --data-binary "@$file" "$KC/admin/realms")
  [ "$code" = 201 ] || { echo "realm $realm: import failed ($code): $(cat /tmp/load-realms.$$)" >&2; rm -f /tmp/load-realms.$$; exit 1; }
  rm -f /tmp/load-realms.$$
  echo "realm $realm: imported"
done
