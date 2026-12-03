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


package com.techeazyhq.kit.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

/**
 * What every {@link NotificationPort} adapter does, whatever is behind it: extend this in the adapter's test and return a
 * port that talks to a real or faithful fake service. A send is accepted with a request id; the same send again with the
 * same key is a replay; the same key on a different send is refused, never sent.
 */
public abstract class NotificationPortContract {

    protected abstract NotificationPort port();

    private static Notification sms(String key, String code) {
        return Notification.template(Channel.SMS, "+919800000001", "appointment-reminder-sms", Map.of("code", code), key);
    }

    @Test
    void anAcceptedSendHasARequestId() {
        StepVerifier.create(port().send(sms("contract-" + UUID.randomUUID(), "1")))
                .assertNext(r -> {
                    assertNotNull(r.requestId());
                    assertFalse(r.idempotentReplay());
                })
                .verifyComplete();
    }

    @Test
    void theSameSendWithTheSameKeyIsAReplay() {
        String key = "contract-" + UUID.randomUUID();
        NotificationReceipt first = port().send(sms(key, "1")).block();
        StepVerifier.create(port().send(sms(key, "1")))
                .assertNext(r -> {
                    assertTrue(r.idempotentReplay());
                    assertEquals(first.requestId(), r.requestId());
                })
                .verifyComplete();
    }

    @Test
    void aDifferentSendWithAUsedKeyIsRefused() {
        String key = "contract-" + UUID.randomUUID();
        port().send(sms(key, "1")).block();
        StepVerifier.create(port().send(sms(key, "2")))
                .expectErrorSatisfies(e -> {
                    assertTrue(e instanceof NotificationRefusedException, e.toString());
                    assertEquals("IDEMPOTENCY_KEY_REUSED", ((NotificationRefusedException) e).code());
                })
                .verify();
    }
}
