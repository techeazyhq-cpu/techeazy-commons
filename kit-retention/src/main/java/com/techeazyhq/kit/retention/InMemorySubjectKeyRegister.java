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

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** The register of subject keys in memory, for tests. */
public final class InMemorySubjectKeyRegister implements SubjectKeys.Register {

    private final Map<UUID, Set<String>> byTenant = new ConcurrentHashMap<>();

    @Override
    public Mono<Void> note(UUID tenantId, String subjectRef) {
        return Mono.fromRunnable(() -> byTenant.computeIfAbsent(tenantId, t -> ConcurrentHashMap.newKeySet())
                .add(SubjectKeys.keyId(tenantId, subjectRef)));
    }

    @Override
    public Flux<String> ofTenant(UUID tenantId) {
        return Flux.defer(() -> Flux.fromIterable(byTenant.getOrDefault(tenantId, Set.of())).sort());
    }
}
