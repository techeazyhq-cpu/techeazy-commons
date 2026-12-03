#!/bin/sh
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
# Creates every tenant in pulsar-tenants.conf that is missing, on the standalone cluster. Never deletes or changes one.
set -eu
CONF=${CONF:-/common/pulsar-tenants.conf}
ADMIN="bin/pulsar-admin --admin-url http://pulsar:8080"
existing=$($ADMIN tenants list)
for t in $(grep -v '^[[:space:]]*#' "$CONF"); do
  if echo "$existing" | grep -qx "$t"; then echo "tenant $t: exists"; else $ADMIN tenants create "$t" --allowed-clusters standalone && echo "tenant $t: created"; fi
done
