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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

/**
 * What every {@link ObjectStore} adapter does, whatever is behind it: extend this in the adapter's test, return a store on a real or
 * faithful server, and say how to damage a stored object behind the store's back. Every object is under its tenant; a write is
 * accepted only with the SHA-256 the caller declared, and only once; a read hands out only content that still has its SHA-256.
 */
public abstract class ObjectStoreContract {

    protected abstract ObjectStore store();

    /** Replaces the bytes stored at {@code key} without going through the store, as damage or tampering would. */
    protected abstract void corrupt(ObjectKey key, byte[] replacement);

    private static ObjectKey key(UUID tenant) {
        return new ObjectKey(tenant, "contract/" + UUID.randomUUID() + "/document.pdf");
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void whatIsWrittenIsReadBackWithItsChecksum() {
        ObjectKey key = key(UUID.randomUUID());
        byte[] content = bytes("%PDF-1.7 a registration certificate");
        StepVerifier.create(store().put(key, "application/pdf", Sha256.of(content), content))
                .assertNext(stored -> {
                    assertEquals(key, stored.key());
                    assertEquals(content.length, stored.size());
                    assertEquals(Sha256.of(content), stored.sha256());
                })
                .verifyComplete();
        StepVerifier.create(store().get(key))
                .assertNext(read -> {
                    assertArrayEquals(content, read.content());
                    assertEquals(Sha256.of(content), read.object().sha256());
                    assertEquals("application/pdf", read.object().contentType());
                })
                .verifyComplete();
        StepVerifier.create(store().stat(key))
                .assertNext(stat -> assertEquals(content.length, stat.size()))
                .verifyComplete();
    }

    @Test
    void contentWithoutTheDeclaredChecksumIsRefusedAndNothingIsStored() {
        ObjectKey key = key(UUID.randomUUID());
        byte[] content = bytes("the content that was sent");
        StepVerifier.create(store().put(key, "application/pdf", Sha256.of(bytes("the content that was meant")), content))
                .expectErrorSatisfies(e -> assertEquals(ChecksumMismatchException.Stage.WRITE,
                        assertInstanceOf(ChecksumMismatchException.class, e).stage()))
                .verify();
        StepVerifier.create(store().stat(key)).verifyComplete();
    }

    @Test
    void theSameWriteAgainIsAnsweredAsTheFirst() {
        ObjectKey key = key(UUID.randomUUID());
        byte[] content = bytes("a licence");
        StoredObject first = store().put(key, "application/pdf", Sha256.of(content), content).block();
        StepVerifier.create(store().put(key, "application/pdf", Sha256.of(content), content))
                .assertNext(again -> assertEquals(first, again))
                .verifyComplete();
    }

    @Test
    void otherContentAtAUsedKeyIsRefusedAndTheFirstIsKept() {
        ObjectKey key = key(UUID.randomUUID());
        byte[] first = bytes("the original");
        byte[] other = bytes("a replacement");
        store().put(key, "application/pdf", Sha256.of(first), first).block();
        StepVerifier.create(store().put(key, "application/pdf", Sha256.of(other), other))
                .expectError(ObjectExistsException.class)
                .verify();
        StepVerifier.create(store().get(key))
                .assertNext(read -> assertArrayEquals(first, read.content()))
                .verifyComplete();
    }

    @Test
    void anotherTenantsObjectAtTheSamePathIsAnotherObject() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        ObjectKey keyA = key(tenantA);
        ObjectKey keyB = new ObjectKey(tenantB, keyA.path());
        byte[] contentA = bytes("tenant A's document");
        byte[] contentB = bytes("tenant B's document");
        store().put(keyA, "application/pdf", Sha256.of(contentA), contentA).block();

        StepVerifier.create(store().get(keyB)).verifyComplete();
        StepVerifier.create(store().stat(keyB)).verifyComplete();
        StepVerifier.create(store().put(keyB, "application/pdf", Sha256.of(contentB), contentB)).expectNextCount(1).verifyComplete();
        store().delete(keyB).block();

        StepVerifier.create(store().get(keyA))
                .assertNext(read -> assertArrayEquals(contentA, read.content()))
                .verifyComplete();
    }

    @Test
    void nothingAtAKeyIsEmpty() {
        ObjectKey key = key(UUID.randomUUID());
        StepVerifier.create(store().get(key)).verifyComplete();
        StepVerifier.create(store().stat(key)).verifyComplete();
    }

    @Test
    void aDeletedObjectIsGoneAndDeletingAgainIsFine() {
        ObjectKey key = key(UUID.randomUUID());
        byte[] content = bytes("to be erased");
        store().put(key, "application/pdf", Sha256.of(content), content).block();
        StepVerifier.create(store().delete(key)).verifyComplete();
        StepVerifier.create(store().get(key)).verifyComplete();
        StepVerifier.create(store().delete(key)).verifyComplete();
    }

    @Test
    void damagedContentIsNeverHandedOut() {
        ObjectKey key = key(UUID.randomUUID());
        byte[] content = bytes("the signed original");
        store().put(key, "application/pdf", Sha256.of(content), content).block();
        corrupt(key, bytes("an altered copy!!!!"));
        StepVerifier.create(store().get(key))
                .expectErrorSatisfies(e -> assertEquals(ChecksumMismatchException.Stage.READ,
                        assertInstanceOf(ChecksumMismatchException.class, e).stage()))
                .verify();
    }

    @Test
    void aWriteWithoutAMediaTypeOrContentIsRefused() {
        ObjectKey key = key(UUID.randomUUID());
        byte[] content = bytes("x");
        StepVerifier.create(store().put(key, "pdf", Sha256.of(content), content)).expectError(IllegalArgumentException.class).verify();
        StepVerifier.create(store().put(key, "application/pdf", Sha256.of(new byte[0]), new byte[0]))
                .expectError(IllegalArgumentException.class).verify();
        StepVerifier.create(store().stat(key)).verifyComplete();
    }
}
