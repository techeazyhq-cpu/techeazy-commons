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

import { describe, expect, it } from 'vitest';
// @ts-expect-error a plain JavaScript tool, run by node too
import { checkPacks } from './pack-check.mjs';

const en = { 'title': 'Patients', 'greet': 'Hello {name}', 'count': '{n, plural, one {# patient} other {# patients}}' };
const hi = { 'title': 'मरीज़', 'greet': 'नमस्ते {name}', 'count': '{n, plural, one {# मरीज़} other {# मरीज़}}' };

describe('the pack check', () => {
  it('passes complete, consistent packs', () => {
    expect(checkPacks({ en, hi }, 'en', ['en', 'hi'])).toEqual([]);
  });

  it('finds a missing key, a key left over after a rename, and a missing language', () => {
    const { title: _, ...withoutTitle } = hi;
    expect(checkPacks({ en, hi: { ...withoutTitle, heading: 'शीर्षक' } }, 'en', ['en', 'hi', 'ta'])).toEqual([
      'ta: no pack',
      'hi: "title" is missing',
      'hi: "heading" is not in en',
    ]);
  });

  it('finds a translation that drops or invents a value, or turns a plural into a value', () => {
    expect(checkPacks({ en, hi: { ...hi, greet: 'नमस्ते {naam}', count: '{n} मरीज़' } }, 'en')).toEqual([
      'hi: "greet" takes {naam}, en takes {name}',
      'hi: "count" takes {n}, en takes {n:plural}',
    ]);
  });

  it('finds a plural without every category of its language, a message that does not parse, and a nested pack', () => {
    expect(checkPacks({ en: { ...en, count: '{n, plural, other {# patients}}' }, hi: { ...hi, greet: 'नमस्ते {name', title: { a: 'b' } } }, 'en'))
      .toEqual([
        'en: "count": the plural of "n" has no one',
        'hi: "title" is not a string (packs are flat: "page.title", not nested objects)',
        'hi: "greet": "}" expected at the end of "नमस्ते {name"',
      ]);
  });

  it('needs the fallback language', () => {
    expect(checkPacks({ hi }, 'en')).toEqual(['en: no pack for the fallback language']);
  });
});
