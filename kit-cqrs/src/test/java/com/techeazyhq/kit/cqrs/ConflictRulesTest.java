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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConflictRulesTest {

    private final ConflictRules rules = new ConflictRules(Map.of("price", ConflictRules.Rule.CLOUD_WINS,
            "stock", ConflictRules.Rule.EDGE_WINS, "patient", ConflictRules.Rule.MERGE_FIELDS));

    private final Map<String, String> edge = Map.of("a", "1", "b", "2");
    private final Map<String, String> cloud = Map.of("b", "3", "c", "4");

    @Test
    void eachTypeFollowsItsRule() {
        assertEquals(cloud, rules.resolve("price", "1", edge, cloud).fields());
        assertEquals(edge, rules.resolve("stock", "1", edge, cloud).fields());
        ConflictRules.Resolution merged = rules.resolve("patient", "1", edge, cloud);
        assertEquals(Map.of("a", "1", "c", "4"), merged.fields());
        assertEquals(Set.of("b"), merged.forReview());
    }

    @Test
    void aTypeWithoutARuleGoesToAPersonAndAgreementDoesNot() {
        assertEquals(Set.of("a", "b", "c"), rules.resolve("note", "1", edge, cloud).forReview());
        assertFalse(rules.resolve("note", "1", edge, edge).needsReview());
        assertFalse(rules.resolve("note", "1", edge, Map.of()).needsReview());
    }
}
