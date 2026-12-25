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

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Data held only until a stated time, such as records fetched from another provider with a date to erase them by. It is never readable at
 * or after that time, whether or not the sweep has run, and it lives in memory only.
 */
public final class EphemeralStore<V> {

    private record Held<V>(V value, Instant eraseAt) {
    }

    private final Clock clock;
    private final Map<String, Held<V>> items = new HashMap<>();

    public EphemeralStore(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Keeps {@code value} until {@code eraseAt}. Putting again cannot move the erasure later. */
    public synchronized void put(String key, V value, Instant eraseAt) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        if (!eraseAt.isAfter(clock.instant())) {
            throw new IllegalArgumentException("the time to erase has already come");
        }
        Held<V> before = items.get(key);
        Instant at = before != null && before.eraseAt().isBefore(eraseAt) ? before.eraseAt() : eraseAt;
        items.put(key, new Held<>(value, at));
    }

    public synchronized Optional<V> get(String key) {
        Held<V> held = items.get(key);
        if (held != null && !clock.instant().isBefore(held.eraseAt())) {
            items.remove(key);
            return Optional.empty();
        }
        return Optional.ofNullable(held).map(Held::value);
    }

    /** Drops everything that is due and says how many, for the erasure record. */
    public synchronized int sweep() {
        Instant now = clock.instant();
        int before = items.size();
        items.values().removeIf(h -> !now.isBefore(h.eraseAt()));
        return before - items.size();
    }
}
