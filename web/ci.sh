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

# The checks of the web libraries (docs/design-system.md), in the pinned Playwright image so the browsers match @playwright/test:
# the lockfile installs as it is, every package type-checks, the colour tokens meet AA contrast, unit tests, and the accessibility
# tests in Chromium, Firefox and WebKit. Run from anywhere: bash web/ci.sh. node_modules and the pnpm store stay in the container
# and a Docker volume, never in the working tree.
set -eu
PLAYWRIGHT_IMAGE=mcr.microsoft.com/playwright:v1.65.1-noble

if [ -z "${TZ_WEB_IN_CONTAINER:-}" ]; then
  root=$(cd "$(dirname "$0")/.." && pwd)
  if command -v cygpath >/dev/null 2>&1; then root=$(cygpath -m "$root"); fi
  MSYS_NO_PATHCONV=1 exec docker run --rm -e TZ_WEB_IN_CONTAINER=1 -e TZ_WEB_A11Y_ARGS -v "$root:/src:ro" -v techeazy-web-pnpm-store:/pnpm-store "$PLAYWRIGHT_IMAGE" bash /src/web/ci.sh
fi

want=$(sed -n 's/^  "@playwright\/test": //p' /src/web/pnpm-workspace.yaml)
case "$PLAYWRIGHT_IMAGE" in *":v$want-"*) ;; *) echo "the image ($PLAYWRIGHT_IMAGE) is not @playwright/test $want from the catalog"; exit 1 ;; esac
rm -rf /work && mkdir -p /work
tar -C /src --exclude='node_modules' --exclude='test-results' -cf - web | tar -xf - -C /work
cd /work/web
export CI=true
npm install --global --silent --no-audit --no-fund --ignore-scripts "pnpm@$(node -p "require('./package.json').packageManager.replace(/^pnpm@/, '')")"
pnpm install --frozen-lockfile --store-dir /pnpm-store --reporter=append-only >/dev/null
pnpm -r --reporter-hide-prefix check
node design-system/tools/contrast-check.mjs
pnpm -r --reporter-hide-prefix test
pnpm -r --reporter-hide-prefix a11y ${TZ_WEB_A11Y_ARGS:-}
