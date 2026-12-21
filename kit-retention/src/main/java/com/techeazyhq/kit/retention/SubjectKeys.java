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

import com.techeazyhq.kit.fieldcrypt.KeyAdministration;
import java.util.Objects;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Keys of a data subject's own (#375), for the values that must be erasable for one patient without touching the rest of the tenant: a
 * value sealed under {@code subject:<tenant>:<ref>} is destroyed with that one key, backups included. The tenant's own key still seals
 * what belongs to no subject, and its destruction (offboarding) is the tenant's.
 *
 * <p>A key is made when the subject is first sealed for ({@link #provision}), and noted in a {@link Register} of ids, so that erasing a
 * whole tenant can find every subject key it holds: a tenant's erasure destroys them all. {@link #shredder} is the erasure hook that does it.
 */
public final class SubjectKeys {

    /** The ids of the subject keys of each tenant: ids only, nothing of the subject. Kept by the product, in its own store. */
    public interface Register {

        /** Notes that the subject has a key; the same subject again changes nothing. */
        Mono<Void> note(UUID tenantId, String subjectRef);

        /** The key ids of every subject of the tenant. */
        Flux<String> ofTenant(UUID tenantId);
    }

    private final KeyAdministration keys;
    private final Register register;

    public SubjectKeys(KeyAdministration keys, Register register) {
        this.keys = Objects.requireNonNull(keys, "keys");
        this.register = Objects.requireNonNull(register, "register");
    }

    /** The key id of a subject: {@code subject:<tenant id>:<ref>}; the reference is an id, never a name. */
    public static String keyId(UUID tenantId, String subjectRef) {
        ErasureScope.subject(tenantId, subjectRef); // refuses a reference that is not an id
        return "subject:" + tenantId + ":" + subjectRef;
    }

    /** Makes the subject's key if it has none, notes it, and answers its id, the key to seal the subject's fields under. */
    public Mono<String> provision(UUID tenantId, String subjectRef) {
        return Mono.defer(() -> {
            String keyId = keyId(tenantId, subjectRef);
            // noted first: a key made and not noted could never be found by a tenant's erasure
            return register.note(tenantId, subjectRef).then(keys.create(keyId)).thenReturn(keyId);
        });
    }

    /**
     * The hook that destroys the keys: a subject's own, for a subject's scope; every subject key of the tenant, for a tenant's. It is a
     * {@link CryptoShredder}, so {@link Erasure} runs it last and only when no legal hold applies. A key already destroyed is destroyed
     * again without failing, so a run that stopped halfway is run again.
     */
    public CryptoShredder shredder(String name) {
        return CryptoShredder.streaming(name, keys, scope -> switch (scope) {
            case ErasureScope.Subject s -> Flux.just(keyId(s.tenantId(), s.subjectRef()));
            case ErasureScope.Tenant t -> register.ofTenant(t.tenantId());
        });
    }
}
