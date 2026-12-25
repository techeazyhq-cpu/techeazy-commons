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

package com.techeazyhq.kit.rights;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Grievances about how data is handled: raised, resolved or escalated, and reported per period against their due dates. */
public final class Grievances {

    public enum State {
        OPEN, ESCALATED, RESOLVED
    }

    public record Grievance(String ref, String tenantRef, String categoryCode, State state, Instant raisedAt, Instant dueAt,
            String resolutionCode, Instant resolvedAt) {

        public static Grievance raise(String ref, String tenantRef, String categoryCode, Duration within, Instant at) {
            Objects.requireNonNull(ref, "ref");
            Objects.requireNonNull(tenantRef, "tenantRef");
            Objects.requireNonNull(categoryCode, "categoryCode");
            return new Grievance(ref, tenantRef, categoryCode, State.OPEN, at, at.plus(within), null, null);
        }

        public Grievance escalate() {
            if (state != State.OPEN) {
                throw new IllegalStateException("only an open grievance is escalated");
            }
            return new Grievance(ref, tenantRef, categoryCode, State.ESCALATED, raisedAt, dueAt, null, null);
        }

        public Grievance resolve(String code, Instant at) {
            if (state == State.RESOLVED) {
                throw new IllegalStateException("the grievance is already resolved");
            }
            if (code == null || code.isBlank() || at.isBefore(raisedAt)) {
                throw new IllegalArgumentException("a resolution has a code and comes after the grievance");
            }
            return new Grievance(ref, tenantRef, categoryCode, State.RESOLVED, raisedAt, dueAt, code, at);
        }
    }

    /** {@code late} counts those resolved after their due date, or still open past it at the end of the period. */
    public record Report(int raised, int resolved, int escalated, int late) {
    }

    private Grievances() {
    }

    /** One tenant's grievances raised from {@code from} up to but not at {@code to}, per category, as they stand at {@code to}. */
    public static Map<String, Report> report(List<Grievance> all, String tenantRef, Instant from, Instant to) {
        return all.stream()
                .filter(g -> g.tenantRef().equals(tenantRef) && !g.raisedAt().isBefore(from) && g.raisedAt().isBefore(to))
                .collect(Collectors.groupingBy(Grievance::categoryCode, TreeMap::new,
                        Collectors.collectingAndThen(Collectors.toList(), list -> summarise(list, to))));
    }

    private static Report summarise(List<Grievance> list, Instant to) {
        int resolved = 0;
        int escalated = 0;
        int late = 0;
        for (Grievance g : list) {
            boolean done = g.resolvedAt() != null && g.resolvedAt().isBefore(to);
            resolved += done ? 1 : 0;
            escalated += g.state() == State.ESCALATED ? 1 : 0;
            late += (done ? g.resolvedAt() : to).isAfter(g.dueAt()) ? 1 : 0;
        }
        return new Report(list.size(), resolved, escalated, late);
    }
}
