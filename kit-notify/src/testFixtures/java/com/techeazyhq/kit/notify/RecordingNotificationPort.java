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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Mono;

/**
 * A {@link NotificationPort} for a product's tests: it records what was sent and behaves like the service on idempotency
 * (the same key and the same notification is a replay and sends nothing; the same key with a different notification is
 * refused as {@code IDEMPOTENCY_KEY_REUSED}). It sends nothing anywhere.
 */
public final class RecordingNotificationPort implements NotificationPort {

    private record Accepted(Notification notification, NotificationReceipt receipt) { }

    private final Map<String, Accepted> byKey = new ConcurrentHashMap<>();
    private final List<Notification> sent = new ArrayList<>();

    @Override
    public synchronized Mono<NotificationReceipt> send(Notification notification) {
        return Mono.fromSupplier(() -> {
            synchronized (this) {
                Accepted earlier = byKey.get(notification.idempotencyKey());
                if (earlier != null) {
                    if (!earlier.notification().equals(notification)) {
                        throw new NotificationRefusedException(422, "IDEMPOTENCY_KEY_REUSED", "NS-3009");
                    }
                    NotificationReceipt r = earlier.receipt();
                    return new NotificationReceipt(r.requestId(), r.messageIds(), true);
                }
                NotificationReceipt receipt = new NotificationReceipt(UUID.randomUUID().toString(),
                        List.of(UUID.randomUUID().toString()), false);
                byKey.put(notification.idempotencyKey(), new Accepted(notification, receipt));
                sent.add(notification);
                return receipt;
            }
        });
    }

    /** Every notification accepted, once each, in order. */
    public synchronized List<Notification> sent() {
        return List.copyOf(sent);
    }
}
