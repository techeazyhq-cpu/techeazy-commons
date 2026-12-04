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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ObjectKeyAndSha256Test {

    private static final UUID TENANT = UUID.fromString("7d4bd3e4-7a0f-4b51-9a8c-2f1c3b2a1d00");

    @Test
    void theTenantComesFirstInTheStoredKey() {
        assertEquals("tenants/" + TENANT + "/facilities/f1/documents/d1",
                new ObjectKey(TENANT, "facilities/f1/documents/d1").storageKey());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/leading", "trailing/", "a//b", "..", "a/../b", "./a", "a/.", "tenants/../../x", "with space",
            "back\\slash", "percent%2e", "ünïcode", "a/b?c", "a#b"})
    void aPathThatCouldClimbOutOrReadDifferentlyIsRefused(String path) {
        assertThrows(IllegalArgumentException.class, () -> new ObjectKey(TENANT, path));
    }

    @Test
    void aPathHasABoundedLength() {
        String segment = "a".repeat(128);
        String tooLong = String.join("/", segment, segment, segment, segment, "x");
        assertThrows(IllegalArgumentException.class, () -> new ObjectKey(TENANT, tooLong));
        assertDoesNotThrow(() -> new ObjectKey(TENANT, "facilities/0b9c.pdf/v1.2_final-copy"));
    }

    @Test
    void theDigestIsTheKnownSha256() {
        // sha256("abc"), FIPS 180-2 appendix B.1
        Sha256 abc = Sha256.of("abc".getBytes(StandardCharsets.US_ASCII));
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", abc.hex());
        assertEquals("ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0=", abc.base64());
        assertTrue(abc.matches("abc".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(abc.matches("abd".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void aDigestIsParsedInEitherCaseAndNothingElse() {
        assertEquals(Sha256.of(new byte[] {1}), Sha256.parse(" " + Sha256.of(new byte[] {1}).hex().toUpperCase() + " "));
        assertThrows(IllegalArgumentException.class, () -> Sha256.parse("abc"));
        assertThrows(IllegalArgumentException.class, () -> Sha256.parse("z".repeat(64)));
    }

    @Test
    void cleartextIsAllowedOnTheLoopbackOnly() {
        assertDoesNotThrow(() -> S3ObjectStore.checkTransport(URI.create("https://s3.ap-south-1.amazonaws.com")));
        assertDoesNotThrow(() -> S3ObjectStore.checkTransport(URI.create("http://localhost:7070")));
        assertDoesNotThrow(() -> S3ObjectStore.checkTransport(URI.create("http://127.0.0.1:7070")));
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> S3ObjectStore.checkTransport(URI.create("http://user:secret@objects.internal:7070")));
        assertFalse(refused.getMessage().contains("secret"));
        assertThrows(IllegalArgumentException.class, () -> S3ObjectStore.checkTransport(URI.create("ftp://localhost")));
    }

    @Test
    void readContentIsNotInItsDescription() {
        byte[] content = "PAN ABCDE1234F".getBytes(StandardCharsets.UTF_8);
        StoredContent read = new StoredContent(new StoredObject(new ObjectKey(TENANT, "p"), content.length, Sha256.of(content),
                "application/pdf"), content);
        assertFalse(read.toString().contains("ABCDE1234F"));
    }
}
