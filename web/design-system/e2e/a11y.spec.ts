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

// EP-05-03 acceptance, the automated part: the components meet WCAG 2.2 AA in a browser. axe finds no violation of the A and AA rules
// in either theme, with a dialog and a list open, and with errors showing; and what axe cannot see is checked directly: keyboard use,
// visible focus (also in forced colours), target size, reflow at 320 px, reduced motion. The manual part is the checklist in
// docs/design-system.md.
import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

const WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'];

async function open(page: Page, theme?: 'light' | 'dark') {
  if (theme) await page.addInitScript((t) => localStorage.setItem('tz.gallery.theme', t), theme);
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Design system' })).toBeVisible();
}

async function expectNoViolations(page: Page, label: string) {
  const { violations } = await new AxeBuilder({ page }).withTags(WCAG).analyze();
  expect(violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`), label).toEqual([]);
}

/** The element showing focus: the focused one, or the drawn box of a checkbox (its input is visually hidden). */
async function focusOutline(page: Page) {
  return page.evaluate(() => {
    const el = document.activeElement as HTMLElement;
    const shown = (el.closest('.tz-checkbox')?.querySelector('.tz-checkbox-box') as HTMLElement | null) ?? el;
    const s = getComputedStyle(shown);
    return { style: s.outlineStyle, width: parseFloat(s.outlineWidth), tag: el.tagName, name: el.getAttribute('aria-label') ?? el.textContent?.trim() };
  });
}

for (const theme of ['light', 'dark'] as const) {
  test(`axe finds no WCAG A or AA violation in the ${theme} theme`, async ({ page }) => {
    await open(page, theme);
    await expect(page.locator('html')).toHaveAttribute('data-tz-theme', theme);
    await expectNoViolations(page, theme);
  });
}

test('the device setting chooses dark when the user has not chosen', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'dark' });
  await open(page);
  await expect(page.locator('html')).not.toHaveAttribute('data-tz-theme', /.+/);
  expect(await page.evaluate(() => getComputedStyle(document.documentElement).getPropertyValue('--tz-color-bg').trim())).toBe('#121418');
  await expectNoViolations(page, 'device dark');
});

test('axe finds no violation with the list of a select open, or with a dialog open', async ({ page }) => {
  await open(page);
  await page.getByRole('button', { name: /Ward/ }).click();
  await expect(page.getByRole('listbox')).toBeVisible();
  await expectNoViolations(page, 'select open');
  await page.keyboard.press('Escape');
  await page.getByRole('button', { name: 'Delete the draft' }).click();
  await expect(page.getByRole('alertdialog')).toBeVisible();
  await expectNoViolations(page, 'dialog open');
});

test('every control works from the keyboard, in a sensible order, and a disabled one is skipped', async ({ page }) => {
  await open(page);
  const save = page.getByRole('button', { name: 'Save' });
  await save.focus();
  await page.keyboard.press('Enter');
  await page.keyboard.press('Space');
  await expect(page.getByTestId('pressed')).toHaveText('Pressed 2 times');

  await page.keyboard.press('Tab');
  await expect(page.getByRole('button', { name: 'Cancel' })).toBeFocused();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('button', { name: 'Delete', exact: true })).toBeFocused();
  await page.keyboard.press('Tab'); // "Not now" is disabled: not in the order
  await expect(page.getByLabel('Full name')).toBeFocused();

  const reminders = page.getByRole('checkbox', { name: 'Send me reminders' });
  await reminders.focus();
  await page.keyboard.press('Space');
  await expect(reminders).toBeChecked();
});

test('a select opens, moves and chooses from the keyboard, and Escape closes it with focus back on it', async ({ page }) => {
  await open(page);
  const ward = page.getByRole('button', { name: /Ward/ });
  await ward.focus();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('listbox')).toBeVisible();
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await expect(page.getByRole('listbox')).toHaveCount(0);
  await expect(ward).toContainText('Ward B');
  await expect(ward).toBeFocused();

  await page.keyboard.press('ArrowDown');
  await expect(page.getByRole('listbox')).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(page.getByRole('listbox')).toHaveCount(0);
  await expect(ward).toBeFocused();
  await expect(ward).toContainText('Ward B');
});

test('an option in another language carries its lang, in the list and once chosen (WCAG 3.1.2)', async ({ page }) => {
  await open(page);
  const language = page.getByRole('button', { name: /Language/ });
  await language.click();
  await expect(page.getByRole('option', { name: 'हिन्दी' }).locator('[lang="hi"]')).toHaveText('हिन्दी');
  await page.getByRole('option', { name: 'हिन्दी' }).click();
  await expect(language.locator('[lang="hi"]')).toHaveText('हिन्दी');
});

test('a dialog takes focus, keeps it, and gives it back to what opened it; a confirmation is not dismissed by Escape', async ({ page }) => {
  await open(page);
  const trigger = page.getByRole('button', { name: 'Delete the draft' });
  await trigger.focus();
  await page.keyboard.press('Enter');
  const dialog = page.getByRole('alertdialog', { name: 'Delete the draft?' });
  await expect(dialog).toBeVisible();
  for (let i = 0; i < 4; i++) {
    expect(await dialog.evaluate((d) => d.contains(document.activeElement))).toBe(true);
    await page.keyboard.press('Tab');
  }
  await page.keyboard.press('Escape');
  await expect(dialog).toBeVisible();
  await dialog.getByRole('button', { name: 'Keep it' }).click();
  await expect(dialog).toHaveCount(0);
  await expect(trigger).toBeFocused();

  await trigger.click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Delete' }).click();
  await expect(page.getByRole('status')).toHaveText('Deleted.');
});

test('a field says what it is, that it is required, its hint, and its error', async ({ page }) => {
  await open(page);
  const name = page.getByLabel('Full name');
  await expect(name).toHaveAttribute('required', '');
  await expect(name).toHaveAccessibleDescription('As on the identity document');
  const mobile = page.getByLabel('Mobile number');
  await expect(mobile).toHaveAttribute('aria-invalid', 'true');
  await expect(mobile).toHaveAccessibleDescription(/Enter a 10-digit mobile number/);
  await expect(page.getByLabel('Record number')).toBeDisabled();
});

test('focus is always visible: an outline of at least 2 px on every control, reached by Tab', async ({ page }) => {
  await open(page);
  await page.locator('body').click({ position: { x: 1, y: 1 } });
  const seen = new Set<string>();
  for (let i = 0; i < 16; i++) {
    await page.keyboard.press('Tab');
    const f = await focusOutline(page);
    if (f.tag === 'BODY') break;
    expect(f.style, `${f.tag} ${f.name}`).not.toBe('none');
    expect(f.width, `${f.tag} ${f.name}`).toBeGreaterThanOrEqual(2);
    seen.add(f.tag);
  }
  expect([...seen]).toEqual(expect.arrayContaining(['BUTTON', 'INPUT']));
});

test('focus stays visible in forced colours (Windows high contrast)', async ({ page }) => {
  await page.emulateMedia({ forcedColors: 'active' });
  await open(page);
  await page.getByRole('button', { name: 'Save' }).focus();
  await page.keyboard.press('Tab');
  const f = await focusOutline(page);
  expect(f.style).not.toBe('none');
  expect(f.width).toBeGreaterThanOrEqual(2);
});

test('every control is a target of at least 24 by 24 px (WCAG 2.5.8)', async ({ page }) => {
  await open(page);
  const small = await page.evaluate(() => [...document.querySelectorAll('.tz-button, .tz-select-button, .tz-input, .tz-checkbox')]
    .map((e) => ({ e, r: e.getBoundingClientRect() }))
    .filter(({ r }) => r.width < 24 || r.height < 24)
    .map(({ e, r }) => `${e.className} ${Math.round(r.width)}x${Math.round(r.height)}`));
  expect(small).toEqual([]);
});

test('the page reflows at 320 px wide with no sideways scrolling (WCAG 1.4.10)', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  await open(page);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(320);
});

test('with reduced motion asked for, nothing animates', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await open(page);
  const duration = await page.getByRole('button', { name: 'Save' }).evaluate((b) => getComputedStyle(b).transitionDuration);
  expect(duration.split(',').every((d) => parseFloat(d) === 0)).toBe(true);
});
