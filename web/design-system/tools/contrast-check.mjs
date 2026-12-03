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
 * The colour tokens meet WCAG 2.2 AA contrast, in the light and the dark theme: text 4.5:1 (1.4.3), the boundaries of controls and
 * the focus indicator 3:1 (1.4.11). Reads tokens.css, then any product stylesheets that override tokens (later wins, as in the
 * browser), and checks every pair below. It also refuses a colour token that is not a hex value (it cannot be checked) and dark
 * values that differ between the data-tz-theme="dark" block and the device-setting block.
 *
 *   node tools/contrast-check.mjs [product.css ...]        exits 1 on any problem
 */
import { readFileSync, realpathSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const TOKENS = join(dirname(fileURLToPath(import.meta.url)), '..', 'src', 'tokens.css');

/** foreground, background, the least ratio, and why */
export const PAIRS = [
  ['text', 'bg', 4.5, 'body text'],
  ['text', 'surface', 4.5, 'text on a surface'],
  ['text-muted', 'bg', 4.5, 'hints and placeholders'],
  ['text-muted', 'surface', 4.5, 'hints on a surface, disabled labels'],
  ['accent', 'bg', 4.5, 'links'],
  ['on-accent', 'accent', 4.5, 'primary button text'],
  ['danger', 'bg', 4.5, 'error messages'],
  ['on-danger', 'danger', 4.5, 'danger button text'],
  ['text', 'accent-subtle', 4.5, 'a selected option, an info alert'],
  ['text', 'danger-subtle', 4.5, 'a danger alert'],
  ['text', 'success-subtle', 4.5, 'a success alert'],
  ['text', 'warning-subtle', 4.5, 'a warning alert'],
  ['text', 'info-subtle', 4.5, 'an info alert'],
  ['border-strong', 'bg', 3, 'the boundary of an input, a select, a checkbox'],
  ['danger', 'bg', 3, 'the boundary of an invalid input'],
  ['focus', 'bg', 3, 'the focus indicator'],
  ['focus', 'surface', 3, 'the focus indicator on a surface'],
  ['accent', 'bg', 3, 'a checked checkbox'],
];

/** The relative luminance of a hex colour (WCAG 2.2). */
function luminance(hex) {
  const h = hex.length === 4 ? [...hex.slice(1)].map((c) => c + c).join('') : hex.slice(1);
  const [r, g, b] = [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** The contrast ratio of two hex colours, 1 to 21. */
export function contrast(a, b) {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
}

/** --tz-color-* declarations per theme: light (:root), dark (the attribute block) and device (the prefers-color-scheme block). */
export function readThemes(cssTexts) {
  const themes = { light: {}, dark: {}, device: {} };
  for (const css of cssTexts) {
    const text = css.replace(/\/\*[\s\S]*?\*\//g, '');
    const media = /@media\s*\(prefers-color-scheme:\s*dark\)\s*\{([\s\S]*?\})\s*\}/g;
    for (const m of text.matchAll(media)) collect(m[1], themes.device);
    const rest = text.replace(media, '');
    for (const m of rest.matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
      const selector = m[1].trim();
      if (/data-tz-theme=['"]?dark/.test(selector)) collect(m[2], themes.dark);
      else if (/^:root$/.test(selector)) collect(m[2], themes.light);
    }
  }
  // a theme inherits what it does not set from light (the cascade: :root applies in every theme)
  for (const t of ['dark', 'device']) themes[t] = { ...themes.light, ...themes[t] };
  return themes;
}

function collect(block, into) {
  for (const d of block.matchAll(/--tz-color-([a-z-]+)\s*:\s*([^;]+);/g)) into[d[1]] = d[2].trim();
}

export function check(cssTexts) {
  const problems = [];
  const themes = readThemes(cssTexts);
  for (const [name, tokens] of Object.entries(themes)) {
    for (const [token, value] of Object.entries(tokens)) {
      if (!/^#([0-9a-f]{3}|[0-9a-f]{6})$/i.test(value)) problems.push(`${name}: --tz-color-${token} is "${value}", not a hex colour the check can read`);
    }
  }
  for (const token of new Set([...Object.keys(themes.dark), ...Object.keys(themes.device)])) {
    if (themes.dark[token] !== themes.device[token]) {
      problems.push(`--tz-color-${token} is ${themes.dark[token]} in the dark theme but ${themes.device[token]} by the device setting`);
    }
  }
  for (const name of ['light', 'dark']) {
    const t = themes[name];
    for (const [fg, bg, min, why] of PAIRS) {
      if (!t[fg] || !t[bg]) { problems.push(`${name}: --tz-color-${!t[fg] ? fg : bg} is not set`); continue; }
      if (!/^#/.test(t[fg]) || !/^#/.test(t[bg])) continue;
      const ratio = contrast(t[fg], t[bg]);
      if (ratio < min) problems.push(`${name}: ${fg} on ${bg} (${why}) is ${ratio.toFixed(2)}:1, needs ${min}:1`);
    }
  }
  return problems;
}

// run as a command, also through a product's node_modules link (the entry path is the link, this module's URL its target)
if (process.argv[1] && realpathSync(process.argv[1]) === realpathSync(fileURLToPath(import.meta.url))) {
  const files = [TOKENS, ...process.argv.slice(2)];
  const problems = check(files.map((f) => readFileSync(f, 'utf8')));
  if (problems.length) {
    console.log(`Colour contrast: ${problems.length} problem(s):`);
    problems.forEach((p) => console.log(`  ${p}`));
    process.exit(1);
  }
  console.log(`Colour contrast meets WCAG 2.2 AA in the light and dark themes (${PAIRS.length} pairs; ${files.length} stylesheet(s)).`);
}
