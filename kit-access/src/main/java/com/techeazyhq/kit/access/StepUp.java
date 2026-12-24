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

package com.techeazyhq.kit.access;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * Step-up authentication: some actions, such as sharing or exporting records, need a sign-in that is both recent and strong. An action
 * with no rule needs no step-up.
 */
public final class StepUp {

    /** How recent the proof must be, and which methods count. */
    public record Rule(Duration maxAge, Set<String> methods) {
        public Rule {
            methods = Set.copyOf(methods);
        }
    }

    /** When the person last proved who they are, and how, as the identity provider reports it. */
    public record Proof(Instant at, Set<String> methods) {
    }

    private final Map<String, Rule> rules;

    public StepUp(Map<String, Rule> rules) {
        this.rules = Map.copyOf(rules);
    }

    /** True when the action may go ahead. A proof from the future is refused. */
    public boolean satisfied(String action, Proof proof, Instant now) {
        Rule rule = rules.get(action);
        if (rule == null) {
            return true;
        }
        return proof != null && !proof.at().isAfter(now) && !proof.at().isBefore(now.minus(rule.maxAge()))
                && proof.methods().stream().anyMatch(rule.methods()::contains);
    }
}
