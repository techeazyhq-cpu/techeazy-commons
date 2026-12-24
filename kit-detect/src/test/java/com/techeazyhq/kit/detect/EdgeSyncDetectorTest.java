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

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EdgeSyncDetectorTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final EdgeSyncDetector detector = new EdgeSyncDetector(
            new EdgeSyncDetector.Limits(Duration.ofMinutes(2), Duration.ofHours(24)));

    private List<String> check(Instant edgeClock, Instant lastSync, Map<String, String> edge, Map<String, String> cloud) {
        return detector.check(new EdgeSyncDetector.SyncReport("t", "edge1", edgeClock, NOW, lastSync, edge, cloud)).stream()
                .map(Finding::reason).toList();
    }

    @Test
    void matchingSidesRaiseNothing() {
        assertEquals(List.of(), check(NOW, NOW.minusSeconds(60), Map.of("orders", "a"), Map.of("orders", "a")));
    }

    @Test
    void divergenceSkewAndALongAbsenceAreAlerted() {
        assertEquals(List.of("divergence:bills", "divergence:orders", "clock-skew", "offline-too-long"),
                check(NOW.plusSeconds(600), NOW.minus(Duration.ofDays(2)), Map.of("orders", "a"),
                        Map.of("orders", "b", "bills", "c")));
    }
}
