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

// The message syntax of a language pack: a subset of ICU MessageFormat, enough for a user interface and small enough to check.
//   Hello {name}                                    a value, put in as text (never as markup)
//   {count, plural, =0 {No items} one {# item} other {# items}}
//                                                   a plural: an exact number (=0), else the language's plural category (Intl
//                                                   .PluralRules: zero, one, two, few, many, other); "other" is required; # is the
//                                                   number, formatted for the language
// Braces are syntax only: a message cannot show a literal brace. Plain JavaScript so the pack check (tools/pack-check.mjs) and the
// runtime parse the same way.

const NAME = /[A-Za-z_][A-Za-z0-9_]*/y;
const SELECTOR = /=[0-9]+|zero|one|two|few|many|other/y;
const SPACE = /\s*/y;

/** Parses a message; throws a SyntaxError that says where. */
export function parse(message) {
  let at = 0;

  function fail(what) {
    const where = at >= message.length ? 'at the end' : `at character ${at + 1}`;
    throw new SyntaxError(`${what} ${where} of "${message}"`);
  }
  function match(re) {
    re.lastIndex = at;
    const m = re.exec(message);
    if (!m) return null;
    at = re.lastIndex;
    return m[0];
  }
  function skipSpace() {
    match(SPACE);
  }
  function expect(char) {
    if (message[at] !== char) fail(`"${char}" expected`);
    at++;
  }

  function nodes(inPlural) {
    const out = [];
    let text = '';
    const flush = () => { if (text) { out.push({ type: 'text', value: text }); text = ''; } };
    while (at < message.length) {
      const c = message[at];
      if (c === '{') {
        flush();
        at++;
        out.push(argument());
      } else if (c === '}') {
        if (!inPlural) fail('a "}" with no "{"');
        break;
      } else if (c === '#' && inPlural) {
        flush();
        out.push({ type: 'number' });
        at++;
      } else {
        text += c;
        at++;
      }
    }
    flush();
    return out;
  }

  function argument() {
    skipSpace();
    const name = match(NAME);
    if (!name) fail('a name expected');
    skipSpace();
    if (message[at] === '}') {
      at++;
      return { type: 'value', name };
    }
    if (at >= message.length) fail('"}" expected');
    if (message[at] !== ',') fail('"}" or ", plural," expected');
    at++;
    skipSpace();
    if (match(NAME) !== 'plural') fail('only "plural" is a known kind');
    skipSpace();
    expect(',');
    const options = {};
    for (;;) {
      skipSpace();
      if (message[at] === '}') { at++; break; }
      const selector = match(SELECTOR);
      if (!selector) fail('a plural category (zero, one, two, few, many, other) or =<number> expected');
      if (selector in options) fail(`"${selector}" given twice`);
      skipSpace();
      expect('{');
      options[selector] = nodes(true);
      expect('}');
    }
    if (!options.other) fail(`the plural of "${name}" has no "other"`);
    return { type: 'plural', name, options };
  }

  const result = nodes(false);
  if (at < message.length) fail('unexpected "}"');
  return result;
}

/** The names a message takes, each as "name" or "name:plural": two languages of one message must take the same. */
export function argumentsOf(nodes, into = new Set()) {
  for (const node of nodes) {
    if (node.type === 'value') into.add(node.name);
    if (node.type === 'plural') {
      into.add(`${node.name}:plural`);
      for (const option of Object.values(node.options)) argumentsOf(option, into);
    }
  }
  return into;
}

const numberFormats = new Map();
const pluralRules = new Map();
function numberFormat(locale) {
  if (!numberFormats.has(locale)) numberFormats.set(locale, new Intl.NumberFormat(locale));
  return numberFormats.get(locale);
}
function pluralRule(locale) {
  if (!pluralRules.has(locale)) pluralRules.set(locale, new Intl.PluralRules(locale));
  return pluralRules.get(locale);
}

function render(nodes, values, locale, count) {
  let out = '';
  for (const node of nodes) {
    if (node.type === 'text') out += node.value;
    else if (node.type === 'number') out += numberFormat(locale).format(count);
    else if (node.type === 'value') {
      const value = values[node.name];
      // a missing value shows as its name, so it is seen and fixed, never as "undefined"
      out += value === undefined || value === null ? `{${node.name}}` : typeof value === 'number' ? numberFormat(locale).format(value) : String(value);
    } else {
      const n = Number(values[node.name]);
      const option = node.options[`=${n}`] ?? node.options[Number.isFinite(n) ? pluralRule(locale).select(n) : 'other'] ?? node.options.other;
      out += render(option, values, locale, n);
    }
  }
  return out;
}

const parsed = new Map();

/** Formats a message for a locale. A message that does not parse is returned as written (the pack check refuses it first). */
export function format(message, values = {}, locale = 'en') {
  let nodes = parsed.get(message);
  if (!nodes) {
    try {
      nodes = parse(message);
    } catch {
      nodes = [{ type: 'text', value: message }];
    }
    parsed.set(message, nodes);
  }
  return render(nodes, values, locale, 0);
}
