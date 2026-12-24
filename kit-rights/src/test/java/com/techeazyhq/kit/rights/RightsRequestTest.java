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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RightsRequestTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final RightsRequest request = RightsRequest.receive("r1", "t", "s", RightsRequest.Kind.ACCESS,
            RightsRequest.Source.DIRECT, Duration.ofDays(30), NOW);

    @Test
    void nothingIsDoneBeforeTheIdentityIsVerified() {
        assertThrows(IllegalStateException.class, () -> request.start("o1", NOW));

        RightsRequest done = request.verify("o1", "otp-1", NOW).start("o1", NOW).complete("o1", "export-1", NOW);

        assertEquals(3, done.history().size());
        assertThrows(IllegalStateException.class, () -> done.reject("o1", "LATE", NOW));
    }

    @Test
    void aRequestHasADueDate() {
        assertEquals(NOW.plus(Duration.ofDays(30)), request.dueAt());
        assertFalse(request.overdue(NOW.plus(Duration.ofDays(29))));
        assertTrue(request.overdue(NOW.plus(Duration.ofDays(31))));
        assertFalse(request.reject("o1", "NOT_THE_PERSON", NOW).overdue(NOW.plus(Duration.ofDays(31))));
    }
}
