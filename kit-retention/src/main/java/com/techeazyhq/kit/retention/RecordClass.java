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

package com.techeazyhq.kit.retention;

import java.util.regex.Pattern;

/** A class of records that is kept for one period: {@code clinical-record}, {@code audit-trail}, {@code gst-invoice}. A code, never free text. */
public record RecordClass(String id) {

    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9-]{1,63}");

    public RecordClass {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("a record class is a lower-case code");
        }
    }

    public static RecordClass of(String id) {
        return new RecordClass(id);
    }
}
