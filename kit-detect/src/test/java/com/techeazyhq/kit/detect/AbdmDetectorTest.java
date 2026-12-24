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
import org.junit.jupiter.api.Test;

class AbdmDetectorTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final AbdmDetector detector = new AbdmDetector(
            new AbdmDetector.Limits(Duration.ofMinutes(10), Duration.ofMinutes(5), 1, 2, 3, 3.0));

    private List<String> callback(String nonce, Instant sentAt, boolean signed, boolean decrypted) {
        return detector.observe(new AbdmDetector.Callback("t", "gw", nonce, sentAt, NOW, signed, decrypted)).stream()
                .map(Finding::reason).toList();
    }

    @Test
    void unsignedStaleAndReplayedCallbacksAreRejected() {
        assertEquals(List.of("unsigned-callback"), callback("n1", NOW, false, true));
        assertEquals(List.of(), callback("n1", NOW, true, true));
        assertEquals(List.of("replay"), callback("n1", NOW, true, true));
        assertEquals(List.of("stale-callback"), callback("n2", NOW.minusSeconds(3600), true, true));
    }

    @Test
    void repeatedDecryptFailuresAndHeavyFetchingAreAlerted() {
        assertEquals(List.of(), callback("n1", NOW, true, false));
        assertEquals(List.of("decrypt-failures"), callback("n2", NOW, true, false));
        detector.fetched("t", "gw", NOW);
        detector.fetched("t", "gw", NOW);
        assertEquals("abnormal-fetch-volume", detector.fetched("t", "gw", NOW).getFirst().reason());
    }

    @Test
    void aSpikeOfRequestsIsFlagged() {
        for (int i = 0; i < 3; i++) {
            assertEquals(List.of(), detector.requested("t", "hiu", 1, NOW));
        }
        assertEquals("request-spike", detector.requested("t", "hiu", 1, NOW).getFirst().reason());
    }
}
