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

import { format, type MessageValues } from './message.mjs';

/** A language the product offers: its code (BCP 47, "hi"), its own name ("हिन्दी"), the locale for numbers and dates ("hi-IN"). */
export interface Language {
  code: string;
  name: string;
  locale: string;
  dir?: 'ltr' | 'rtl';
}

/** A language pack: message key to message (message.mjs syntax). Flat: "header.signOut", not nested objects. */
export type Pack = Readonly<Record<string, string>>;

/**
 * The packs of one namespace (a remote, the shell), by language code. A pack given as an object is there at once: give the fallback
 * language that way, so a screen never waits for its first words. A pack given as a function is loaded when its language is chosen,
 * one chunk per language (`() => import('./i18n/hi.json')`).
 */
export type PackLoaders = Readonly<Record<string, Pack | (() => Promise<Pack | { default: Pack }>)>>;

export type Translate = (key: string, values?: MessageValues) => string;

export interface I18nOptions {
  languages: readonly Language[];
  /** the language every pack has in full; a key missing elsewhere shows in this language */
  fallback: string;
  /** where the user's choice is kept (a display preference, not personal data); null keeps nothing */
  storageKey: string | null;
  storage?: Pick<Storage, 'getItem' | 'setItem'> | null;
  /** gets lang and dir when the language changes; null for none */
  root?: Pick<Element, 'setAttribute'> | null;
  /** the device's languages, in order (navigator.languages): the first one offered is chosen when the user has chosen none */
  preferred?: readonly string[];
  /** told of a missing key or a pack that did not load: the namespace and key only, never values */
  onProblem?: (problem: string) => void;
}

export interface I18n {
  readonly languages: readonly Language[];
  readonly fallback: string;
  /** the code of the current language */
  language(): string;
  /** the current language's locale, for Intl */
  locale(): string;
  /** chooses a language: keeps the choice, sets lang and dir, loads every namespace's pack for it, and tells the subscribers */
  setLanguage(code: string): void;
  subscribe(listener: () => void): () => void;
  /** changes whenever what a translator returns can change: for useSyncExternalStore */
  snapshot(): string;
  /** makes a namespace's packs known; idempotent. Packs given as objects are usable at once. */
  prepare(namespace: string, loaders: PackLoaders): void;
  /** loads a prepared namespace's packs for the current and the fallback language */
  load(namespace: string): Promise<void>;
  /** whether the current language's pack of the namespace is there (or the namespace has none for it) */
  ready(namespace: string): boolean;
  translator(namespace: string): Translate;
  formatNumber(value: number, options?: Intl.NumberFormatOptions): string;
  formatDate(value: Date | number, options?: Intl.DateTimeFormatOptions): string;
}

function browserStorage(): Pick<Storage, 'getItem' | 'setItem'> | null {
  try {
    return typeof window === 'undefined' ? null : window.localStorage;
  } catch {
    return null; // storage refused (privacy settings): the choice lasts for the page only
  }
}

/** The language to start in: the user's kept choice, else the first of the device's languages offered, else the fallback. */
export function initialLanguage(languages: readonly Language[], fallback: string, stored: string | null, preferred: readonly string[]): string {
  const offered = new Set(languages.map((l) => l.code));
  if (stored && offered.has(stored)) return stored;
  for (const tag of preferred) {
    if (offered.has(tag)) return tag;
    const primary = tag.split('-')[0].toLowerCase();
    if (offered.has(primary)) return primary;
  }
  return fallback;
}

export function createI18n(options: I18nOptions): I18n {
  const { languages, fallback, storageKey } = options;
  if (!languages.some((l) => l.code === fallback)) throw new Error(`the fallback language "${fallback}" is not one of the languages`);
  const storage = options.storage === undefined ? browserStorage() : options.storage;
  const root = options.root === undefined ? (typeof document === 'undefined' ? null : document.documentElement) : options.root;
  const preferred = options.preferred ?? (typeof navigator === 'undefined' ? [] : navigator.languages ?? []);
  const onProblem = options.onProblem ?? ((problem: string) => console.warn(`i18n: ${problem}`));

  let stored: string | null = null;
  try {
    stored = storageKey && storage ? storage.getItem(storageKey) : null;
  } catch {
    stored = null;
  }
  let current = initialLanguage(languages, fallback, stored, preferred);
  let version = 0;
  const listeners = new Set<() => void>();
  const loaders = new Map<string, PackLoaders>();
  const packs = new Map<string, Pack>();
  const pending = new Map<string, Promise<void>>();
  const reported = new Set<string>();

  const byCode = (code: string) => languages.find((l) => l.code === code)!;
  const keyOf = (namespace: string, code: string) => `${namespace}\u0000${code}`;
  const changed = () => {
    version++;
    for (const listener of [...listeners]) listener();
  };
  const report = (problem: string) => {
    if (reported.has(problem)) return;
    reported.add(problem);
    onProblem(problem);
  };
  const apply = () => {
    const language = byCode(current);
    root?.setAttribute('lang', language.code);
    root?.setAttribute('dir', language.dir ?? 'ltr');
  };

  function ensure(namespace: string, code: string): Promise<void> {
    const key = keyOf(namespace, code);
    if (packs.has(key)) return Promise.resolve();
    const source = loaders.get(namespace)?.[code];
    if (!source) return Promise.resolve();
    if (typeof source !== 'function') {
      packs.set(key, source);
      return Promise.resolve();
    }
    let loading = pending.get(key);
    if (!loading) {
      loading = source().then(
        (module) => {
          const pack = (module as { default?: unknown }).default;
          packs.set(key, (pack && typeof pack === 'object' ? pack : module) as Pack);
        },
        // not kept: the next load tries again; meanwhile the fallback language shows
        () => report(`the ${code} pack of ${namespace} could not be loaded`),
      ).finally(() => {
        pending.delete(key);
        changed();
      });
      pending.set(key, loading);
    }
    return loading;
  }

  apply();

  return {
    languages,
    fallback,
    language: () => current,
    locale: () => byCode(current).locale,
    setLanguage(code) {
      if (code === current) return;
      if (!languages.some((l) => l.code === code)) {
        report(`"${code}" is not an offered language`);
        return;
      }
      current = code;
      try {
        if (storageKey && storage) storage.setItem(storageKey, code);
      } catch {
        // the choice lasts for the page only
      }
      apply();
      changed();
      for (const namespace of loaders.keys()) void ensure(namespace, code);
    },
    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    snapshot: () => `${current}|${version}`,
    prepare(namespace, given) {
      if (loaders.has(namespace)) return;
      loaders.set(namespace, given);
      for (const [code, source] of Object.entries(given)) {
        if (typeof source !== 'function') packs.set(keyOf(namespace, code), source);
      }
    },
    load(namespace) {
      return Promise.all([ensure(namespace, current), ensure(namespace, fallback)]).then(() => undefined);
    },
    ready(namespace) {
      return packs.has(keyOf(namespace, current)) || !loaders.get(namespace)?.[current];
    },
    translator(namespace) {
      const code = current;
      const locale = byCode(code).locale;
      const pack = packs.get(keyOf(namespace, code));
      const fallbackPack = packs.get(keyOf(namespace, fallback));
      return (key, values) => {
        const message = pack?.[key];
        if (message !== undefined) return format(message, values, locale);
        const inFallback = fallbackPack?.[key];
        if (inFallback !== undefined) {
          // a pack still loading is not a missing key
          if (pack) report(`${namespace}: "${key}" is missing in ${code}`);
          return format(inFallback, values, byCode(fallback).locale);
        }
        if (fallbackPack) report(`${namespace}: "${key}" is in no pack`);
        return key;
      };
    },
    formatNumber: (value, opts) => new Intl.NumberFormat(byCode(current).locale, opts).format(value),
    formatDate: (value, opts) => new Intl.DateTimeFormat(byCode(current).locale, opts).format(value),
  };
}
