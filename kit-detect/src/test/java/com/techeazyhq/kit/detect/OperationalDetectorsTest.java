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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class OperationalDetectorsTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private final NotificationCheck notices = new NotificationCheck();

    @Test
    void anIdentifierAnOptOutOrAFloodIsFlagged() {
        assertTrue(notices.check("t1", "reminder", "Your visit is at 10:30. Open the app.", false, 10, 10, NOW).isEmpty());
        for (String text : List.of("Call 9876543210", "Write to a.b@example.com", "Aadhaar 1234 5678 9012", "ABHA 12-3456-7890-1234")) {
            assertEquals("identifier-in-message", notices.check("t1", "m", text, false, 1, 1, NOW).get(0).reason(), text);
        }
        assertEquals(List.of("opted-out", "abnormal-volume"),
                notices.check("t1", "m", "Hello", true, 100, 10, NOW).stream().map(Finding::reason).toList());
    }

    @Test
    void duplicateIdentitiesGoToReview() {
        var entries = List.of(new RegistryDuplicates.Entry("p1", "a", "ph"), new RegistryDuplicates.Entry("p2", "a", "ph"),
                new RegistryDuplicates.Entry("p3", null, "ph"), new RegistryDuplicates.Entry("p4", "b", null));

        assertEquals(List.of("abha-on-several-records", "one-phone-many-patients"),
                new RegistryDuplicates(2).check("t1", entries, NOW).stream().map(Finding::reason).toList());
    }

    @Test
    void platformTroubleIsFlagged() {
        var health = new PlatformHealth(0.01, Duration.ofMinutes(1));

        assertTrue(health.check(new PlatformHealth.Sample("s", 100, 1, Duration.ofSeconds(5), 10, 10, "c1", "c1", NOW)).isEmpty());
        assertEquals(List.of("error-budget-exceeded", "lag-over-budget", "cost-spike", "config-drift"),
                health.check(new PlatformHealth.Sample("s", 100, 5, Duration.ofMinutes(9), 50, 10, "c1", "c2", NOW)).stream()
                        .map(Finding::reason).toList());
    }
}
