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


package com.techeazyhq.kit.kms.openbao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import com.techeazyhq.kit.fieldcrypt.BlindIndex;
import com.techeazyhq.kit.fieldcrypt.FieldCipher;
import com.techeazyhq.kit.fieldcrypt.FieldContext;
import com.techeazyhq.kit.fieldcrypt.FieldDecryptionException;
import com.techeazyhq.kit.fieldcrypt.KeyDestroyedException;
import com.techeazyhq.kit.fieldcrypt.KeyServiceUnavailableException;
import com.techeazyhq.kit.fieldcrypt.KeyVersions;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

/**
 * What the OpenBao adapter adds to the contract: data readable only with its tenant key and rotation, end to end through
 * kit-fieldcrypt; the two policies hold (a sealing service cannot create, rotate or destroy keys, and cannot give a destroyed tenant
 * a new key by sealing); and OpenBao down, slow or refusing the token is told apart from a tampered value, without saying more.
 */
class OpenBaoTransitKeysTest {

    private static final String DIAGNOSIS = "Type 2 diabetes with early nephropathy";
    private static OpenBaoTransitKeys sealing;
    private static OpenBaoTransitKeys administering;

    @BeforeAll
    static void start() {
        OpenBaoServer.start();
        sealing = new OpenBaoTransitKeys(OpenBaoServer.address(), OpenBaoServer.MOUNT, OpenBaoServer::sealingToken, Duration.ofSeconds(10));
        administering = new OpenBaoTransitKeys(OpenBaoServer.address(), OpenBaoServer.MOUNT, OpenBaoServer::administrationToken,
                Duration.ofSeconds(10));
    }

    private static String tenant() {
        String keyId = "tenant:" + UUID.randomUUID();
        administering.create(keyId).block();
        return keyId;
    }

    @Test
    void aFieldOpensOnlyWithItsTenantsKeyAndKeepsOpeningThroughARotation() {
        FieldCipher cipher = new FieldCipher(sealing);
        String a = tenant();
        String b = tenant();
        FieldContext field = new FieldContext(a, "patient_note.diagnosis", "row-1");
        String sealed = cipher.encrypt(DIAGNOSIS, field).block();

        assertFalse(sealed.contains("diabetes"));
        assertTrue(sealed.contains(".vault") || sealed.split("\\.")[2].length() > 0);
        assertEquals(DIAGNOSIS, cipher.decrypt(sealed, field).block());
        // the same string under tenant B's key, or for another row, does not open
        StepVerifier.create(cipher.decrypt(sealed.replace(a, b), new FieldContext(b, "patient_note.diagnosis", "row-1")))
                .expectError(FieldDecryptionException.class).verify();
        StepVerifier.create(cipher.decrypt(sealed, new FieldContext(a, "patient_note.diagnosis", "row-2")))
                .expectError(FieldDecryptionException.class).verify();

        // rotation: the old value still opens, a rewrap moves it to version 2, and once version 1 is retired only the rewrapped opens
        BlindIndex index = new BlindIndex(sealing);
        String phone = index.of(a, "patient.phone", "+919800000001").block();
        assertEquals(2, administering.rotate(a).block());
        assertEquals(DIAGNOSIS, cipher.decrypt(sealed, field).block());
        String moved = cipher.rewrap(sealed, field).block();
        administering.retireBefore(a, 2).block();

        assertEquals(new KeyVersions(2, 2), administering.versions(a).block());
        assertEquals(DIAGNOSIS, cipher.decrypt(moved, field).block());
        StepVerifier.create(cipher.decrypt(sealed, field)).expectError(FieldDecryptionException.class).verify();
        assertEquals(phone, index.of(a, "patient.phone", "+919800000001").block(), "a stored blind index still matches");
    }

    @Test
    void aSealingServiceCannotCreateRotateOrDestroyKeysNorReKeyADestroyedTenant() {
        String never = "tenant:" + UUID.randomUUID();
        byte[] context = "patient_note.diagnosis|row-1".getBytes(StandardCharsets.UTF_8);

        // sealing under a key never created does not create it
        assertInstanceOf(KeyDestroyedException.class, assertThrows(RuntimeException.class,
                () -> sealing.wrap(never, new byte[32], context).block()));
        assertInstanceOf(KeyDestroyedException.class, assertThrows(RuntimeException.class, () -> administering.versions(never).block()));

        String tenant = tenant();
        for (Runnable forbidden : new Runnable[] {() -> sealing.create("tenant:" + UUID.randomUUID()).block(),
                () -> sealing.rotate(tenant).block(), () -> sealing.retireBefore(tenant, 1).block(), () -> sealing.destroy(tenant).block()}) {
            assertInstanceOf(IllegalStateException.class, assertThrows(RuntimeException.class, forbidden::run));
        }
        assertEquals(new KeyVersions(1, 1), administering.versions(tenant).block(), "the key is untouched");

        // after the tenant is destroyed, sealing again does not bring a new key into being
        administering.destroy(tenant).block();
        assertInstanceOf(KeyDestroyedException.class, assertThrows(RuntimeException.class,
                () -> sealing.wrap(tenant, new byte[32], context).block()));
        assertInstanceOf(KeyDestroyedException.class, assertThrows(RuntimeException.class, () -> administering.versions(tenant).block()));
        administering.destroy(tenant).block(); // destroying twice is done, not an error
    }

    @Test
    void theKeyServiceCannotReadAnyTenantsData() {
        String tenant = tenant();
        byte[] context = "patient_note.diagnosis|row-1".getBytes(StandardCharsets.UTF_8);
        byte[] wrapped = sealing.wrap(tenant, new byte[32], context).block();

        assertInstanceOf(IllegalStateException.class, assertThrows(RuntimeException.class, () -> administering.unwrap(tenant, wrapped, context).block()));
        assertInstanceOf(IllegalStateException.class, assertThrows(RuntimeException.class, () -> administering.derive(tenant, "patient.phone").block()));
    }

    @Test
    void aWrongTokenIsAPlatformFaultAndSaysNothingOfTheTokenOrTheAnswer() {
        String tenant = tenant();
        OpenBaoTransitKeys wrong = new OpenBaoTransitKeys(OpenBaoServer.address(), OpenBaoServer.MOUNT, () -> "not-a-real-token-1234",
                Duration.ofSeconds(10));

        Throwable refused = assertThrows(RuntimeException.class,
                () -> wrong.unwrap(tenant, "vault:v1:AAAA".getBytes(StandardCharsets.UTF_8), new byte[] {1}).block());

        assertInstanceOf(IllegalStateException.class, refused);
        assertFalse(refused.getMessage().contains("not-a-real-token") || refused.getMessage().contains("permission denied"));
    }

    @Test
    void aKeyServiceThatIsDownOrSlowIsUnavailableNeverATamperedValue() throws Exception {
        int closed;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closed = socket.getLocalPort();
        }
        OpenBaoTransitKeys down = new OpenBaoTransitKeys(URI.create("http://127.0.0.1:" + closed), "transit", () -> "t", Duration.ofSeconds(2));
        FieldContext field = new FieldContext("tenant:" + UUID.randomUUID(), "patient_note.diagnosis", "row-1");
        String sealed = new FieldCipher(sealing).encrypt(DIAGNOSIS, new FieldContext(tenant(), "patient_note.diagnosis", "row-1")).block();

        StepVerifier.create(new FieldCipher(down).encrypt(DIAGNOSIS, field)).expectError(KeyServiceUnavailableException.class).verify();
        StepVerifier.create(new FieldCipher(down).decrypt(sealed.replaceFirst("tenant:[^.]+", field.keyId()), field))
                .expectError(KeyServiceUnavailableException.class).verify();

        HttpServer slow = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        slow.createContext("/", exchange -> {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        slow.start();
        try {
            OpenBaoTransitKeys late = new OpenBaoTransitKeys(URI.create("http://localhost:" + slow.getAddress().getPort()), "transit",
                    () -> "t", Duration.ofMillis(500));
            assertInstanceOf(KeyServiceUnavailableException.class, assertThrows(RuntimeException.class,
                    () -> late.wrap(field.keyId(), new byte[32], new byte[] {1}).block()));
        } finally {
            slow.stop(0);
        }
    }

    @Test
    void theAddressTheMountAndTheKeyIdsAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> new OpenBaoTransitKeys(URI.create("http://keys.example.com"), "transit", () -> "t",
                Duration.ofSeconds(1)), "cleartext off the loopback");
        assertThrows(IllegalArgumentException.class, () -> new OpenBaoTransitKeys(URI.create("https://keys.example.com"), "../sys", () -> "t",
                Duration.ofSeconds(1)));
        new OpenBaoTransitKeys(URI.create("https://keys.example.com"), "ogh/transit", () -> "t", Duration.ofSeconds(1));
        assertEquals("tenant_3f2a", OpenBaoTransitKeys.name("tenant:3f2a"));
        assertThrows(IllegalArgumentException.class, () -> OpenBaoTransitKeys.name("tenant_3f2a"), "an underscore would make two ids one name");
        assertThrows(IllegalArgumentException.class, () -> OpenBaoTransitKeys.name("../sys/raw"));
        assertTrue(OpenBaoTransitKeys.policy(OpenBaoTransitKeys.FIELD_ENCRYPTION_POLICY, "ogh/transit").contains("path \"ogh/transit/decrypt/*\""));
        assertFalse(OpenBaoTransitKeys.policy(OpenBaoTransitKeys.FIELD_ENCRYPTION_POLICY, "transit").contains("\"create\""), "a sealing service never creates a key");
        String administration = OpenBaoTransitKeys.policy(OpenBaoTransitKeys.KEY_ADMINISTRATION_POLICY, "transit");
        for (String data : new String[] {"encrypt", "decrypt", "rewrap", "hmac"}) {
            assertFalse(administration.contains("path \"transit/" + data), "the key service holds no right over data: " + data);
        }
    }
}
