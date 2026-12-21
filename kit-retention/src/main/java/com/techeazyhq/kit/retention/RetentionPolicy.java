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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The retention rules of a product, one per record class. A class with no rule is never expired: the engine keeps what it was not told
 * to dispose of.
 */
public final class RetentionPolicy {

    private final Map<RecordClass, RetentionRule> rules;

    private RetentionPolicy(Map<RecordClass, RetentionRule> rules) {
        this.rules = rules;
    }

    /** The policy of these rules; two rules for one class are refused. */
    public static RetentionPolicy of(List<RetentionRule> rules) {
        Map<RecordClass, RetentionRule> byClass = new LinkedHashMap<>();
        for (RetentionRule rule : rules) {
            if (byClass.put(rule.recordClass(), rule) != null) {
                throw new IllegalArgumentException("two rules for " + rule.recordClass().id());
            }
        }
        return new RetentionPolicy(Map.copyOf(byClass));
    }

    public Optional<RetentionRule> rule(RecordClass recordClass) {
        return Optional.ofNullable(rules.get(recordClass));
    }

    /** The rules, ordered by class code (so a sweep runs the same way every time). */
    public List<RetentionRule> rules() {
        return rules.values().stream().sorted(java.util.Comparator.comparing(r -> r.recordClass().id())).toList();
    }
}
