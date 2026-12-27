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

package com.techeazyhq.kit.alert;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Turns signals into cases. A signal about a matter that already has a case that is not closed joins it (the case takes the worse
 * severity, and its times get shorter, never longer), and so does one within {@code quiet} of a case closed as anything but a
 * confirmed incident, so a known false positive does not open again every minute. Every call is one step: the state is in memory, and a
 * product persists the same cases in its own store.
 */
public final class CaseBoard {

    private final CaseRules rules;
    private final Map<Long, Case> cases = new LinkedHashMap<>();
    private final Map<String, Long> latest = new HashMap<>();
    private long next = 1;

    public CaseBoard(SlaPolicy policy, Duration quiet) {
        this.rules = new CaseRules(policy, quiet);
    }

    /** The case the signal belongs to, new or existing. */
    public synchronized Case raise(Signal signal) {
        Long number = latest.get(signal.key());
        if (number != null && rules.belongsTo(cases.get(number), signal)) {
            Case joined = rules.joined(cases.get(number), signal);
            cases.put(number, joined);
            return joined;
        }
        Case opened = rules.opened(next++, signal);
        cases.put(opened.number(), opened);
        latest.put(signal.key(), opened.number());
        return opened;
    }

    public synchronized Case acknowledge(long number, String by, Instant at) {
        Case taken = rules.acknowledged(known(number), by, at);
        cases.put(number, taken);
        return taken;
    }

    public synchronized Case close(long number, Case.Reason reason, String by, Instant at) {
        Case closed = rules.closed(known(number), reason, by, at);
        cases.put(number, closed);
        return closed;
    }

    /** The cases that are late at {@code now}, worst and oldest first. */
    public synchronized List<Case> overdue(Instant now) {
        List<Case> late = new ArrayList<>(cases.values().stream()
                .filter(c -> c.acknowledgementOverdue(now) || c.resolutionOverdue(now)).toList());
        late.sort(java.util.Comparator.comparing(Case::severity).thenComparing(Case::openedAt));
        return late;
    }

    /** The share of a detector's closed cases that were false positives, or empty when none is closed. */
    public synchronized Optional<Double> falsePositiveRate(String detector) {
        List<Case> closed = cases.values().stream()
                .filter(c -> c.detector().equals(detector) && c.status() == Case.Status.CLOSED).toList();
        if (closed.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of((double) closed.stream().filter(c -> c.resolution().orElseThrow().reason() == Case.Reason.FALSE_POSITIVE)
                .count() / closed.size());
    }

    private Case known(long number) {
        Case c = cases.get(number);
        if (c == null) {
            throw new IllegalArgumentException("no such case");
        }
        return c;
    }
}
