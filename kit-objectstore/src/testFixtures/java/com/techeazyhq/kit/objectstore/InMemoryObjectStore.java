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

package com.techeazyhq.kit.objectstore;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Mono;

/**
 * An {@link ObjectStore} in memory, for a product's tests: the same rules as the real adapters ({@link ObjectStoreContract}).
 * {@link #corrupt} alters a stored object behind the store's back, to test what a product does when a read finds damage.
 */
public final class InMemoryObjectStore implements ObjectStore {

    private record Entry(StoredObject object, byte[] content) {
    }

    private final Map<String, Entry> objects = new ConcurrentHashMap<>();

    @Override
    public Mono<StoredObject> put(ObjectKey key, String contentType, Sha256 expected, byte[] content) {
        return Mono.fromCallable(() -> {
            String type = ObjectWrites.check(key, contentType, expected, content);
            Entry wanted = new Entry(new StoredObject(key, content.length, expected, type), content.clone());
            Entry kept = objects.putIfAbsent(key.storageKey(), wanted);
            if (kept == null) {
                return wanted.object();
            }
            if (kept.object().sha256().equals(expected) && kept.object().size() == content.length) {
                return kept.object();
            }
            throw new ObjectExistsException(key);
        });
    }

    @Override
    public Mono<StoredContent> get(ObjectKey key) {
        return Mono.justOrEmpty(Optional.ofNullable(objects.get(key.storageKey()))).map(entry -> {
            if (!entry.object().sha256().matches(entry.content())) {
                throw new ChecksumMismatchException(ChecksumMismatchException.Stage.READ, key);
            }
            return new StoredContent(entry.object(), entry.content());
        });
    }

    @Override
    public Mono<StoredObject> stat(ObjectKey key) {
        return Mono.justOrEmpty(Optional.ofNullable(objects.get(key.storageKey())).map(Entry::object));
    }

    @Override
    public Mono<Void> delete(ObjectKey key) {
        return Mono.fromRunnable(() -> objects.remove(key.storageKey()));
    }

    /** Replaces the stored bytes at {@code key} without changing the SHA-256 they were written with. */
    public void corrupt(ObjectKey key, byte[] replacement) {
        objects.computeIfPresent(key.storageKey(), (k, entry) -> new Entry(entry.object(), replacement.clone()));
    }

    /** How many objects are stored, for every tenant. */
    public int size() {
        return objects.size();
    }
}
