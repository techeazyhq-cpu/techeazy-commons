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

import { StrictMode, useState } from 'react';
import { createRoot } from 'react-dom/client';
import '../src/components.css';
import '../src/tokens.css';
import { Alert, applyTheme, Button, Checkbox, Dialog, DialogActions, DialogTrigger, Form, Link, Select, storedTheme, TextField, THEMES, type Theme } from '../src';

const KEY = 'tz.gallery.theme';
applyTheme(storedTheme(KEY), KEY);

function Gallery() {
  const [theme, setTheme] = useState<Theme>(storedTheme(KEY));
  const [pressed, setPressed] = useState(0);
  const [agreed, setAgreed] = useState(false);
  const [deleted, setDeleted] = useState(false);
  const choose = (t: Theme) => { setTheme(t); applyTheme(t, KEY); };
  return (
    <main style={{ padding: 'var(--tz-space-6)', display: 'grid', gap: 'var(--tz-space-6)', maxWidth: '48rem' }}>
      <h1>Design system</h1>
      <Select label="Theme" options={THEMES.map((t) => ({ id: t, label: t }))} selectedKey={theme} onSelectionChange={(k) => choose(k as Theme)} />

      <section aria-labelledby="buttons">
        <h2 id="buttons">Buttons</h2>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 'var(--tz-space-2)' }}>
          <Button variant="primary" onPress={() => setPressed((n) => n + 1)}>Save</Button>
          <Button onPress={() => setPressed((n) => n + 1)}>Cancel</Button>
          <Button variant="danger" onPress={() => setPressed((n) => n + 1)}>Delete</Button>
          <Button isDisabled>Not now</Button>
        </div>
        <p data-testid="pressed">Pressed {pressed} times</p>
      </section>

      <section aria-labelledby="fields">
        <h2 id="fields">Fields</h2>
        <Form style={{ display: 'grid', gap: 'var(--tz-space-4)' }} onSubmit={(e) => e.preventDefault()}>
          <TextField label="Full name" name="name" description="As on the identity document" isRequired />
          <TextField label="Mobile number" name="mobile" type="tel" isInvalid errorMessage="Enter a 10-digit mobile number" defaultValue="12345" />
          <TextField label="Record number" name="record" isDisabled defaultValue="R-1001" />
          <Select label="Ward" name="ward" placeholder="Choose a ward"
            options={[{ id: 'a', label: 'Ward A' }, { id: 'b', label: 'Ward B' }, { id: 'c', label: 'Ward C' }]} />
          <Select label="Language" name="language" defaultSelectedKey="en"
            options={[{ id: 'en', label: 'English', lang: 'en' }, { id: 'hi', label: 'हिन्दी', lang: 'hi' }]} />
          <Checkbox isSelected={agreed} onChange={setAgreed}>Send me reminders</Checkbox>
          <Checkbox isInvalid>I have checked the dose</Checkbox>
          <Checkbox isDisabled>Not available</Checkbox>
        </Form>
      </section>

      <section aria-labelledby="alerts">
        <h2 id="alerts">Alerts</h2>
        <div style={{ display: 'grid', gap: 'var(--tz-space-2)' }}>
          <Alert tone="info" title="Information">The clinic opens at 9.</Alert>
          <Alert tone="success" title="Saved">The appointment is booked.</Alert>
          <Alert tone="warning" title="Warning">The report is due tomorrow.</Alert>
          <Alert tone="danger" title="Error">The record could not be saved.</Alert>
          {deleted && <Alert tone="success" live>Deleted.</Alert>}
        </div>
      </section>

      <section aria-labelledby="dialogs">
        <h2 id="dialogs">Dialogs and links</h2>
        <DialogTrigger>
          <Button variant="danger">Delete the draft</Button>
          <Dialog title="Delete the draft?" role="alertdialog">
            {(close) => (
              <>
                <p>The draft is removed for everyone. This cannot be undone.</p>
                <DialogActions>
                  <Button onPress={close}>Keep it</Button>
                  <Button variant="danger" onPress={() => { setDeleted(true); close(); }}>Delete</Button>
                </DialogActions>
              </>
            )}
          </Dialog>
        </DialogTrigger>
        <p>Read the <Link href="#guide">guide</Link> first.</p>
      </section>
    </main>
  );
}

createRoot(document.getElementById('root')!).render(<StrictMode><Gallery /></StrictMode>);
