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

class PhiAccessDetectorTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private final PhiAccessDetector detector = new PhiAccessDetector(new PhiAccessDetector.Limits(Duration.ofHours(1), 2, 2));

    private List<String> read(String patient, boolean relationship, boolean glass, String why, int minute) {
        return detector.observe(new RecordAccess("t1", "a1", patient, false, relationship, glass, why, NOW.plus(Duration.ofMinutes(minute))))
                .stream().map(Finding::reason).toList();
    }

    @Test
    void aReadByTheCareTeamIsQuiet() {
        assertTrue(read("p1", true, false, null, 0).isEmpty());
    }

    @Test
    void seededSnoopingIsFlaggedWithReasonCodes() {
        assertEquals(List.of("no-care-relationship"), read("p1", false, false, null, 0));
        read("p2", false, false, null, 1);
        assertEquals(List.of("no-care-relationship", "many-patients-without-relationship"), read("p3", false, false, null, 2));
    }

    @Test
    void readingTheSameStrangerAgainIsOnePatient() {
        read("p1", false, false, null, 0);
        read("p1", false, false, null, 1);
        assertEquals(List.of("no-care-relationship"), read("p1", false, false, null, 2));
    }

    @Test
    void breakGlassWithoutAReasonOrTooOftenIsFlagged() {
        assertEquals(List.of("break-glass-without-justification"), read("p1", false, true, " ", 0));
        read("p2", false, true, "EMERGENCY", 1);
        assertEquals(List.of("break-glass-repeated"), read("p3", false, true, "EMERGENCY", 2));
        assertTrue(read("p4", false, true, "EMERGENCY", 90).isEmpty());
    }

    @Test
    void readingOnesOwnRecordIsFlagged() {
        assertEquals("own-record", detector.observe(new RecordAccess("t1", "a1", "p9", true, false, false, null, NOW)).get(0).reason());
    }
}
