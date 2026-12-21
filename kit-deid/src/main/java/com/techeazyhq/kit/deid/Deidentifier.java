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

package com.techeazyhq.kit.deid;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Makes one record fit for analytics: each field named in the rules is rewritten by its rule, every other field is dropped. A value a
 * rule cannot make safe (a malformed date, an age of 400) means the whole record is not released: it is never passed through as it was.
 */
public final class Deidentifier {

    private final Map<String, Rule> rules;

    public Deidentifier(Map<String, Rule> rules) {
        this.rules = new LinkedHashMap<>(rules);
    }

    /** The released record, or empty when a field could not be made safe. */
    public Optional<Map<String, String>> apply(Map<String, String> record) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, Rule> field : rules.entrySet()) {
            String value = record.get(field.getKey());
            if (value == null) {
                continue; // absent stays absent
            }
            Optional<String> released = field.getValue().apply(value);
            if (released.isEmpty()) {
                return Optional.empty();
            }
            out.put(field.getKey(), released.get());
        }
        return Optional.of(out);
    }
}
