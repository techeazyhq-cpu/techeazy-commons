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
import java.util.Objects;
import java.util.Optional;

/**
 * The rules of a case, apart from where cases are kept, so that {@link CaseBoard} and a product's own store decide alike. Every method
 * is pure: it answers the case as it then is and changes nothing.
 */
public final class CaseRules {

    private final SlaPolicy policy;
    private final Duration quiet;

    public CaseRules(SlaPolicy policy, Duration quiet) {
        this.policy = Objects.requireNonNull(policy, "policy");
        this.quiet = Objects.requireNonNull(quiet, "quiet");
    }

    /**
     * Whether a signal about the same matter (detector, tenant and subject) as {@code latest}, the newest case on it, belongs to that
     * case: it is not closed, or it was closed less than the quiet period ago as anything but a confirmed incident.
     */
    public boolean belongsTo(Case latest, Signal signal) {
        if (latest.status() != Case.Status.CLOSED) {
            return true;
        }
        Case.Resolution r = latest.resolution().orElseThrow();
        return r.reason() != Case.Reason.CONFIRMED_INCIDENT && signal.at().isBefore(r.at().plus(quiet));
    }

    public Case opened(long number, Signal signal) {
        SlaPolicy.Times times = policy.of(signal.severity());
        return new Case(number, signal.detector(), signal.tenantRef(), signal.subjectRef(), signal.severity(), Case.Status.OPEN, 1,
                signal.at(), signal.at(), signal.at().plus(times.acknowledge()), signal.at().plus(times.resolve()), Optional.empty(),
                Optional.empty(), Optional.empty());
    }

    /** The case with one more signal: it takes the worse severity, and its times get shorter, never longer. */
    public Case joined(Case c, Signal s) {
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

    /** @throws IllegalStateException when the case is closed or already taken */
    public Case acknowledged(Case c, String by, Instant at) {
        open(c);
        if (c.status() == Case.Status.ACKNOWLEDGED) {
            throw new IllegalStateException("the case is already taken");
        }
        return new Case(c.number(), c.detector(), c.tenantRef(), c.subjectRef(), c.severity(), Case.Status.ACKNOWLEDGED, c.signals(),
                c.openedAt(), c.lastSignalAt(), c.acknowledgeBy(), c.resolveBy(), Optional.of(by), Optional.of(at), Optional.empty());
    }

    /** @throws IllegalStateException when the case is closed already */
    public Case closed(Case c, Case.Reason reason, String by, Instant at) {
        open(c);
        return new Case(c.number(), c.detector(), c.tenantRef(), c.subjectRef(), c.severity(), Case.Status.CLOSED, c.signals(),
                c.openedAt(), c.lastSignalAt(), c.acknowledgeBy(), c.resolveBy(), c.assignee(), c.acknowledgedAt(),
                Optional.of(new Case.Resolution(Objects.requireNonNull(reason, "reason"), by, at)));
    }

    private static void open(Case c) {
        if (c.status() == Case.Status.CLOSED) {
            throw new IllegalStateException("the case is closed");
        }
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
