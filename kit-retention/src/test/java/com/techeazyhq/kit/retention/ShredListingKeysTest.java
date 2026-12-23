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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.techeazyhq.kit.fieldcrypt.KeyAdministration;
import com.techeazyhq.kit.fieldcrypt.KeyVersions;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class ShredListingKeysTest {

    /** A key service that is only the set of keys it holds. */
    private static final class Keys implements KeyAdministration {
        final Set<String> live = new HashSet<>();
        boolean down;

        public Mono<Void> create(String id) {
            return Mono.fromRunnable(() -> live.add(id));
        }

        public Mono<Integer> rotate(String id) {
            return Mono.just(2);
        }

        public Mono<KeyVersions> versions(String id) {
            return Mono.empty();
        }

        public Mono<Void> retireBefore(String id, int version) {
            return Mono.empty();
        }

        public Mono<Void> destroy(String id) {
            return down ? Mono.error(new IllegalStateException("down")) : Mono.fromRunnable(() -> live.remove(id));
        }
    }

    private final Keys keys = new Keys();
    private final ShredListingKeys listing = new ShredListingKeys(keys, new InMemoryShredList());

    @Test
    void aRestoreDoesNotBringShreddedKeysBack() {
        listing.create("a").then(listing.create("b")).block();
        Set<String> backup = new HashSet<>(keys.live);
        listing.destroy("a").block();
        keys.live.addAll(backup);

        assertEquals(1L, listing.reapply().block());
        assertFalse(keys.live.contains("a"));
        assertEquals(Set.of("b"), keys.live);
    }

    @Test
    void aKeyIsListedEvenWhenDestroyingItFails() {
        listing.create("a").block();
        keys.down = true;
        assertThrows(IllegalStateException.class, () -> listing.destroy("a").block());
        keys.down = false;
        listing.reapply().block();
        assertFalse(keys.live.contains("a"));
    }
}
