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

import java.time.Instant;
import java.util.Optional;

/**
 * A matter being looked into: the signals folded into it, its severity (the worst seen), who has it, and how it ended.
 *
 * @param acknowledgeBy when someone must have taken it
 * @param resolveBy     when it must be closed
 */
public record Case(long number, String detector, String tenantRef, String subjectRef, Severity severity, Status status, int signals,
        Instant openedAt, Instant lastSignalAt, Instant acknowledgeBy, Instant resolveBy, Optional<String> assignee,
        Optional<Instant> acknowledgedAt, Optional<Resolution> resolution) {

    public enum Status {
        OPEN, ACKNOWLEDGED, CLOSED
    }

    /** Why a case was closed: the codes feed the detector's false-positive rate. */
    public enum Reason {
        CONFIRMED_INCIDENT, FALSE_POSITIVE, EXPECTED_ACTIVITY, DUPLICATE
    }

    public record Resolution(Reason reason, String by, Instant at) {
    }

    /** Whether the time to acknowledge has passed without anyone taking it. */
    public boolean acknowledgementOverdue(Instant now) {
        return status == Status.OPEN && now.isAfter(acknowledgeBy);
    }

    public boolean resolutionOverdue(Instant now) {
        return status != Status.CLOSED && now.isAfter(resolveBy);
    }
}
