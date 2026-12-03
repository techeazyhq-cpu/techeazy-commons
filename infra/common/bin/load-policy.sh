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
# Loads a product's policies into common's OPA, one policy id per file (<product>/<file name>), replacing what is there.
# Policies loaded over the API live in OPA's memory: load them again after OPA restarts. A product's packages are its own
# (ogh.*, consent.*), so products never overwrite each other's rules.
#
#   ../techeazy-commons/infra/common/bin/load-policy.sh ogh policy/access/access.rego
#
# Env: OPA_URL (http://localhost:8181).
set -euo pipefail
OPA=${OPA_URL:-http://localhost:8181}
[ $# -gt 1 ] || { echo "usage: load-policy.sh <product> <policy.rego>..." >&2; exit 2; }
product=$1; shift
for file in "$@"; do
  id="$product/$(basename "$file" .rego)"
  code=$(curl -s -o /tmp/load-policy.$$ -w '%{http_code}' -X PUT -H 'Content-Type: text/plain' --data-binary "@$file" "$OPA/v1/policies/$id")
  [ "$code" = 200 ] || { echo "policy $id: refused ($code): $(cat /tmp/load-policy.$$)" >&2; rm -f /tmp/load-policy.$$; exit 1; }
  rm -f /tmp/load-policy.$$
  echo "policy $id: loaded"
done
