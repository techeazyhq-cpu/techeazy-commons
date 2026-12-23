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

import java.util.Objects;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Refunds that do not pay twice. A refund is recorded before the provider is asked; a retry of the same key never asks again for one that
 * is settled, and asks the provider what happened before sending again for one that is not. Refunds of a payment never exceed it.
 */
public final class Refunds {

    private final RefundStore store;
    private final RefundProvider provider;

    public Refunds(RefundStore store, RefundProvider provider) {
        this.store = Objects.requireNonNull(store, "store");
        this.provider = Objects.requireNonNull(provider, "provider");
    }

    /** Refunds {@code amountMinor} of a payment of {@code paidMinor}; safe to call again with the same key. */
    public Mono<Refund> refund(String key, String paymentRef, long amountMinor, long paidMinor) {
        return Mono.defer(() -> {
            Refund wanted = new Refund(key, paymentRef, amountMinor, Refund.Status.REQUESTED, null);
            return store.open(wanted, paidMinor).flatMap(kept -> {
                if (!kept.paymentRef().equals(paymentRef) || kept.amountMinor() != amountMinor) {
                    return Mono.error(new RefundStore.KeyReused(key));
                }
                return settle(kept);
            });
        });
    }

    /** Settles every refund whose outcome is not known; run it on a timer. */
    public Flux<Refund> reconcile() {
        return store.unsettled().concatMap(this::settle);
    }

    /** Asks the provider what it knows first, and sends only if it never received the key. */
    private Mono<Refund> settle(Refund refund) {
        if (refund.status() == Refund.Status.SUCCEEDED || refund.status() == Refund.Status.FAILED) {
            return Mono.just(refund);
        }
        return provider.status(refund.key())
                .flatMap(known -> known.outcome() == RefundProvider.Outcome.NOT_FOUND
                        ? store.update(refund.with(Refund.Status.UNKNOWN, null)).then(provider.refund(refund)) : Mono.just(known))
                .map(answer -> refund.with(switch (answer.outcome()) {
                    case SUCCEEDED -> Refund.Status.SUCCEEDED;
                    case FAILED -> Refund.Status.FAILED;
                    case PENDING, NOT_FOUND -> Refund.Status.UNKNOWN;
                }, answer.providerRef()))
                .onErrorResume(unreachable -> Mono.just(refund.with(Refund.Status.UNKNOWN, refund.providerRef())))
                .flatMap(next -> store.update(next).thenReturn(next));
    }
}
