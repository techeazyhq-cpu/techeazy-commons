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


package com.techeazyhq.kit.fieldcrypt;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * What every key store passes: the in-memory one and each KMS adapter. Data is readable only with its tenant's key; rotation makes a
 * new version that new wraps use while older ones still open; a rewrap moves a value to the current version; a retired version no
 * longer opens; a blind-index sub-key does not change on rotation; destroying a key erases everything sealed under it. An adapter
 * test extends this and gives the two sides of its store, which may hold different rights (sealing, and administering keys).
 */
public abstract class KeyEncryptionKeysContract {

    /** The side a service seals and opens with. */
    protected abstract KeyEncryptionKeys keys();

    /** The side the key service creates, rotates, retires and destroys keys with. */
    protected abstract KeyAdministration administration();

    private static final byte[] CONTEXT = "patient_note.diagnosis|row-1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] OTHER_CONTEXT = "patient_note.diagnosis|row-2".getBytes(StandardCharsets.UTF_8);

    /** A fresh tenant key, created as the key service creates one when a tenant is provisioned. */
    protected String newKey() {
        String keyId = "tenant:" + UUID.randomUUID();
        administration().create(keyId).block();
        return keyId;
    }

    private static byte[] dataKey() {
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        return key;
    }

    @Test
    void aWrappedDataKeyOpensOnlyWithItsOwnTenantsKeyAndContext() {
        String tenantA = newKey();
        String tenantB = newKey();
        byte[] dataKey = dataKey();

        byte[] wrapped = keys().wrap(tenantA, dataKey, CONTEXT).block();

        assertArrayEquals(dataKey, keys().unwrap(tenantA, wrapped, CONTEXT).block());
        assertFalse(new String(wrapped, StandardCharsets.ISO_8859_1).contains(new String(dataKey, StandardCharsets.ISO_8859_1)));
        Throwable otherTenant = assertThrows(RuntimeException.class, () -> keys().unwrap(tenantB, wrapped, CONTEXT).block());
        assertFalse(otherTenant instanceof KeyDestroyedException || otherTenant instanceof KeyServiceUnavailableException, otherTenant.toString());
        assertThrows(RuntimeException.class, () -> keys().unwrap(tenantA, wrapped, OTHER_CONTEXT).block(), "another row's context");
    }

    @Test
    void anAlteredWrappedKeyDoesNotOpen() {
        String tenant = newKey();
        byte[] wrapped = keys().wrap(tenant, dataKey(), CONTEXT).block();
        byte[] altered = wrapped.clone();
        altered[altered.length - 2] ^= 0x01;

        Throwable refused = assertThrows(RuntimeException.class, () -> keys().unwrap(tenant, altered, CONTEXT).block());
        assertFalse(refused instanceof KeyDestroyedException || refused instanceof KeyServiceUnavailableException, refused.toString());
    }

    @Test
    void aRotationMakesANewVersionThatNewWrapsUseAndOlderWrapsStillOpen() {
        String tenant = newKey();
        byte[] dataKey = dataKey();
        byte[] before = keys().wrap(tenant, dataKey, CONTEXT).block();
        assertEquals(new KeyVersions(1, 1), administration().versions(tenant).block());

        assertEquals(2, administration().rotate(tenant).block());
        byte[] after = keys().wrap(tenant, dataKey, CONTEXT).block();

        assertEquals(new KeyVersions(2, 1), administration().versions(tenant).block());
        assertArrayEquals(dataKey, keys().unwrap(tenant, before, CONTEXT).block(), "a value sealed before the rotation still opens");
        assertArrayEquals(dataKey, keys().unwrap(tenant, after, CONTEXT).block());
    }

    @Test
    void aRewrapMovesAValueToTheCurrentVersionAndARetiredVersionNoLongerOpens() {
        String tenant = newKey();
        byte[] dataKey = dataKey();
        byte[] old = keys().wrap(tenant, dataKey, CONTEXT).block();
        administration().rotate(tenant).block();

        byte[] moved = keys().rewrap(tenant, old, CONTEXT).block();
        administration().retireBefore(tenant, 2).block();

        assertEquals(new KeyVersions(2, 2), administration().versions(tenant).block());
        assertArrayEquals(dataKey, keys().unwrap(tenant, moved, CONTEXT).block(), "the rewrapped value opens on the current version");
        Throwable retired = assertThrows(RuntimeException.class, () -> keys().unwrap(tenant, old, CONTEXT).block());
        assertFalse(retired instanceof KeyServiceUnavailableException, retired.toString());
        assertThrows(RuntimeException.class, () -> keys().rewrap(tenant, moved, OTHER_CONTEXT).block(), "a rewrap keeps the context bound");
        assertThrows(RuntimeException.class, () -> administration().retireBefore(tenant, 3).block(), "no version above the current one");
    }

    @Test
    void aBlindIndexSubKeyIsStableAcrossRotationAndDiffersPerTenantAndLabel() {
        String tenantA = newKey();
        String tenantB = newKey();
        byte[] before = keys().derive(tenantA, "patient.phone").block();
        assertEquals(32, before.length);

        administration().rotate(tenantA).block();
        administration().retireBefore(tenantA, 2).block();

        assertArrayEquals(before, keys().derive(tenantA, "patient.phone").block(), "stored blind indexes keep matching after rotation");
        assertNotEquals(new String(before, StandardCharsets.ISO_8859_1),
                new String(keys().derive(tenantB, "patient.phone").block(), StandardCharsets.ISO_8859_1));
        assertNotEquals(new String(before, StandardCharsets.ISO_8859_1),
                new String(keys().derive(tenantA, "patient.email").block(), StandardCharsets.ISO_8859_1));
    }

    @Test
    void destroyingAKeyErasesEverythingSealedUnderItAndNoOtherTenantsData() {
        String doomed = newKey();
        String kept = newKey();
        byte[] dataKey = dataKey();
        byte[] gone = keys().wrap(doomed, dataKey, CONTEXT).block();
        byte[] stays = keys().wrap(kept, dataKey, CONTEXT).block();
        administration().rotate(doomed).block();
        byte[] goneToo = keys().wrap(doomed, dataKey, CONTEXT).block();

        administration().destroy(doomed).block();

        assertInstanceOf(KeyDestroyedException.class, assertThrows(RuntimeException.class, () -> keys().unwrap(doomed, gone, CONTEXT).block()));
        assertInstanceOf(KeyDestroyedException.class, assertThrows(RuntimeException.class, () -> keys().unwrap(doomed, goneToo, CONTEXT).block()));
        assertInstanceOf(KeyDestroyedException.class, assertThrows(RuntimeException.class, () -> keys().derive(doomed, "patient.phone").block()));
        assertArrayEquals(dataKey, keys().unwrap(kept, stays, CONTEXT).block(), "another tenant's data is untouched");
    }

    @Test
    void creatingAKeyThatExistsLeavesItAsItIs() {
        String tenant = newKey();
        byte[] dataKey = dataKey();
        byte[] wrapped = keys().wrap(tenant, dataKey, CONTEXT).block();
        administration().rotate(tenant).block();

        administration().create(tenant).block();

        assertEquals(new KeyVersions(2, 1), administration().versions(tenant).block());
        assertTrue(java.util.Arrays.equals(dataKey, keys().unwrap(tenant, wrapped, CONTEXT).block()));
    }
}
