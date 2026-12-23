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

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** The certificate register in memory, for tests. */
public final class InMemoryCertificateRegister implements CertificateRegister {

    private final Map<UUID, ErasureCertificate> byId = new ConcurrentHashMap<>();

    @Override
    public Mono<ErasureCertificate> keep(ErasureCertificate certificate) {
        return Mono.fromSupplier(() -> {
            ErasureCertificate kept = byId.putIfAbsent(certificate.id(), certificate);
            return kept == null ? certificate : kept;
        });
    }

    @Override
    public Mono<ErasureCertificate> byId(UUID id) {
        return Mono.justOrEmpty(byId.get(id));
    }

    @Override
    public Flux<ErasureCertificate> ofTenant(UUID tenantId) {
        return Flux.defer(() -> Flux.fromIterable(byId.values()).filter(c -> c.tenantId().equals(tenantId))
                .sort(Comparator.comparing(ErasureCertificate::issuedAt)));
    }
}
