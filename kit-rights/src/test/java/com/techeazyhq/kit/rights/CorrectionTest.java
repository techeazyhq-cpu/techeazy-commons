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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class CorrectionTest {

    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    private final Correction asked = Correction.request("c1", "rec-1", "name", "p1", NOW);

    @Test
    void aCorrectionIsAppliedOnlyOnceSomeoneElseApprovedIt() {
        assertThrows(IllegalStateException.class, () -> asked.applied(NOW));
        assertThrows(IllegalStateException.class, () -> asked.approve("p1", NOW));

        Correction applied = asked.approve("officer", NOW).applied(NOW);
        assertEquals(Correction.State.APPLIED, applied.state());
        assertEquals("officer", applied.decidedBy());
    }

    @Test
    void aRefusalSaysWhy() {
        assertThrows(IllegalArgumentException.class, () -> asked.refuse("officer", " ", NOW));
        assertEquals("NOT_AN_ERROR", asked.refuse("officer", "NOT_AN_ERROR", NOW).reasonCode());
    }
}
