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

// The types of message.mjs.

export type MessageNode =
  | { type: 'text'; value: string }
  | { type: 'value'; name: string }
  | { type: 'number' }
  | { type: 'plural'; name: string; options: Record<string, MessageNode[]> };

export type MessageValues = Readonly<Record<string, string | number | undefined | null>>;

export function parse(message: string): MessageNode[];
export function argumentsOf(nodes: MessageNode[], into?: Set<string>): Set<string>;
export function format(message: string, values?: MessageValues, locale?: string): string;
