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

package com.techeazyhq.kit.retention;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class EphemeralStoreTest {

    private static final class Moving extends Clock {
        private Instant now = Instant.parse("2026-12-01T00:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final Moving clock = new Moving();
    private final EphemeralStore<String> store = new EphemeralStore<>(clock);

    @Test
    void dataIsGoneAtItsTimeWithOrWithoutASweep() {
        store.put("a", "record", clock.now.plusSeconds(60));
        store.put("b", "record", clock.now.plusSeconds(60));
        store.put("a", "record again", clock.now.plusSeconds(600));
        assertEquals(Optional.of("record again"), store.get("a"));

        clock.now = clock.now.plusSeconds(60);
        assertEquals(Optional.empty(), store.get("a"));
        assertEquals(1, store.sweep());
        assertThrows(IllegalArgumentException.class, () -> store.put("c", "late", clock.now));
    }
}
