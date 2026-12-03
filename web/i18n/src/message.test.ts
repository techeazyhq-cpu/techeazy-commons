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
import { argumentsOf, format, parse } from './message.mjs';

const ITEMS = '{count, plural, =0 {No items} one {# item} other {# items}}';

describe('message format', () => {
  it('puts values in as text, and shows a missing value by its name', () => {
    expect(format('Hello {name}', { name: 'Asha' })).toBe('Hello Asha');
    expect(format('Hello { name }', { name: '<b>Asha</b>' })).toBe('Hello <b>Asha</b>'); // text; React escapes it when rendered
    expect(format('Hello {name}', {})).toBe('Hello {name}');
  });

  it('chooses the exact number first, then the plural category of the language', () => {
    expect(format(ITEMS, { count: 0 }, 'en')).toBe('No items');
    expect(format(ITEMS, { count: 1 }, 'en')).toBe('1 item');
    expect(format(ITEMS, { count: 2 }, 'en')).toBe('2 items');
    // Hindi: 0 and 1 are both "one", and the number is formatted the Indian way
    const hi = '{count, plural, one {# वस्तु} other {# वस्तुएँ}}';
    expect(format(hi, { count: 0 }, 'hi-IN')).toBe('0 वस्तु');
    expect(format(hi, { count: 1 }, 'hi-IN')).toBe('1 वस्तु');
    expect(format(hi, { count: 100000 }, 'hi-IN')).toBe('1,00,000 वस्तुएँ');
  });

  it('formats a number value for the locale, and a plural inside a plural numbers the inner one', () => {
    expect(format('{n} rupees', { n: 1234567 }, 'en-IN')).toBe('12,34,567 rupees');
    const nested = '{a, plural, one {# file in {b, plural, one {# folder} other {# folders}}} other {# files in {b, plural, one {# folder} other {# folders}}}}';
    expect(format(nested, { a: 3, b: 1 }, 'en')).toBe('3 files in 1 folder');
  });

  it('a non-number plural takes "other"', () => {
    expect(format(ITEMS, { count: 'many' }, 'en')).toBe('NaN items');
  });

  it('refuses what it cannot read, saying where', () => {
    expect(() => parse('Hello {name')).toThrow(/"}" expected/);
    expect(() => parse('Hello name}')).toThrow(/a "}" with no "{"/);
    expect(() => parse('{count, select, a {x} other {y}}')).toThrow(/only "plural"/);
    expect(() => parse('{count, plural, one {# item}}')).toThrow(/no "other"/);
    expect(() => parse('{count, plural, one {a} one {b} other {c}}')).toThrow(/given twice/);
    expect(() => parse('{1abc}')).toThrow(/a name expected/);
  });

  it('a message that does not parse is shown as written rather than breaking the screen', () => {
    expect(format('Hello {name')).toBe('Hello {name');
  });

  it('lists the values and plurals a message takes', () => {
    expect([...argumentsOf(parse(`Hi {name}, ${ITEMS}`))].sort()).toEqual(['count:plural', 'name']);
  });
});
