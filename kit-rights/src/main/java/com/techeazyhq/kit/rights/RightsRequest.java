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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A person's request about their data, from intake to outcome. Nothing is done for it before their identity is verified, it has a due
 * date from the day it arrives, and every step is kept. References and codes only, never the data itself.
 */
public record RightsRequest(String requestRef, String tenantRef, String subjectRef, Kind kind, Source source, State state,
        Instant receivedAt, Instant dueAt, List<Step> history) {

    public enum Kind {
        ACCESS, CORRECTION, ERASURE, NOMINATION
    }

    /** Came straight from the person, or relayed by the consent manager. */
    public enum Source {
        DIRECT, RELAYED
    }

    public enum State {
        RECEIVED, VERIFIED, IN_PROGRESS, COMPLETED, REJECTED
    }

    /** {@code ref} is the evidence, outcome or reason code of the step. */
    public record Step(State to, String by, String ref, Instant at) {
    }

    public RightsRequest {
        history = List.copyOf(history);
    }

    public static RightsRequest receive(String requestRef, String tenantRef, String subjectRef, Kind kind, Source source,
            Duration within, Instant at) {
        Objects.requireNonNull(requestRef, "requestRef");
        Objects.requireNonNull(tenantRef, "tenantRef");
        Objects.requireNonNull(subjectRef, "subjectRef");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(source, "source");
        return new RightsRequest(requestRef, tenantRef, subjectRef, kind, source, State.RECEIVED, at, at.plus(within), List.of());
    }

    public RightsRequest verify(String by, String evidenceRef, Instant at) {
        return move(State.VERIFIED, by, evidenceRef, at, state == State.RECEIVED);
    }

    public RightsRequest start(String by, Instant at) {
        return move(State.IN_PROGRESS, by, "started", at, state == State.VERIFIED);
    }

    public RightsRequest complete(String by, String outcomeRef, Instant at) {
        return move(State.COMPLETED, by, outcomeRef, at, state == State.IN_PROGRESS);
    }

    /** A refusal is possible at any open state and names its ground. */
    public RightsRequest reject(String by, String reasonCode, Instant at) {
        return move(State.REJECTED, by, reasonCode, at, open());
    }

    public boolean open() {
        return state != State.COMPLETED && state != State.REJECTED;
    }

    /** True when the request was closed after its due date, or is still open past it. */
    public boolean overdue(Instant now) {
        Instant end = open() ? now : history.getLast().at();
        return end.isAfter(dueAt);
    }

    private RightsRequest move(State to, String by, String ref, Instant at, boolean allowed) {
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
        if (ref == null || ref.isBlank()) {
            throw new IllegalArgumentException("a step says what it rests on");
        }
        if (!allowed) {
            throw new IllegalStateException("a request cannot go from " + state + " to " + to);
        }
        List<Step> steps = new ArrayList<>(history);
        steps.add(new Step(to, by, ref, at));
        return new RightsRequest(requestRef, tenantRef, subjectRef, kind, source, to, receivedAt, dueAt, steps);
    }
}
