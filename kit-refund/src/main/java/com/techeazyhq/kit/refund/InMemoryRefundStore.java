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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** The refund store in memory, for tests. */
public final class InMemoryRefundStore implements RefundStore {

    private final Map<String, Refund> byKey = new LinkedHashMap<>();

    @Override
    public Mono<Refund> open(Refund refund, long paidMinor) {
        return Mono.fromSupplier(() -> {
            synchronized (byKey) {
                Refund kept = byKey.get(refund.key());
                if (kept != null) {
                    return kept;
                }
                long already = byKey.values().stream()
                        .filter(r -> r.paymentRef().equals(refund.paymentRef()) && r.status() != Refund.Status.FAILED)
                        .mapToLong(Refund::amountMinor).sum();
                if (already + refund.amountMinor() > paidMinor) {
                    throw new ExceedsPayment(refund.paymentRef());
                }
                byKey.put(refund.key(), refund);
                return refund;
            }
        });
    }

    @Override
    public Mono<Void> update(Refund refund) {
        return Mono.fromRunnable(() -> {
            synchronized (byKey) {
                byKey.put(refund.key(), refund);
            }
        });
    }

    @Override
    public Flux<Refund> unsettled() {
        return Flux.defer(() -> {
            synchronized (byKey) {
                List<Refund> open = byKey.values().stream()
                        .filter(r -> r.status() == Refund.Status.REQUESTED || r.status() == Refund.Status.UNKNOWN).toList();
                return Flux.fromIterable(open);
            }
        });
    }
}
