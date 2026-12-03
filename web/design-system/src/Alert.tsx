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

import type { ReactNode } from 'react';
import { cx } from './cx';

export type AlertTone = 'info' | 'success' | 'warning' | 'danger';

export interface AlertProps {
  tone?: AlertTone;
  title?: string;
  children: ReactNode;
  /**
   * Announce it when it appears (a result of the user's action): danger as an alert, the others as a status. Leave it off for a
   * message that is there when the page loads, which is read in order like the rest of the page.
   */
  live?: boolean;
  className?: string;
}

/** A message in a box. The tone is in the words as well as the colour (WCAG 1.4.1): the title or text says what kind it is. */
export function Alert({ tone = 'info', title, children, live = false, className }: AlertProps) {
  return (
    <div role={live ? (tone === 'danger' ? 'alert' : 'status') : undefined} className={cx('tz-alert', `tz-alert--${tone}`, className)} data-tone={tone}>
      {title && <p className="tz-alert-title">{title}</p>}
      <div>{children}</div>
    </div>
  );
}
