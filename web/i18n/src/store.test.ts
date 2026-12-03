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
import { createI18n, initialLanguage, type I18nOptions, type Language, type PackLoaders } from './store';

const LANGUAGES: Language[] = [
  { code: 'en', name: 'English', locale: 'en-IN' },
  { code: 'hi', name: 'हिन्दी', locale: 'hi-IN' },
  { code: 'ur', name: 'اردو', locale: 'ur-IN', dir: 'rtl' },
];

function memory(initial: Record<string, string> = {}) {
  const data = { ...initial };
  return { data, getItem: (k: string) => data[k] ?? null, setItem: (k: string, v: string) => { data[k] = v; } };
}

function root() {
  const attrs: Record<string, string> = {};
  return { attrs, setAttribute: (k: string, v: string) => { attrs[k] = v; } };
}

function setup(over: Partial<I18nOptions> = {}) {
  const problems: string[] = [];
  const storage = memory();
  const html = root();
  const i18n = createI18n({ languages: LANGUAGES, fallback: 'en', storageKey: 'app.language', storage, root: html, preferred: [],
    onProblem: (p) => problems.push(p), ...over });
  return { i18n, problems, storage, html };
}

/** A pack loader that resolves when told to, as a network fetch would. */
function deferred<T>() {
  let resolve!: (v: T) => void;
  let reject!: (e: unknown) => void;
  const promise = new Promise<T>((res, rej) => { resolve = res; reject = rej; });
  return { promise, resolve, reject };
}

describe('the starting language', () => {
  it('is the kept choice, else the first device language offered (by primary subtag too), else the fallback', () => {
    expect(initialLanguage(LANGUAGES, 'en', 'hi', ['en-US'])).toBe('hi');
    expect(initialLanguage(LANGUAGES, 'en', 'fr', ['fr-FR', 'hi-IN', 'en'])).toBe('hi');
    expect(initialLanguage(LANGUAGES, 'en', null, ['de-DE'])).toBe('en');
  });

  it('is set on the root element at once, with its direction', () => {
    const { html } = setup({ storage: memory({ 'app.language': 'ur' }) });
    expect(html.attrs).toEqual({ lang: 'ur', dir: 'rtl' });
  });

  it('refuses a fallback that is not offered', () => {
    expect(() => setup({ fallback: 'fr' })).toThrow(/fallback language "fr"/);
  });
});

describe('choosing a language', () => {
  it('keeps the choice, sets lang and dir, and tells the subscribers once', () => {
    const { i18n, storage, html } = setup();
    let told = 0;
    const before = i18n.snapshot();
    i18n.subscribe(() => told++);
    i18n.setLanguage('hi');
    expect(i18n.language()).toBe('hi');
    expect(i18n.locale()).toBe('hi-IN');
    expect(storage.data['app.language']).toBe('hi');
    expect(html.attrs).toEqual({ lang: 'hi', dir: 'ltr' });
    expect(told).toBe(1);
    expect(i18n.snapshot()).not.toBe(before);
    i18n.setLanguage('hi');
    expect(told).toBe(1); // no change, no news
  });

  it('ignores a language that is not offered, and says so', () => {
    const { i18n, problems } = setup();
    i18n.setLanguage('fr');
    expect(i18n.language()).toBe('en');
    expect(problems).toEqual(['"fr" is not an offered language']);
  });

  it('still works when storage is refused', () => {
    const refusing = { getItem: () => { throw new Error('denied'); }, setItem: () => { throw new Error('denied'); } };
    const { i18n } = setup({ storage: refusing });
    i18n.setLanguage('hi');
    expect(i18n.language()).toBe('hi');
  });
});

describe('packs and translation', () => {
  const en = { 'title': 'Patients', 'count': '{n, plural, one {# patient} other {# patients}}', 'only.en': 'Only in English' };
  const hi = { 'title': 'मरीज़', 'count': '{n, plural, one {# मरीज़} other {# मरीज़}}' };

  it('answers from a pack given as an object at once, and shows the key of an unknown message', () => {
    const { i18n, problems } = setup();
    i18n.prepare('app', { en });
    const t = i18n.translator('app');
    expect(i18n.ready('app')).toBe(true);
    expect(t('title')).toBe('Patients');
    expect(t('count', { n: 2 })).toBe('2 patients');
    expect(t('nope')).toBe('nope');
    expect(problems).toEqual(['app: "nope" is in no pack']);
  });

  it('loads the chosen language when it is chosen, answers in the fallback meanwhile, and re-renders when it arrives', async () => {
    const { i18n, problems } = setup();
    const hiPack = deferred<{ default: typeof hi }>();
    let loads = 0;
    const loaders: PackLoaders = { en, hi: () => { loads++; return hiPack.promise; } };
    i18n.prepare('app', loaders);
    let told = 0;
    i18n.subscribe(() => told++);

    i18n.setLanguage('hi');
    expect(i18n.ready('app')).toBe(false);
    expect(i18n.translator('app')('title')).toBe('Patients'); // the fallback while Hindi loads
    expect(problems).toEqual([]); // still loading is not missing
    void i18n.load('app'); // a second ask while loading does not fetch again
    expect(loads).toBe(1);

    hiPack.resolve({ default: hi });
    await i18n.load('app');
    expect(i18n.ready('app')).toBe(true);
    expect(told).toBe(2); // chosen, then loaded
    const t = i18n.translator('app');
    expect(t('title')).toBe('मरीज़');
    expect(t('count', { n: 1 })).toBe('1 मरीज़');
    // a key not yet translated shows in the fallback language, and is reported once
    expect(t('only.en')).toBe('Only in English');
    t('only.en');
    expect(problems).toEqual(['app: "only.en" is missing in hi']);
  });

  it('a pack that fails to load leaves the fallback showing, is reported, and is tried again next time', async () => {
    const { i18n, problems } = setup();
    let attempt = 0;
    i18n.prepare('app', { en, hi: () => (++attempt === 1 ? Promise.reject(new Error('offline')) : Promise.resolve(hi)) });
    i18n.setLanguage('hi');
    await i18n.load('app');
    expect(i18n.translator('app')('title')).toBe('Patients');
    expect(problems).toEqual(['the hi pack of app could not be loaded']);
    await i18n.load('app');
    expect(i18n.translator('app')('title')).toBe('मरीज़'); // a module without a default export is the pack itself
  });

  it('keeps namespaces apart: a remote\'s keys never answer for the shell', () => {
    const { i18n } = setup();
    i18n.prepare('shell', { en: { title: 'OneGreenHealth' } });
    i18n.prepare('sample', { en: { title: 'Sample' } });
    expect(i18n.translator('shell')('title')).toBe('OneGreenHealth');
    expect(i18n.translator('sample')('title')).toBe('Sample');
  });

  it('a namespace with no pack for the chosen language is ready and shows the fallback without a problem per key', () => {
    const { i18n, problems } = setup();
    i18n.prepare('app', { en });
    i18n.setLanguage('ur');
    expect(i18n.ready('app')).toBe(true);
    expect(i18n.translator('app')('title')).toBe('Patients');
    expect(problems).toEqual([]);
  });

  it('formats numbers and dates for the current language', () => {
    const { i18n } = setup();
    expect(i18n.formatNumber(1234567)).toBe('12,34,567');
    i18n.setLanguage('hi');
    expect(i18n.formatDate(new Date(Date.UTC(2026, 11, 3)), { timeZone: 'UTC', month: 'long' })).toBe('दिसंबर');
  });
});
