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

import { FieldError, Input, Label, Text, TextField as AriaTextField, type TextFieldProps as AriaTextFieldProps } from 'react-aria-components';
import { cx } from './cx';

export interface TextFieldProps extends Omit<AriaTextFieldProps, 'className' | 'style' | 'children'> {
  /** the visible label, always: a placeholder is not a label */
  label: string;
  /** a hint, announced with the field */
  description?: string;
  /** shown and announced when the field is invalid; validation by the browser or by validate() otherwise supplies its own */
  errorMessage?: string;
  placeholder?: string;
  className?: string;
}

/** A labelled text input whose description and error are tied to it (aria-describedby), and whose required state is announced. */
export function TextField({ label, description, errorMessage, placeholder, className, ...props }: TextFieldProps) {
  return (
    <AriaTextField {...props} className={cx('tz-field', className)}>
      <Label className="tz-label">
        {label}
        {props.isRequired && <span className="tz-required" aria-hidden="true"> *</span>}
      </Label>
      <Input className="tz-input" placeholder={placeholder} />
      {description && <Text slot="description" className="tz-description">{description}</Text>}
      <FieldError className="tz-error">{errorMessage}</FieldError>
    </AriaTextField>
  );
}
