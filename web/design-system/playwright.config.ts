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

import { defineConfig, devices } from '@playwright/test';

// The accessibility tests run against the gallery (every component, every state) in Chromium, Firefox and WebKit: the components'
// keyboard and screen-reader behaviour is the browser's as much as React Aria's.
export default defineConfig({
  testDir: 'e2e',
  fullyParallel: true,
  // the browsers are heavy; more workers than this only makes the slowest one time out
  workers: process.env.CI ? 3 : undefined,
  retries: 0,
  reporter: [['list']],
  use: { baseURL: 'http://localhost:4400', trace: 'retain-on-failure' },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
    { name: 'firefox', use: { ...devices['Desktop Firefox'] } },
    { name: 'webkit', use: { ...devices['Desktop Safari'] } },
  ],
  // the built gallery, as a product ships it, not the development server
  webServer: { command: 'vite build --config gallery/vite.config.ts --logLevel warn && vite preview --config gallery/vite.config.ts', url: 'http://localhost:4400', reuseExistingServer: false },
});
