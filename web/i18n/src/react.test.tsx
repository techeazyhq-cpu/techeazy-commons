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

import { renderToString } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { I18nProvider, useLanguage, useTranslation } from './react';
import { createI18n, type PackLoaders } from './store';

const PACKS: PackLoaders = { en: { hello: 'Hello {name}' }, hi: { hello: 'नमस्ते {name}' } };

function Greeting() {
  const { t, ready } = useTranslation('greeting', PACKS);
  const language = useLanguage();
  return <p lang={language} data-ready={ready}>{t('hello', { name: '<Asha>' })}</p>;
}

function make(language: string) {
  const i18n = createI18n({ languages: [{ code: 'en', name: 'English', locale: 'en-IN' }, { code: 'hi', name: 'हिन्दी', locale: 'hi-IN' }],
    fallback: 'en', storageKey: null, storage: null, root: null, preferred: [], onProblem: () => {} });
  i18n.setLanguage(language);
  return i18n;
}

describe('the React binding', () => {
  it('renders the current language from the provider, with values escaped as text', () => {
    expect(renderToString(<I18nProvider i18n={make('en')}><Greeting /></I18nProvider>))
      .toBe('<p lang="en" data-ready="true">Hello &lt;Asha&gt;</p>');
    expect(renderToString(<I18nProvider i18n={make('hi')}><Greeting /></I18nProvider>))
      .toBe('<p lang="hi" data-ready="true">नमस्ते &lt;Asha&gt;</p>');
  });

  it('says plainly when there is no provider above', () => {
    expect(() => renderToString(<Greeting />)).toThrow(/no I18nProvider/);
  });
});
