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
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Crypto-shredding as an erasure hook: the keys of a scope are destroyed, so every value sealed under them is unreadable, in the
 * database, in its replicas and in every backup, without finding and rewriting each copy. {@code keysOf} says which keys a scope has:
 * a tenant's key for a tenant, a subject's own key for a subject where the product gives subjects keys of their own (none, where it
 * does not: then a subject's values are erased by the data hooks instead).
 *
 * <p>Destroying cannot be undone: {@link Erasure} runs it only after the holds are checked, and last, after the data hooks, so a
 * failed data hook leaves the keys and the erasure can be run again.
 */
public final class CryptoShredder implements ErasureHook {

    private final String name;
    private final KeyAdministration keys;
    private final Function<ErasureScope, Flux<String>> keysOf;

    public CryptoShredder(String name, KeyAdministration keys, Function<ErasureScope, List<String>> keysOf) {
        this(name, keys, Objects.requireNonNull(keysOf, "keysOf").andThen(Flux::fromIterable), true);
    }

    /** As above, where the keys of a scope are found in a store and so come as a stream (the keys of every subject of a tenant). */
    public static CryptoShredder streaming(String name, KeyAdministration keys, Function<ErasureScope, Flux<String>> keysOf) {
        return new CryptoShredder(name, keys, keysOf, true);
    }

    private CryptoShredder(String name, KeyAdministration keys, Function<ErasureScope, Flux<String>> keysOf, boolean streaming) {
        this.name = Objects.requireNonNull(name, "name");
        this.keys = Objects.requireNonNull(keys, "keys");
        this.keysOf = Objects.requireNonNull(keysOf, "keysOf");
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Mono<Long> erase(ErasureScope scope) {
        return Flux.defer(() -> keysOf.apply(scope)).concatMap(keyId -> keys.destroy(keyId).thenReturn(1L))
                .reduce(0L, Long::sum);
    }
}
