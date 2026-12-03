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
 * Checks the language packs of a namespace (a directory of <language>.json files) before they ship:
 *   - each pack is a flat JSON object of strings, and every message parses (src/message.mjs);
 *   - every language has exactly the fallback language's keys: none missing, none left over after a key was renamed;
 *   - a message takes the same values and plurals in every language, so a translation never drops or invents one;
 *   - a plural names every category its language has (Intl.PluralRules: Hindi and English "one" and "other"), so no "1 items";
 *   - with --languages, every listed language has a pack.
 *
 *   node tools/pack-check.mjs <dir>... [--fallback en] [--languages en,hi]     exit 1 on any problem
 */
import { readdirSync, readFileSync, realpathSync } from 'node:fs';
import { basename, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { argumentsOf, parse } from '../src/message.mjs';

function plurals(nodes, into = []) {
  for (const node of nodes) {
    if (node.type === 'plural') {
      into.push(node);
      for (const option of Object.values(node.options)) plurals(option, into);
    }
  }
  return into;
}

/** The problems of one namespace's packs, by language code; empty when they are fit to ship. */
export function checkPacks(packs, fallback, required = []) {
  const problems = [];
  const base = packs[fallback];
  for (const code of required) if (!packs[code]) problems.push(`${code}: no pack`);
  if (!base) return [...problems, `${fallback}: no pack for the fallback language`];

  const parsed = {};
  for (const [code, pack] of Object.entries(packs)) {
    parsed[code] = {};
    if (!pack || typeof pack !== 'object' || Array.isArray(pack)) {
      problems.push(`${code}: not a JSON object of messages`);
      continue;
    }
    let categories;
    try {
      categories = new Intl.PluralRules(code).resolvedOptions().pluralCategories;
    } catch {
      problems.push(`${code}: not a language code Intl knows`);
      categories = ['other'];
    }
    for (const [key, message] of Object.entries(pack)) {
      if (typeof message !== 'string') {
        problems.push(`${code}: "${key}" is not a string (packs are flat: "page.title", not nested objects)`);
        continue;
      }
      try {
        parsed[code][key] = parse(message);
      } catch (e) {
        problems.push(`${code}: "${key}": ${e.message}`);
        continue;
      }
      for (const plural of plurals(parsed[code][key])) {
        const missing = categories.filter((c) => !(c in plural.options));
        if (missing.length) problems.push(`${code}: "${key}": the plural of "${plural.name}" has no ${missing.join(', ')}`);
      }
    }
  }

  for (const [code, pack] of Object.entries(packs)) {
    if (code === fallback || !pack || typeof pack !== 'object') continue;
    for (const key of Object.keys(base)) if (!(key in pack)) problems.push(`${code}: "${key}" is missing`);
    for (const key of Object.keys(pack)) if (!(key in base)) problems.push(`${code}: "${key}" is not in ${fallback}`);
    for (const key of Object.keys(pack)) {
      const mine = parsed[code][key];
      const theirs = parsed[fallback][key];
      if (!mine || !theirs) continue;
      const a = [...argumentsOf(mine)].sort().join(', ');
      const b = [...argumentsOf(theirs)].sort().join(', ');
      if (a !== b) problems.push(`${code}: "${key}" takes {${a}}, ${fallback} takes {${b}}`);
    }
  }
  return problems;
}

/** Reads <dir>/<code>.json for every pack in the directory. */
export function readPacks(dir) {
  const packs = {};
  for (const file of readdirSync(dir).filter((f) => f.endsWith('.json')).sort()) {
    const code = basename(file, '.json');
    try {
      packs[code] = JSON.parse(readFileSync(join(dir, file), 'utf8'));
    } catch (e) {
      packs[code] = null;
      console.error(`${join(dir, file)}: not JSON (${e.message})`);
    }
  }
  return packs;
}

// real paths: a product runs it through node_modules, a link to this file
if (process.argv[1] && realpathSync(process.argv[1]) === realpathSync(fileURLToPath(import.meta.url))) {
  const args = process.argv.slice(2);
  let fallback = 'en';
  let required = [];
  const dirs = [];
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--fallback') fallback = args[++i];
    else if (args[i] === '--languages') required = args[++i].split(',').filter(Boolean);
    else dirs.push(args[i]);
  }
  if (!dirs.length) {
    console.error('usage: node pack-check.mjs <dir>... [--fallback en] [--languages en,hi]');
    process.exit(2);
  }
  let count = 0;
  let failed = false;
  for (const dir of dirs) {
    const packs = readPacks(dir);
    const problems = checkPacks(packs, fallback, required);
    if (Object.values(packs).includes(null)) failed = true;
    for (const problem of problems) console.error(`${dir}: ${problem}`);
    if (problems.length) failed = true;
    count += Object.keys(packs).length;
  }
  if (failed) process.exit(1);
  console.log(`The language packs are complete and consistent: ${count} pack(s) in ${dirs.length} namespace(s).`);
}
