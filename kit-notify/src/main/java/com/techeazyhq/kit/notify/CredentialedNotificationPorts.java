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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import reactor.core.publisher.Mono;

/**
 * {@link TenantNotificationPorts} from each tenant's own credentials, read from the product's secret store when first needed and kept
 * for a while, so a changed or removed credential is noticed within that time. A tenant without credentials is not remembered: it can
 * send as soon as it has them. Neither a credential nor the store's answer is in a message or a {@code toString}.
 */
public final class CredentialedNotificationPorts implements TenantNotificationPorts {

    /** A tenant's client of the notification service. */
    public record Credentials(String apiKey, String signingSecret) {

        @Override
        public String toString() {
            return "Credentials[hidden]";
        }
    }

    private record Kept(NotificationPort port, Instant until) {
    }

    private final Function<UUID, Mono<Credentials>> store;
    private final Function<Credentials, NotificationPort> clients;
    private final Duration keep;
    private final Clock clock;
    private final Map<UUID, Kept> ports = new ConcurrentHashMap<>();

    /**
     * @param store   the tenant's credentials, empty when it has none
     * @param clients the port that sends with those credentials
     * @param keep    how long a port is used before the credentials are read again
     */
    public CredentialedNotificationPorts(Function<UUID, Mono<Credentials>> store, Function<Credentials, NotificationPort> clients,
            Duration keep, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.clients = Objects.requireNonNull(clients, "clients");
        this.keep = Objects.requireNonNull(keep, "keep");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Mono<NotificationPort> of(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        return Mono.defer(() -> {
            Kept kept = ports.get(tenantId);
            if (kept != null && clock.instant().isBefore(kept.until())) {
                return Mono.just(kept.port());
            }
            ports.remove(tenantId);
            return store.apply(tenantId)
                    .switchIfEmpty(Mono.error(() -> new NotificationUnavailableException("the tenant has no notification client", null)))
                    .map(credentials -> {
                        NotificationPort port = clients.apply(credentials);
                        ports.put(tenantId, new Kept(port, clock.instant().plus(keep)));
                        return port;
                    })
                    .onErrorMap(e -> !(e instanceof NotificationUnavailableException),
                            e -> new NotificationUnavailableException("the tenant's credentials could not be used", e));
        });
    }
}
