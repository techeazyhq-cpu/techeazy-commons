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

class EdgeDetectorTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private final EdgeDetector detector = new EdgeDetector(new EdgeDetector.Limits(Duration.ofMinutes(5), 2, 4, 100, 1_000));

    private List<String> call(String object, boolean found, long records, long bytes, int second) {
        return detector.observe(new ApiCall("t1", "c1", object, found, records, bytes, NOW.plusSeconds(second))).stream()
                .map(Finding::reason).toList();
    }

    @Test
    void ordinaryUseIsQuiet() {
        assertTrue(call("o1", true, 10, 100, 0).isEmpty());
        assertTrue(call("o1", true, 10, 100, 1).isEmpty());
    }

    @Test
    void guessingIdsIsAdvisedToBeBlocked() {
        call("x1", false, 0, 0, 0);
        call("x2", false, 0, 0, 1);
        assertEquals(List.of("enumeration"), call("x3", false, 0, 0, 2));
        assertTrue(call("x4", false, 0, 0, 600).isEmpty());
    }

    @Test
    void walkingManyObjectsOrTakingTooMuchIsFlagged() {
        for (int i = 0; i < 4; i++) {
            call("o" + i, true, 1, 1, i);
        }
        assertEquals(List.of("scraping"), call("o5", true, 1, 1, 5));
        assertEquals(List.of("scraping", "large-outbound-data"), call("o6", true, 200, 1, 6));
    }
}
