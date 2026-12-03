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

// The contrast check reads the tokens and refuses what it must. The browser checks (axe, keyboard, focus, target size, reflow) are
// e2e/a11y.spec.ts.
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
// @ts-expect-error a plain JavaScript tool, run by node too
import { check, contrast, PAIRS, readThemes } from '../tools/contrast-check.mjs';
import { applyTheme, storedTheme } from './theme';

const tokens = readFileSync(join(import.meta.dirname, 'tokens.css'), 'utf8');

describe('colour contrast', () => {
  it('is computed as WCAG defines it', () => {
    expect(contrast('#000000', '#ffffff')).toBeCloseTo(21, 5);
    expect(contrast('#fff', '#000')).toBeCloseTo(21, 5);
    expect(contrast('#777777', '#ffffff')).toBeCloseTo(4.48, 2);
    expect(contrast('#767676', '#ffffff')).toBeGreaterThanOrEqual(4.5);
  });

  it('of the tokens meets AA in the light and the dark theme', () => {
    expect(check([tokens])).toEqual([]);
  });

  it('reads both themes, each with every colour token, and the device setting the same as dark', () => {
    const t = readThemes([tokens]);
    expect(Object.keys(t.light).length).toBeGreaterThanOrEqual(new Set(PAIRS.flatMap(([f, b]: string[]) => [f, b])).size);
    expect(t.dark).toEqual(t.device);
    expect(t.dark.bg).not.toBe(t.light.bg);
  });

  it('refuses a product override that fails, naming the pair and the ratio', () => {
    const problems = check([tokens, ':root { --tz-color-accent: #6b9bff; }']);
    expect(problems).toContainEqual(expect.stringMatching(/^light: accent on bg \(links\) is 2\.\d\d:1, needs 4\.5:1$/));
  });

  it('refuses a colour it cannot read, and dark values that differ by how dark was chosen', () => {
    expect(check([tokens, ':root { --tz-color-text: rgb(0 0 0); }'])).toContainEqual(expect.stringMatching(/not a hex colour/));
    expect(check([tokens, ":root[data-tz-theme='dark'] { --tz-color-bg: #000000; }"]))
      .toContainEqual(expect.stringMatching(/--tz-color-bg is #000000 in the dark theme but #121418 by the device setting/));
  });

  it('accepts a product override that meets AA in both themes', () => {
    const brand = `:root { --tz-color-accent: #1b6b3a; }
      :root[data-tz-theme='dark'] { --tz-color-accent: #6fcf8f; --tz-color-on-accent: #0c140f; }
      @media (prefers-color-scheme: dark) { :root:not([data-tz-theme]) { --tz-color-accent: #6fcf8f; --tz-color-on-accent: #0c140f; } }`;
    expect(check([tokens, brand])).toEqual([]);
  });
});

describe('the theme choice', () => {
  const store = () => {
    const data = new Map<string, string>();
    return { getItem: (k: string) => data.get(k) ?? null, setItem: (k: string, v: string) => void data.set(k, v), removeItem: (k: string) => void data.delete(k) };
  };
  const element = () => {
    const attrs = new Map<string, string>();
    return { attrs, setAttribute: (k: string, v: string) => void attrs.set(k, v), removeAttribute: (k: string) => void attrs.delete(k) };
  };

  it('sets the attribute the tokens follow, keeps the choice, and follows the device by default', () => {
    const storage = store();
    const root = element();
    expect(storedTheme('p.theme', storage)).toBe('system');
    applyTheme('dark', 'p.theme', root, storage);
    expect(root.attrs.get('data-tz-theme')).toBe('dark');
    expect(storedTheme('p.theme', storage)).toBe('dark');
    applyTheme('system', 'p.theme', root, storage);
    expect(root.attrs.has('data-tz-theme')).toBe(false);
    expect(storedTheme('p.theme', storage)).toBe('system');
  });

  it('ignores a stored value it does not know', () => {
    const storage = store();
    storage.setItem('p.theme', 'neon');
    expect(storedTheme('p.theme', storage)).toBe('system');
  });
});
