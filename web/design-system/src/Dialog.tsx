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
import { Dialog as AriaDialog, Heading, Modal, ModalOverlay } from 'react-aria-components';

export interface DialogProps {
  /** the dialog's heading, which names it for assistive technology */
  title: string;
  /** the content; a function gets close(), for the dialog's own buttons */
  children: ReactNode | ((close: () => void) => ReactNode);
  /** alertdialog for a confirmation that interrupts (a destructive action); dialog otherwise */
  role?: 'dialog' | 'alertdialog';
  /** whether a click outside closes it; Escape always does, except for an alertdialog */
  isDismissable?: boolean;
}

/**
 * A modal dialog, opened by its DialogTrigger (re-exported from React Aria): focus moves into it and stays there, the page behind is
 * inert, Escape closes it, and focus goes back to the control that opened it.
 */
export function Dialog({ title, children, role = 'dialog', isDismissable = role === 'dialog' }: DialogProps) {
  return (
    <ModalOverlay className="tz-modal-overlay" isDismissable={isDismissable} isKeyboardDismissDisabled={role === 'alertdialog'}>
      <Modal className="tz-modal">
        <AriaDialog className="tz-dialog" role={role}>
          {({ close }) => (
            <>
              <Heading slot="title" className="tz-dialog-title">{title}</Heading>
              {typeof children === 'function' ? children(close) : children}
            </>
          )}
        </AriaDialog>
      </Modal>
    </ModalOverlay>
  );
}

/** The row of a dialog's buttons, the main action last. */
export function DialogActions({ children }: { children: ReactNode }) {
  return <div className="tz-dialog-actions">{children}</div>;
}
