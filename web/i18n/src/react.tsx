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

import { createContext, useContext, useEffect, useMemo, useSyncExternalStore, type ReactNode } from 'react';
import type { I18n, PackLoaders, Translate } from './store';

const I18nContext = createContext<I18n | null>(null);

/**
 * Gives the language to everything below. A micro-frontend shell renders it once, and its remotes read the same store through it:
 * share this package as a singleton in the federation (like React), or a remote gets a context of its own and finds no provider.
 */
export function I18nProvider({ i18n, children }: { i18n: I18n; children: ReactNode }) {
  return <I18nContext.Provider value={i18n}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18n {
  const i18n = useContext(I18nContext);
  if (!i18n) throw new Error('no I18nProvider above this component: a remote run alone renders its own (main.tsx)');
  return i18n;
}

/** The current language's code; re-renders when it changes. */
export function useLanguage(): string {
  const i18n = useI18n();
  useSyncExternalStore(i18n.subscribe, i18n.snapshot, i18n.snapshot);
  return i18n.language();
}

/**
 * The messages of one namespace in the current language. Declare the loaders once, at module level, so they keep their identity.
 * Until the current language's pack is there, `t` answers from the fallback pack and `ready` is false.
 */
export function useTranslation(namespace: string, loaders: PackLoaders): { t: Translate; ready: boolean; language: string; i18n: I18n } {
  const i18n = useI18n();
  useMemo(() => i18n.prepare(namespace, loaders), [i18n, namespace, loaders]);
  const snapshot = useSyncExternalStore(i18n.subscribe, i18n.snapshot, i18n.snapshot);
  const language = i18n.language();
  useEffect(() => {
    void i18n.load(namespace);
  }, [i18n, namespace, language]);
  // a new translator whenever the store changes (snapshot), so components that use it re-render with the new words
  const t = useMemo(() => i18n.translator(namespace), [i18n, namespace, snapshot]);
  return { t, ready: i18n.ready(namespace), language, i18n };
}
