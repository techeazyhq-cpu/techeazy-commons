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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class RefundsTest {

    /** A gateway that can lose its answer after doing the work. */
    private static final class Gateway implements RefundProvider {
        final Map<String, Outcome> done = new HashMap<>();
        int sent;
        boolean loseAnswer;
        boolean down;

        @Override
        public Mono<Answer> refund(Refund r) {
            return Mono.defer(() -> {
                if (down) {
                    return Mono.error(new IllegalStateException("down"));
                }
                sent++;
                done.put(r.key(), Outcome.SUCCEEDED);
                return loseAnswer ? Mono.error(new IllegalStateException("timed out"))
                        : Mono.just(new Answer(Outcome.SUCCEEDED, "gw-" + r.key()));
            });
        }

        @Override
        public Mono<Answer> status(String key) {
            return Mono.defer(() -> down ? Mono.error(new IllegalStateException("down"))
                    : Mono.just(new Answer(done.getOrDefault(key, Outcome.NOT_FOUND), done.containsKey(key) ? "gw-" + key : null)));
        }
    }

    private final Gateway gateway = new Gateway();
    private final Refunds refunds = new Refunds(new InMemoryRefundStore(), gateway);

    @Test
    void retriedRefundDoesNotPayTwice() {
        gateway.loseAnswer = true;
        assertEquals(Refund.Status.UNKNOWN, refunds.refund("k1", "pay-1", 500, 1000).block().status());

        gateway.loseAnswer = false;
        assertEquals(Refund.Status.SUCCEEDED, refunds.refund("k1", "pay-1", 500, 1000).block().status());
        assertEquals(Refund.Status.SUCCEEDED, refunds.refund("k1", "pay-1", 500, 1000).block().status());
        assertEquals(1, gateway.sent);
    }

    @Test
    void reconciliationSettlesWhatWasNeverSentAndWhatWas() {
        gateway.down = true;
        refunds.refund("k1", "pay-1", 500, 1000).block();
        gateway.down = false;

        assertEquals(Refund.Status.SUCCEEDED, refunds.reconcile().blockFirst().status());
        assertEquals(0, refunds.reconcile().count().block());
        assertEquals(1, gateway.sent);
    }

    @Test
    void refundsNeverExceedThePaymentAndAKeyIsNotReused() {
        refunds.refund("k1", "pay-1", 700, 1000).block();

        assertThrows(RefundStore.ExceedsPayment.class, () -> refunds.refund("k2", "pay-1", 400, 1000).block());
        assertThrows(RefundStore.KeyReused.class, () -> refunds.refund("k1", "pay-1", 100, 1000).block());
        assertThrows(IllegalArgumentException.class, () -> refunds.refund("k3", "pay-1", 0, 1000).block());
    }
}
