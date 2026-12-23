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

import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Where certificates are kept: append-only. A product keeps them in its own store; one certificate to an erasure. */
public interface CertificateRegister {

    /**
     * Keeps the certificate unless one with its id is already kept, and answers the one that is kept: the first issue of an erasure stands.
     */
    Mono<ErasureCertificate> keep(ErasureCertificate certificate);

    Mono<ErasureCertificate> byId(UUID id);

    /** The certificates of a tenant, its subjects' included. */
    Flux<ErasureCertificate> ofTenant(UUID tenantId);
}
