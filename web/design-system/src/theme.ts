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

// The theme choice: light, dark, or as the device is set. The tokens follow data-tz-theme on the root element; with none, the device
// setting. The choice is a display preference, kept in localStorage under a key the product names.

export const THEMES = ['system', 'light', 'dark'] as const;
export type Theme = (typeof THEMES)[number];
export const THEME_ATTRIBUTE = 'data-tz-theme';

export function storedTheme(key: string, storage: Pick<Storage, 'getItem'> = window.localStorage): Theme {
  const value = storage.getItem(key);
  return (THEMES as readonly string[]).includes(value ?? '') ? (value as Theme) : 'system';
}

export function applyTheme(theme: Theme, key: string, root: Pick<Element, 'setAttribute' | 'removeAttribute'> = document.documentElement,
  storage: Pick<Storage, 'setItem' | 'removeItem'> = window.localStorage) {
  if (theme === 'system') {
    root.removeAttribute(THEME_ATTRIBUTE);
    storage.removeItem(key);
  } else {
    root.setAttribute(THEME_ATTRIBUTE, theme);
    storage.setItem(key, theme);
  }
}
