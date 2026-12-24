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

package com.techeazyhq.kit.access;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StepUpTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final StepUp stepUp = new StepUp(Map.of("share", new StepUp.Rule(Duration.ofMinutes(5), Set.of("otp", "biometric"))));

    private static StepUp.Proof proof(int secondsAgo, String method) {
        return new StepUp.Proof(NOW.minusSeconds(secondsAgo), Set.of(method));
    }

    @Test
    void sharingNeedsARecentStrongProof() {
        assertTrue(stepUp.satisfied("share", proof(60, "otp"), NOW));
        assertFalse(stepUp.satisfied("share", proof(600, "otp"), NOW));
        assertFalse(stepUp.satisfied("share", proof(60, "password"), NOW));
        assertFalse(stepUp.satisfied("share", proof(-60, "otp"), NOW));
        assertFalse(stepUp.satisfied("share", null, NOW));
        assertTrue(stepUp.satisfied("view", null, NOW));
    }
}
