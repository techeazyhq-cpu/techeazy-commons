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
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Holds in memory: for tests and synthetic data. A process restart forgets them, so never a real register. */
public final class InMemoryLegalHolds implements LegalHolds {

    private final Map<String, LegalHold> held = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryLegalHolds(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Mono<LegalHold> place(ErasureScope scope, String reasonCode, String placedBy) {
        return Mono.fromSupplier(() -> {
            LegalHold hold = new LegalHold(UUID.randomUUID().toString(), scope, reasonCode, placedBy, clock.instant());
            held.put(hold.id(), hold);
            return hold;
        });
    }

    @Override
    public Mono<Void> release(String id, String releasedBy) {
        return Mono.fromRunnable(() -> held.remove(id));
    }

    @Override
    public Flux<LegalHold> stopping(ErasureScope scope) {
        return Flux.defer(() -> Flux.fromIterable(held.values()).filter(h -> h.scope().overlaps(scope)));
    }
}
