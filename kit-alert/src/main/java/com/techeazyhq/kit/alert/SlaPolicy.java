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
import java.util.EnumMap;
import java.util.Map;

/** For each severity, how long to take a case and how long to close it. A product sets its own. */
public record SlaPolicy(Map<Severity, Times> times) {

    public record Times(Duration acknowledge, Duration resolve) {

        public Times {
            if (acknowledge.isNegative() || acknowledge.isZero() || resolve.compareTo(acknowledge) < 0) {
                throw new IllegalArgumentException("time to acknowledge is positive and no longer than time to resolve");
            }
        }
    }

    public SlaPolicy {
        times = new EnumMap<>(times);
        if (times.size() != Severity.values().length) {
            throw new IllegalArgumentException("every severity has its times");
        }
    }

    /** A starting point: P1 15 minutes and 4 hours, P2 an hour and a day, P3 eight hours and three days, P4 a day and a week. */
    public static SlaPolicy standard() {
        return new SlaPolicy(Map.of(
                Severity.P1, new Times(Duration.ofMinutes(15), Duration.ofHours(4)),
                Severity.P2, new Times(Duration.ofHours(1), Duration.ofDays(1)),
                Severity.P3, new Times(Duration.ofHours(8), Duration.ofDays(3)),
                Severity.P4, new Times(Duration.ofDays(1), Duration.ofDays(7))));
    }

    Times of(Severity severity) {
        return times.get(severity);
    }
}
