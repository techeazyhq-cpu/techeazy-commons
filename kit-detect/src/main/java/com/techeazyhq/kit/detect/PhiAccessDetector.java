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

package com.techeazyhq.kit.detect;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AD-04 snooping and AD-05 break-glass abuse, over record reads in the order they happened. It keeps the last window of each actor in
 * memory: one instance per process, and a restart forgets.
 */
public final class PhiAccessDetector {

    /** How many patients without a relationship, and how many broken glasses, in one window are too many. */
    public record Limits(Duration window, int strangers, int breakGlasses) {
    }

    private final Limits limits;
    private final Map<String, Deque<RecordAccess>> recent = new HashMap<>();

    public PhiAccessDetector(Limits limits) {
        this.limits = limits;
    }

    public synchronized List<Finding> observe(RecordAccess a) {
        Deque<RecordAccess> seen = recent.computeIfAbsent(a.tenantRef() + "|" + a.actorRef(), k -> new ArrayDeque<>());
        Instant from = a.at().minus(limits.window());
        while (!seen.isEmpty() && seen.peekFirst().at().isBefore(from)) {
            seen.removeFirst();
        }
        seen.addLast(a);
        List<Finding> found = new ArrayList<>();
        if (a.ownRecord()) {
            found.add(finding("AD-04", "own-record", a, Finding.Advice.ALERT));
        }
        if (!a.relationship() && !a.breakGlass() && !a.ownRecord()) {
            found.add(finding("AD-04", "no-care-relationship", a, Finding.Advice.ALERT));
            if (seen.stream().filter(x -> !x.relationship() && !x.breakGlass()).map(RecordAccess::patientRef).distinct().count() > limits.strangers()) {
                found.add(finding("AD-04", "many-patients-without-relationship", a, Finding.Advice.REVOKE_SESSION));
            }
        }
        if (a.breakGlass()) {
            if (a.justification() == null || a.justification().isBlank()) {
                found.add(finding("AD-05", "break-glass-without-justification", a, Finding.Advice.ALERT));
            }
            if (seen.stream().filter(RecordAccess::breakGlass).map(RecordAccess::patientRef).distinct().count() > limits.breakGlasses()) {
                found.add(finding("AD-05", "break-glass-repeated", a, Finding.Advice.STEP_UP));
            }
        }
        return found;
    }

    private static Finding finding(String detector, String reason, RecordAccess a, Finding.Advice advice) {
        return new Finding(detector, reason, a.tenantRef(), a.actorRef(), advice, a.at());
    }
}
