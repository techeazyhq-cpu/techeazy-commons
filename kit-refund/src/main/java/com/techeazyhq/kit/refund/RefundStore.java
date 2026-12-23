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

package com.techeazyhq.kit.refund;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Where refunds are kept. */
public interface RefundStore {

    /** A key was used again for a different payment or amount. */
    final class KeyReused extends RuntimeException {
        public KeyReused(String key) {
            super("the refund key " + key + " was used for a different refund");
        }
    }

    /** The refunds of the payment would together exceed what was paid. */
    final class ExceedsPayment extends RuntimeException {
        public ExceedsPayment(String paymentRef) {
            super("the refunds of " + paymentRef + " would exceed what was paid");
        }
    }

    /**
     * Records the refund, in one step: answers the one already kept under its key; otherwise keeps it, unless the refunds of the payment
     * that have not failed would with it exceed {@code paidMinor}.
     */
    Mono<Refund> open(Refund refund, long paidMinor);

    Mono<Void> update(Refund refund);

    /** Refunds not yet known to have succeeded or failed. */
    Flux<Refund> unsettled();
}
