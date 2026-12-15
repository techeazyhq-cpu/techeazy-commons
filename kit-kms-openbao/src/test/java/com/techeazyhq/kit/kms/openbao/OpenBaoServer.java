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

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * One OpenBao for the tests, in development mode, set up as an environment is: the Transit engine mounted, the module's two policies
 * installed, and a token for each, so every test calls with only the rights its side has in a real environment.
 */
final class OpenBaoServer {

    static final String IMAGE = "openbao/openbao:2.4.4";
    static final String MOUNT = "transit";
    static final String KV_MOUNT = "kv";
    private static final String ROOT = "test-root-token";
    private static final ObjectMapper JSON = new ObjectMapper();

    @SuppressWarnings("resource")
    private static final GenericContainer<?> SERVER = new GenericContainer<>(IMAGE)
            .withEnv("BAO_DEV_ROOT_TOKEN_ID", ROOT)
            .withCommand("server", "-dev", "-dev-listen-address=0.0.0.0:8200")
            .withExposedPorts(8200)
            .waitingFor(Wait.forHttp("/v1/sys/health").forPort(8200).forStatusCode(200));

    private static String sealing;
    private static String administering;
    private static String registering;
    private static String reading;

    private OpenBaoServer() {
    }

    static synchronized void start() {
        if (sealing != null) {
            return;
        }
        SERVER.start();
        root("POST", "sys/mounts/" + MOUNT, Map.of("type", "transit"));
        root("PUT", "sys/policies/acl/field-encryption", Map.of("policy",
                OpenBaoTransitKeys.policy(OpenBaoTransitKeys.FIELD_ENCRYPTION_POLICY, MOUNT)));
        root("PUT", "sys/policies/acl/key-administration", Map.of("policy",
                OpenBaoTransitKeys.policy(OpenBaoTransitKeys.KEY_ADMINISTRATION_POLICY, MOUNT)));
        root("POST", "sys/mounts/" + KV_MOUNT, Map.of("type", "kv", "options", Map.of("version", "2")));
        root("PUT", "sys/policies/acl/secret-registration", Map.of("policy", OpenBaoKv.policy(OpenBaoKv.REGISTRATION_POLICY, KV_MOUNT)));
        root("PUT", "sys/policies/acl/secret-reading", Map.of("policy", OpenBaoKv.policy(OpenBaoKv.READING_POLICY, KV_MOUNT)));
        registering = token("secret-registration");
        reading = token("secret-reading");
        sealing = token("field-encryption");
        administering = token("key-administration");
    }

    static URI address() {
        return URI.create("http://localhost:" + SERVER.getMappedPort(8200));
    }

    /** The token of a service that seals and opens fields. */
    static String sealingToken() {
        return sealing;
    }

    /** The token of the key service. */
    static String administrationToken() {
        return administering;
    }

    /** The token of a service that registers secrets: writes and destroys, cannot read. */
    static String registrationToken() {
        return registering;
    }

    /** The token of a service that uses secrets: reads only. */
    static String readingToken() {
        return reading;
    }

    private static String token(String policy) {
        try {
            return JSON.readTree(root("POST", "auth/token/create", Map.of("policies", List.of(policy), "no_default_policy", true)))
                    .path("auth").path("client_token").asText();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String root(String method, String path, Object body) {
        try {
            HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(address().resolve("/v1/" + path))
                    .header("X-Vault-Token", ROOT).method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 300) {
                throw new IllegalStateException(method + " " + path + ": " + response.statusCode() + " " + response.body());
            }
            return response.body();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
