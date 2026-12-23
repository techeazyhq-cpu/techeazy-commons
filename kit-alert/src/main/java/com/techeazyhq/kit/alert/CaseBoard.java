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
import java.util.Objects;
import java.util.Optional;

/**
 * Turns signals into cases. A signal about a matter that already has a case that is not closed joins it (the case takes the worse
 * severity, and its times get shorter, never longer), and so does one within {@code quiet} of a case closed as anything but a
 * confirmed incident, so a known false positive does not open again every minute. Every call is one step: the state is in memory, and a
 * product persists the same cases in its own store.
 */
public final class CaseBoard {

    private final SlaPolicy policy;
    private final Duration quiet;
    private final Map<Long, Case> cases = new LinkedHashMap<>();
    private final Map<String, Long> latest = new HashMap<>();
    private long next = 1;

    public CaseBoard(SlaPolicy policy, Duration quiet) {
        this.policy = Objects.requireNonNull(policy, "policy");
        this.quiet = Objects.requireNonNull(quiet, "quiet");
    }

    /** The case the signal belongs to, new or existing. */
    public synchronized Case raise(Signal signal) {
        Long number = latest.get(signal.key());
        if (number != null) {
            Case known = cases.get(number);
            if (known.status() != Case.Status.CLOSED || suppressed(known, signal.at())) {
                Case joined = join(known, signal);
                cases.put(number, joined);
                return joined;
            }
        }
        SlaPolicy.Times times = policy.of(signal.severity());
        Case opened = new Case(next++, signal.detector(), signal.tenantRef(), signal.subjectRef(), signal.severity(), Case.Status.OPEN, 1,
                signal.at(), signal.at(), signal.at().plus(times.acknowledge()), signal.at().plus(times.resolve()), Optional.empty(),
                Optional.empty(), Optional.empty());
        cases.put(opened.number(), opened);
        latest.put(signal.key(), opened.number());
        return opened;
    }

    public synchronized Case acknowledge(long number, String by, Instant at) {
        Case c = open(number);
        if (c.status() == Case.Status.ACKNOWLEDGED) {
            throw new IllegalStateException("the case is already taken");
        }
        Case taken = new Case(c.number(), c.detector(), c.tenantRef(), c.subjectRef(), c.severity(), Case.Status.ACKNOWLEDGED, c.signals(),
                c.openedAt(), c.lastSignalAt(), c.acknowledgeBy(), c.resolveBy(), Optional.of(by), Optional.of(at), Optional.empty());
        cases.put(number, taken);
        return taken;
    }

    public synchronized Case close(long number, Case.Reason reason, String by, Instant at) {
        Case c = open(number);
        Case closed = new Case(c.number(), c.detector(), c.tenantRef(), c.subjectRef(), c.severity(), Case.Status.CLOSED, c.signals(),
                c.openedAt(), c.lastSignalAt(), c.acknowledgeBy(), c.resolveBy(), c.assignee(), c.acknowledgedAt(),
                Optional.of(new Case.Resolution(Objects.requireNonNull(reason, "reason"), by, at)));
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

    private boolean suppressed(Case closed, Instant at) {
        Case.Resolution r = closed.resolution().orElseThrow();
        return r.reason() != Case.Reason.CONFIRMED_INCIDENT && at.isBefore(r.at().plus(quiet));
    }

    private Case join(Case c, Signal s) {
        Severity worst = s.severity().compareTo(c.severity()) < 0 ? s.severity() : c.severity();
        Instant ackBy = c.acknowledgeBy();
        Instant resolveBy = c.resolveBy();
        if (worst != c.severity()) {
            SlaPolicy.Times times = policy.of(worst);
            ackBy = min(ackBy, s.at().plus(times.acknowledge()));
            resolveBy = min(resolveBy, s.at().plus(times.resolve()));
        }
        return new Case(c.number(), c.detector(), c.tenantRef(), c.subjectRef(), worst, c.status(), c.signals() + 1, c.openedAt(),
                s.at(), ackBy, resolveBy, c.assignee(), c.acknowledgedAt(), c.resolution());
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    private Case open(long number) {
        Case c = cases.get(number);
        if (c == null) {
            throw new IllegalArgumentException("no such case");
        }
        if (c.status() == Case.Status.CLOSED) {
            throw new IllegalStateException("the case is closed");
        }
        return c;
    }
}
