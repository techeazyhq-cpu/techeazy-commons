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

// Languages and language packs for every TechEazyHQ product's web frontend (docs/i18n.md).
export { createI18n, initialLanguage } from './store';
export type { I18n, I18nOptions, Language, Pack, PackLoaders, Translate } from './store';
export { I18nProvider, useI18n, useLanguage, useTranslation } from './react';
export { format } from './message.mjs';
export type { MessageValues } from './message.mjs';
