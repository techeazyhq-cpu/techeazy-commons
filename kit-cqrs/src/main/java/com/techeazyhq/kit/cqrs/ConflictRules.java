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

package com.techeazyhq.kit.cqrs;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * What happens when two sides, such as an edge node and the cloud, changed the same aggregate since they last agreed. Each aggregate type
 * has a rule; a type without one goes to a person. A change is the fields it set, and the answer names fields, never values, for review.
 */
public final class ConflictRules {

    public enum Rule {
        /** The cloud's change is kept. */
        CLOUD_WINS,
        /** The edge's change is kept. */
        EDGE_WINS,
        /** Changes to different fields are combined; the same field changed differently goes to a person. */
        MERGE_FIELDS,
        /** A person decides. */
        MANUAL
    }

    /** {@code fields} is what to apply; {@code forReview} the fields a person must decide, empty when the rule settled it. */
    public record Resolution(String aggregateType, String aggregateId, Map<String, String> fields, Set<String> forReview) {
        public boolean needsReview() {
            return !forReview.isEmpty();
        }
    }

    private final Map<String, Rule> rules;

    public ConflictRules(Map<String, Rule> rules) {
        this.rules = Map.copyOf(rules);
    }

    public Resolution resolve(String type, String id, Map<String, String> edge, Map<String, String> cloud) {
        Set<String> clashing = new TreeSet<>();
        edge.forEach((field, value) -> {
            if (cloud.containsKey(field) && !Objects.equals(value, cloud.get(field))) {
                clashing.add(field);
            }
        });
        Map<String, String> combined = new HashMap<>(cloud);
        combined.putAll(edge);
        if (edge.isEmpty() || cloud.isEmpty() || edge.equals(cloud)) {
            return new Resolution(type, id, Map.copyOf(combined), Set.of());
        }
        return switch (rules.getOrDefault(type, Rule.MANUAL)) {
            case CLOUD_WINS -> new Resolution(type, id, Map.copyOf(cloud), Set.of());
            case EDGE_WINS -> new Resolution(type, id, Map.copyOf(edge), Set.of());
            case MERGE_FIELDS -> {
                combined.keySet().removeAll(clashing);
                yield new Resolution(type, id, Map.copyOf(combined), clashing);
            }
            case MANUAL -> {
                Set<String> all = new TreeSet<>(edge.keySet());
                all.addAll(cloud.keySet());
                yield new Resolution(type, id, Map.of(), all);
            }
        };
    }
}
