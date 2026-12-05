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


package com.techeazyhq.kit.fieldcrypt;

/**
 * A key's versions: the one new wraps use and the oldest one that still opens.
 *
 * @param current        the version new wraps use, from 1
 * @param oldestReadable the oldest version a wrapped data key may have and still open, from 1 to {@code current}
 */
public record KeyVersions(int current, int oldestReadable) {

    public KeyVersions {
        if (current < 1 || oldestReadable < 1 || oldestReadable > current) {
            throw new IllegalArgumentException("versions run from 1, and the oldest readable is at most the current one");
        }
    }
}
