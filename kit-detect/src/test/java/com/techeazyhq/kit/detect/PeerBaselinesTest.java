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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PeerBaselinesTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    @Test
    void aLargeEnoughGroupHasABaselineThatOneExtremeDoesNotMove() {
        List<PeerBaselines.Observation> seen = new ArrayList<>();
        IntStream.rangeClosed(1, 10).forEach(i -> seen.add(new PeerBaselines.Observation("big", i == 10 ? 1000 : i)));
        seen.add(new PeerBaselines.Observation("small", 1));

        PeerBaselines.Snapshot snapshot = PeerBaselines.compute(seen, NOW);

        assertEquals(new PeerBaselines.Baseline(5.5, 2.5, 10), snapshot.groups().get("big"));
        assertFalse(snapshot.groups().containsKey("small"));
    }

    @Test
    void baselinesAreRefreshedDaily() {
        PeerBaselines.Snapshot snapshot = PeerBaselines.compute(List.of(), NOW);

        assertFalse(snapshot.stale(NOW.plus(Duration.ofHours(23))));
        assertTrue(snapshot.stale(NOW.plus(Duration.ofDays(1))));
    }
}
