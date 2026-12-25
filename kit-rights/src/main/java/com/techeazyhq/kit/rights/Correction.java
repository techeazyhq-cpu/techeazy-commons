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

import java.time.Instant;
import java.util.Objects;

/**
 * A request to correct one field of a person's record. Someone other than the person asking decides it, it is applied only once approved,
 * and the whole trail names who and when. The values themselves stay with the record; this keeps only which field.
 */
public record Correction(String ref, String recordRef, String field, String requestedBy, State state, String decidedBy,
        String reasonCode, Instant requestedAt, Instant decidedAt, Instant appliedAt) {

    public enum State {
        REQUESTED, APPROVED, REFUSED, APPLIED
    }

    public static Correction request(String ref, String recordRef, String field, String by, Instant at) {
        Objects.requireNonNull(ref, "ref");
        Objects.requireNonNull(recordRef, "recordRef");
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(by, "by");
        return new Correction(ref, recordRef, field, by, State.REQUESTED, null, null, at, null, null);
    }

    public Correction approve(String by, Instant at) {
        return decide(State.APPROVED, by, null, at);
    }

    public Correction refuse(String by, String reason, Instant at) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("a refusal has a reason");
        }
        return decide(State.REFUSED, by, reason, at);
    }

    public Correction applied(Instant at) {
        if (state != State.APPROVED) {
            throw new IllegalStateException("only an approved correction is applied");
        }
        return new Correction(ref, recordRef, field, requestedBy, State.APPLIED, decidedBy, reasonCode, requestedAt, decidedAt, at);
    }

    private Correction decide(State to, String by, String reason, Instant at) {
        Objects.requireNonNull(by, "by");
        if (state != State.REQUESTED) {
            throw new IllegalStateException("the correction has already been decided");
        }
        if (by.equals(requestedBy)) {
            throw new IllegalStateException("the person who asked does not decide");
        }
        return new Correction(ref, recordRef, field, requestedBy, to, by, reason, requestedAt, at, null);
    }
}
