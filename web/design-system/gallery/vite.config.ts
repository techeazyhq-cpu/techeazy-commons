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

import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// Every component in every state, light and dark: the page the accessibility tests run against (e2e/a11y.spec.ts), and a place to
// look at the components while working on them (pnpm gallery).
export default defineConfig({ root: import.meta.dirname, plugins: [react()], server: { port: 4400, strictPort: true }, preview: { port: 4400, strictPort: true },
  build: { outDir: 'dist', emptyOutDir: true } });
