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
import com.techeazyhq.kit.fieldcrypt.KeyVersions;
import java.util.Objects;
import reactor.core.publisher.Mono;

/**
 * Key administration that keeps the shred list: a key is put on the list before it is destroyed, so no destroyed key is missing from it.
 * After a backup of the key service is restored, run {@link #reapply()} before serving: it destroys every listed key again, so the
 * restore does not bring shredded data back.
 */
public final class ShredListingKeys implements KeyAdministration {

    private final KeyAdministration keys;
    private final ShredList list;

    public ShredListingKeys(KeyAdministration keys, ShredList list) {
        this.keys = Objects.requireNonNull(keys, "keys");
        this.list = Objects.requireNonNull(list, "list");
    }

    /** Destroys every listed key again and answers how many; it stops at the first that cannot be destroyed. */
    public Mono<Long> reapply() {
        return list.all().concatMap(id -> keys.destroy(id).thenReturn(1L)).reduce(0L, Long::sum);
    }

    @Override
    public Mono<Void> destroy(String keyId) {
        return list.record(keyId).then(Mono.defer(() -> keys.destroy(keyId)));
    }

    @Override
    public Mono<Void> create(String keyId) {
        return keys.create(keyId);
    }

    @Override
    public Mono<Integer> rotate(String keyId) {
        return keys.rotate(keyId);
    }

    @Override
    public Mono<KeyVersions> versions(String keyId) {
        return keys.versions(keyId);
    }

    @Override
    public Mono<Void> retireBefore(String keyId, int version) {
        return keys.retireBefore(keyId, version);
    }
}
