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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class CredentialedNotificationPortsTest {

    private static final class Moving extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final Map<UUID, CredentialedNotificationPorts.Credentials> stored = new HashMap<>();
    private final List<String> sentWith = new ArrayList<>();
    private final Moving clock = new Moving();
    private int reads;

    private final CredentialedNotificationPorts ports = new CredentialedNotificationPorts(
            tenant -> Mono.defer(() -> {
                reads++;
                return Mono.justOrEmpty(stored.get(tenant));
            }),
            credentials -> message -> {
                sentWith.add(credentials.apiKey());
                return Mono.empty();
            }, Duration.ofMinutes(5), clock);

    private static Notification message() {
        return Notification.template(Channel.SMS, "+910000000000", "t", Map.of(), "key-1");
    }

    @Test
    void eachTenantSendsWithItsOwnClientAndNoneWithAnothers() {
        stored.put(first, new CredentialedNotificationPorts.Credentials("key-first", "nss_first"));
        ports.send(first, message()).block();

        StepVerifier.create(ports.send(second, message())).verifyError(NotificationUnavailableException.class);
        assertEquals(List.of("key-first"), sentWith, "the other tenant's message went nowhere");

        stored.put(second, new CredentialedNotificationPorts.Credentials("key-second", "nss_second"));
        ports.send(second, message()).block();
        ports.send(first, message()).block();
        assertEquals(List.of("key-first", "key-second", "key-first"), sentWith);
    }

    @Test
    void credentialsAreReadAgainAfterAWhileAndARemovedClientStopsSending() {
        stored.put(first, new CredentialedNotificationPorts.Credentials("old", "nss_old"));
        ports.send(first, message()).block();
        ports.send(first, message()).block();
        assertEquals(1, reads);

        stored.remove(first);
        clock.now = clock.now.plus(Duration.ofMinutes(6));
        StepVerifier.create(ports.send(first, message())).verifyError(NotificationUnavailableException.class);
    }

    @Test
    void aStoreThatFailsIsUnavailableAndSaysNoSecret() {
        CredentialedNotificationPorts down = new CredentialedNotificationPorts(
                tenant -> Mono.error(new IllegalStateException("403")), c -> m -> Mono.empty(), Duration.ofMinutes(5), clock);

        StepVerifier.create(down.of(first)).verifyError(NotificationUnavailableException.class);
        assertFalse(new CredentialedNotificationPorts.Credentials("abc", "nss_xyz").toString().contains("abc"));
    }
}
