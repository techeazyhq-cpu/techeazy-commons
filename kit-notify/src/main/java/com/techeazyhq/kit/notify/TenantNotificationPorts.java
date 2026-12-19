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

import java.util.Objects;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * The {@link NotificationPort} of each tenant, for a service that serves many of them and where each tenant is its own client of the
 * notification service. A message is always sent with the client of the tenant it is for.
 */
public interface TenantNotificationPorts {

    /**
     * The tenant's port. Fails with {@link NotificationUnavailableException} when the tenant has no client or its credentials cannot be
     * read; never answers with another tenant's port.
     */
    Mono<NotificationPort> of(UUID tenantId);

    /** Sends as the tenant, with the answers of {@link NotificationPort#send}. */
    default Mono<NotificationReceipt> send(UUID tenantId, Notification notification) {
        return of(tenantId).flatMap(port -> port.send(notification));
    }

    /** One client for every tenant: a developer's machine and tests, never where real tenants are served. */
    static TenantNotificationPorts shared(NotificationPort port) {
        Objects.requireNonNull(port, "port");
        return tenantId -> {
            Objects.requireNonNull(tenantId, "tenantId");
            return Mono.just(port);
        };
    }
}
