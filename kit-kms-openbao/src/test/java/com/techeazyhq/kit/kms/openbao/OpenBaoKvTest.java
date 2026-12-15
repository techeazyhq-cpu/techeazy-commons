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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OpenBaoKvTest {

    @BeforeAll
    static void server() {
        OpenBaoServer.start();
    }

    private static OpenBaoKv registering() {
        return new OpenBaoKv(OpenBaoServer.address(), OpenBaoServer.KV_MOUNT, OpenBaoServer::registrationToken, Duration.ofSeconds(5));
    }

    private static OpenBaoKv reading() {
        return new OpenBaoKv(OpenBaoServer.address(), OpenBaoServer.KV_MOUNT, OpenBaoServer::readingToken, Duration.ofSeconds(5));
    }

    @Test
    void aRegisteredSecretIsReadByTheServiceThatUsesIt() {
        registering().put("tenants/t1/notification", Map.of("apiKey", "k-1", "signingSecret", "s-1")).block();
        Map<String, String> got = reading().get("tenants/t1/notification").block().orElseThrow();
        assertEquals("k-1", got.get("apiKey"));
        assertEquals("s-1", got.get("signingSecret"));
    }

    @Test
    void aNewVersionReplacesTheCurrentOne() {
        registering().put("tenants/t2/n", Map.of("apiKey", "old")).block();
        registering().put("tenants/t2/n", Map.of("apiKey", "new")).block();
        assertEquals("new", reading().get("tenants/t2/n").block().orElseThrow().get("apiKey"));
    }

    @Test
    void thereIsNothingAtAPathNobodyWrote() {
        assertTrue(reading().get("tenants/none/n").block().isEmpty());
    }

    @Test
    void theRegisteringTokenCannotReadAndTheReadingTokenCannotWrite() {
        registering().put("tenants/t3/n", Map.of("apiKey", "k")).block();
        assertThrows(IllegalStateException.class, () -> registering().get("tenants/t3/n").block());
        assertThrows(IllegalStateException.class, () -> reading().put("tenants/t3/n", Map.of("apiKey", "x")).block());
        assertThrows(IllegalStateException.class, () -> reading().destroy("tenants/t3/n").block());
    }

    @Test
    void destroyingRemovesEveryVersionAndRepeatingIsDone() {
        registering().put("tenants/t4/n", Map.of("apiKey", "k")).block();
        registering().put("tenants/t4/n", Map.of("apiKey", "k2")).block();
        registering().destroy("tenants/t4/n").block();
        assertTrue(reading().get("tenants/t4/n").block().isEmpty());
        registering().destroy("tenants/t4/n").block();
    }

    @Test
    void theRegisteringTokenCanAskWhetherASecretIsThereWithoutReadingIt() {
        assertFalse(registering().exists("tenants/t6/n").block());
        registering().put("tenants/t6/n", Map.of("apiKey", "k")).block();
        assertTrue(registering().exists("tenants/t6/n").block());
        registering().destroy("tenants/t6/n").block();
        assertFalse(registering().exists("tenants/t6/n").block());
    }

    @Test
    void anOddPathOrValueIsRefusedBeforeAnythingIsSent() {
        assertThrows(IllegalArgumentException.class, () -> registering().put("../x", Map.of("a", "b")).block());
        assertThrows(IllegalArgumentException.class, () -> registering().put("a//b", Map.of("a", "b")).block());
        assertThrows(IllegalArgumentException.class, () -> registering().put("a/b", Map.of()).block());
        assertThrows(IllegalArgumentException.class, () -> registering().put("a/b", Map.of("bad key", "b")).block());
        assertThrows(IllegalArgumentException.class, () -> reading().get(""));
    }

    @Test
    void anUnreachableStoreIsUnavailableAndNothingNamesTheSecret() {
        OpenBaoKv down = new OpenBaoKv(URI.create("http://localhost:1"), "kv", () -> "t", Duration.ofMillis(500));
        SecretStoreUnavailableException e = assertThrows(SecretStoreUnavailableException.class,
                () -> down.put("tenants/t5/n", Map.of("apiKey", "very-secret-value")).block());
        assertFalse(e.getMessage().contains("very-secret-value"));
    }

    @Test
    void cleartextIsOnlyForTheLoopback() {
        assertThrows(IllegalArgumentException.class, () -> new OpenBaoKv(URI.create("http://bao.example.test"), "kv", () -> "t", Duration.ofSeconds(1)));
    }

    @Test
    void theShippedPoliciesHaveTheMountFilledIn() {
        String policy = OpenBaoKv.policy(OpenBaoKv.READING_POLICY, "ogh-kv");
        assertTrue(policy.contains("ogh-kv/data/*"));
        assertFalse(policy.contains("{{mount}}"));
    }
}
