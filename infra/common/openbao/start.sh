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
# Starts OpenBao for development and leaves it ready: on the first start it initialises the store with one unseal key, and on every
# start it unseals it, makes sure the development token exists, and creates the Transit mounts in keys.conf that are missing. The
# unseal key and the root token are kept on the volume, next to the keys they protect: development only, so the keys (and the data
# sealed under them in a product's development database) survive a restart.
set -eu
export BAO_ADDR=http://127.0.0.1:8200
state=/openbao/file/common-init.json
bao server -config=/common/openbao/config.hcl &
server=$!

# `bao status` exits 2 while sealed, 1 while it cannot answer yet
until bao status >/dev/null 2>&1 || [ $? -eq 2 ]; do sleep 1; done

if [ ! -s "$state" ]; then
  bao operator init -key-shares=1 -key-threshold=1 -format=json > "$state.tmp"
  mv "$state.tmp" "$state"
fi
field() { tr -d '\n ' < "$state" | sed -n "s/.*\"$1\":\[*\"\([^\"]*\)\".*/\1/p"; }
bao operator unseal "$(field unseal_keys_b64)" >/dev/null
BAO_TOKEN=$(field root_token)
export BAO_TOKEN

# the token products use in development: a fixed id, so each product's configuration can name it
if ! bao token lookup "$COMMON_KEYS_TOKEN" >/dev/null 2>&1; then
  bao token create -id="$COMMON_KEYS_TOKEN" -policy=root -orphan -no-default-policy >/dev/null
fi
for mount in $(grep -v '^[[:space:]]*#' /common/keys.conf); do
  bao secrets list -format=json | grep -q "\"$mount/\"" || bao secrets enable -path="$mount" transit >/dev/null
done
for mount in $(grep -v '^[[:space:]]*#' /common/kv.conf); do
  bao secrets list -format=json | grep -q "\"$mount/\"" || bao secrets enable -path="$mount" -version=2 kv >/dev/null
done
touch /tmp/ready
wait "$server"
