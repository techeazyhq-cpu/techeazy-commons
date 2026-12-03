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

import {
  Button as AriaButton, FieldError, Label, ListBox, ListBoxItem, Popover, Select as AriaSelect, SelectValue, Text,
  type Key, type SelectProps as AriaSelectProps,
} from 'react-aria-components';
import { cx } from './cx';

export interface SelectOption {
  id: Key;
  label: string;
  /** the language of the label when it is not the page's (a language named in its own language: "हिन्दी"), so it is pronounced right */
  lang?: string;
}

export interface SelectProps extends Omit<AriaSelectProps<SelectOption>, 'className' | 'style' | 'children' | 'items'> {
  label: string;
  options: readonly SelectOption[];
  description?: string;
  errorMessage?: string;
  className?: string;
}

/**
 * A single choice from a list: a button that opens a list box (Enter, Space or the arrow keys open it; type to jump; Escape closes it
 * and returns focus). A native select is not used because its options cannot be styled to the tokens in every browser.
 */
export function Select({ label, options, description, errorMessage, placeholder, className, ...props }: SelectProps) {
  return (
    <AriaSelect {...props} placeholder={placeholder} className={cx('tz-field', 'tz-select', className)}>
      <Label className="tz-label">
        {label}
        {props.isRequired && <span className="tz-required" aria-hidden="true"> *</span>}
      </Label>
      <AriaButton className="tz-select-button">
        <SelectValue className="tz-select-value" />
        <span aria-hidden="true">{'\u25BE'}</span>
      </AriaButton>
      {description && <Text slot="description" className="tz-description">{description}</Text>}
      <FieldError className="tz-error">{errorMessage}</FieldError>
      <Popover className="tz-popover">
        <ListBox className="tz-listbox" items={options}>
          {(o) => <ListBoxItem id={o.id} textValue={o.label} className="tz-option">{o.lang ? <span lang={o.lang}>{o.label}</span> : o.label}</ListBoxItem>}
        </ListBox>
      </Popover>
    </AriaSelect>
  );
}
