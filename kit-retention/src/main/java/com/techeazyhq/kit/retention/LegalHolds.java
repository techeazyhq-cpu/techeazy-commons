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

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The register of legal holds. Placing and releasing a hold are the acts of a person with the right to (a DPO, counsel), and are
 * themselves audited by the product; this port only keeps them.
 */
public interface LegalHolds {

    /** Places a hold on {@code scope} and answers it. */
    Mono<LegalHold> place(ErasureScope scope, String reasonCode, String placedBy);

    /** Releases the hold {@code id}; releasing one that is not held is a no-op. */
    Mono<Void> release(String id, String releasedBy);

    /**
     * The holds that stop erasing {@code scope}: every hold whose scope overlaps it. A register that cannot answer fails the
     * {@code Flux} with an error; it never answers "none" when it does not know.
     */
    Flux<LegalHold> stopping(ErasureScope scope);

    /**
     * A register that is not there yet: every question fails with {@link LegalHoldsUnavailableException}, so nothing is erased
     * until a real register is configured. A product wires this rather than nothing, to say so.
     */
    static LegalHolds notConfigured() {
        return new LegalHolds() {
            @Override
            public Mono<LegalHold> place(ErasureScope scope, String reasonCode, String placedBy) {
                return Mono.error(new LegalHoldsUnavailableException("no legal-hold register is configured"));
            }

            @Override
            public Mono<Void> release(String id, String releasedBy) {
                return Mono.error(new LegalHoldsUnavailableException("no legal-hold register is configured"));
            }

            @Override
            public Flux<LegalHold> stopping(ErasureScope scope) {
                return Flux.error(new LegalHoldsUnavailableException("no legal-hold register is configured"));
            }
        };
    }
}
