<!--
  Copyright 2026 Vasantha Kumar

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      http://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.

  @author Vasantha Kumar <vasantha.kumar@hotmail.com>
-->

# Design system: tokens and accessible base components (`web/design-system`)

`@techeazy/design-system` gives every TechEazyHQ product's web frontend the same design tokens and base components, meeting **WCAG 2.2 AA**. Each product brands it with its own colours. The components are built on **React Aria Components** (Adobe): headless components whose keyboard, focus and screen-reader behaviour is already tested across browsers and assistive technology. This package adds the tokens, the styling, and a smaller, opinionated API on top.

```
web/
  pnpm-workspace.yaml     the catalog (one exact version of each dependency) and the release-age gate
  ci.sh                   the checks, in the pinned Playwright image
  design-system/
    src/tokens.css        the design tokens, --tz-*
    src/components.css    the components' styles (tz-* classes)
    src/*.tsx             Button, TextField, Checkbox, Select, Dialog (+ DialogActions), Alert, Link
    src/theme.ts          light, dark or the device setting
    tools/contrast-check.mjs   WCAG contrast of the tokens, and of a product's overrides
    gallery/              every component in every state: the page the accessibility tests run against
    e2e/a11y.spec.ts      the automated accessibility tests
```

## Tokens

Components use only CSS custom properties: colour (`--tz-color-bg`, `surface`, `text`, `text-muted`, `border`, `border-strong`, `accent`, `on-accent`, `danger`, `success`, `warning`, the `*-subtle` alert backgrounds, `focus`), type, spacing, radius, focus width, the least target size, and motion duration.

- **Light by default, dark** with `data-tz-theme="dark"` on the root element. When no theme is chosen, the device setting applies. `applyTheme(theme, key)` and `storedTheme(key)` keep the choice in localStorage under the product's key.
- **A product brands it** by overriding colour tokens in its own stylesheet, loaded after `tokens.css`. It then runs the contrast check on that stylesheet (`node <path>/tools/contrast-check.mjs product.css`). The check refuses any pair below AA, a colour it cannot read (colours are hex), and dark values that differ between the attribute block and the device-setting block.
- **Pairs checked** (18): body, muted and alert text at 4.5:1 on every background they appear on; primary and danger button text; links; and at 3:1, the boundaries of inputs, selects and checkboxes, the boundary of an invalid input, and the focus indicator.
- **Reduced motion** sets `--tz-duration` to 0.

## Components

| Component | What it guarantees |
|---|---|
| `Button` (`primary`, `secondary`, `danger`) | Enter and Space; disabled is skipped by Tab and announced; at least 44 px high |
| `TextField` | a visible label always (a placeholder is not a label); the hint and the error tied to the input (`aria-describedby`); required and invalid announced |
| `Checkbox` | the label is the target; Space toggles; the tick is drawn, so it shows in forced colours |
| `Select` | a button that opens a list box: Enter, Space or an arrow key opens it, typing jumps, Escape closes it and focus returns; label, hint and error as a text field |
| `Dialog`, `DialogActions` (with `DialogTrigger`) | modal: focus moves in and stays, the page behind is inert, focus returns to the opener; `role="alertdialog"` for a confirmation that Escape and a click outside do not dismiss |
| `Alert` (`info`, `success`, `warning`, `danger`) | the kind in words as well as colour; `live` announces it (an alert for danger, a status otherwise) |
| `Link` | underlined; client-side routing through React Aria's `RouterProvider` |

`DialogTrigger`, `Form`, `I18nProvider` and `RouterProvider` are re-exported from React Aria. Focus is always shown as an outline of at least 2 px, also in forced colours.

## Use it in a product

There is no package registry for the web libraries yet. A product installs the package from a **sibling checkout** of this repository, the same way it already runs this repository's tools:

```jsonc
// the product's package.json
"dependencies": { "@techeazy/design-system": "file:../../../techeazy-commons/web/design-system" }
```

- pnpm installs a `file:` package as a **copy** whose peer dependencies come from the product. So React, React DOM and React Aria Components are the product's own, at the exact versions the design system names as peers (`19.3.1`, `19.3.1`, `1.22.1`). One React on the page.
- The package is TypeScript source; the product's bundler compiles it. Import the styles once, in the entry: `@techeazy/design-system/tokens.css`, then `components.css`, then the product's overrides.
- After pulling a change to the design system, run `pnpm install` in the product to refresh the copy. A product pins the version it expects, and its own check fails when the sibling's version is different.

## Checks (`bash web/ci.sh`)

In `mcr.microsoft.com/playwright` at the `@playwright/test` version, on a copy of `web/`:
- the lockfile installs as it is (frozen);
- every package type-checks;
- the colour contrast check;
- unit tests (8);
- the accessibility tests (13 per browser) in Chromium, Firefox and WebKit, against the built gallery.

| Test | WCAG 2.2 |
|---|---|
| axe finds no violation tagged A or AA (2.0, 2.1, 2.2) in the light theme, the dark theme and the device's dark setting, and with a select's list open and a dialog open | many |
| Every control works from the keyboard in a sensible order; a disabled one is skipped | 2.1.1, 2.4.3 |
| A select opens, moves, chooses and closes from the keyboard, with focus back on it | 2.1.1, 2.4.3 |
| A dialog takes and keeps focus and gives it back; a confirmation is not dismissed by Escape | 2.1.2, 2.4.3 |
| A field has its name, required state, hint and error | 1.3.1, 3.3.1, 3.3.2, 4.1.2 |
| Focus is visible, at least 2 px, on every control reached by Tab, and in forced colours | 2.4.7, 2.4.11, 1.4.11 |
| Every control is at least 24 by 24 px | 2.5.8 |
| No sideways scrolling at 320 px wide | 1.4.10 |
| Nothing animates when reduced motion is asked for | 2.3.3 (AAA, kept because it costs nothing) |
| The tokens' contrast (unit test and `contrast-check.mjs`) | 1.4.3, 1.4.11 |

Breaking the components in two ways was tried: an outline of 1 px fails both focus tests, and a label not tied to its input fails axe in every theme as well as the field and keyboard tests.

## Manual checks

Automated tools find only part of the problems. Before a release that changes a component, a person runs this list on the gallery (`pnpm --filter @techeazy/design-system gallery`), and records the date, versions and findings in the pull request:

- [ ] **NVDA with Firefox** and **NVDA with Chrome** on Windows: every control is announced with its name, role, state, hint and error; a dialog announces its title; a live alert is read once when it appears.
- [ ] **VoiceOver with Safari** on macOS and on iOS: the same; the rotor lists form controls and headings.
- [ ] **TalkBack with Chrome** on Android: the same, with touch exploration.
- [ ] **Zoom to 200% and 400%** (browser zoom): nothing is cut off or overlaps; at 400% the page reflows into one column.
- [ ] **Text spacing** (WCAG 1.4.12: line height 1.5, paragraph spacing 2, letter 0.12 em, word 0.16 em, with a bookmarklet): no text is cut off.
- [ ] **Windows high contrast** (Contrast themes): every control, its boundary, focus and selected state are visible.
- [ ] **Keyboard only**, mouse unplugged: every action can be reached and done, and focus is never lost or hidden behind something.
- [ ] **Hindi**: labels and hints in Devanagari are not clipped (line height, font fallback).

## Not here

- **More components** as products need them: date field, radio group, combo box, table, tabs, toast. Each one comes with its gallery entry and its tests.
- **Translations** of the components' own built-in texts come from React Aria's `I18nProvider`; the product owns its language packs.
- **A package registry** for the web libraries, like the Maven repository for the Java ones, when a product cannot use a sibling checkout.
