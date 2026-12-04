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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import reactor.test.StepVerifier;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.services.s3.S3AsyncClient;

/**
 * The S3 adapter against a real S3 API server (Versity Gateway, as on a laptop): the whole contract, plus what only a real server
 * shows. The server is reached as the products reach it, over the S3 API with path-style addressing.
 */
class S3ObjectStoreContractTest extends ObjectStoreContract {

    static final String IMAGE = "versity/versitygw:v1.0.16";
    private static final String BUCKET = "contract";

    @SuppressWarnings("resource")
    static final GenericContainer<?> SERVER = new GenericContainer<>(IMAGE)
            .withCreateContainerCmdModifier(cmd -> cmd.withEntrypoint("sh", "-c",
                    "mkdir -p /data && exec /app/versitygw --access contract-key --secret contract-secret-0123456789 --port :7070 posix /data"))
            .withExposedPorts(7070)
            .waitingFor(Wait.forListeningPort());

    private static S3AsyncClient client;
    private static S3ObjectStore store;

    @BeforeAll
    static void start() {
        SERVER.start();
        client = S3ObjectStore.client(URI.create("http://localhost:" + SERVER.getMappedPort(7070)), "us-east-1", "contract-key",
                "contract-secret-0123456789");
        store = new S3ObjectStore(client, BUCKET);
        store.ensureBucket().block();
    }

    @AfterAll
    static void stop() {
        if (client != null) {
            client.close();
        }
        SERVER.stop();
    }

    @Override
    protected ObjectStore store() {
        return store;
    }

    /** Tampering as it would happen: the bytes are written over with the S3 API directly, the recorded SHA-256 left as it was. */
    @Override
    protected void corrupt(ObjectKey key, byte[] replacement) {
        StoredObject before = store.stat(key).block();
        client.putObject(b -> b.bucket(BUCKET).key(key.storageKey()).contentType(before.contentType())
                .metadata(Map.of(S3ObjectStore.SHA256_METADATA, before.sha256().hex())), AsyncRequestBody.fromBytes(replacement)).join();
    }

    @Test
    void objectsAreFiledUnderTheirTenantOnTheServer() {
        UUID tenant = UUID.randomUUID();
        byte[] content = "a PAN card".getBytes(StandardCharsets.UTF_8);
        ObjectKey key = new ObjectKey(tenant, "documents/pan.pdf");
        store.put(key, "application/pdf", Sha256.of(content), content).block();
        var listed = client.listObjectsV2(b -> b.bucket(BUCKET).prefix("tenants/" + tenant + "/")).join().contents();
        assertEquals(1, listed.size());
        assertEquals("tenants/" + tenant + "/documents/pan.pdf", listed.get(0).key());
    }

    @Test
    void anObjectNotWrittenThroughTheStoreIsNotTrusted() {
        ObjectKey key = new ObjectKey(UUID.randomUUID(), "documents/unknown.pdf");
        client.putObject(b -> b.bucket(BUCKET).key(key.storageKey()).contentType("application/pdf"),
                AsyncRequestBody.fromBytes("no recorded checksum".getBytes(StandardCharsets.UTF_8))).join();
        StepVerifier.create(store.get(key))
                .expectErrorSatisfies(e -> assertTrue(e instanceof ChecksumMismatchException m
                        && m.stage() == ChecksumMismatchException.Stage.READ, e.toString()))
                .verify();
    }

    /** Content damaged on the way is refused by the server too: the declared SHA-256 travels with the write. */
    @Test
    void theServerRefusesContentThatDoesNotHaveTheDeclaredChecksum() {
        String key = "tenants/" + UUID.randomUUID() + "/damaged";
        String declared = Sha256.of("what was meant".getBytes(StandardCharsets.UTF_8)).base64();
        var refused = assertThrows(java.util.concurrent.CompletionException.class, () -> client.putObject(
                b -> b.bucket(BUCKET).key(key).checksumSHA256(declared), AsyncRequestBody.fromString("what arrived")).join());
        assertEquals(400, ((software.amazon.awssdk.services.s3.model.S3Exception) refused.getCause()).statusCode());
        assertTrue(client.listObjectsV2(b -> b.bucket(BUCKET).prefix(key)).join().contents().isEmpty());
    }

    @Test
    void anUnreachableServerIsUnavailableNotAnAnswer() {
        S3AsyncClient nowhere = S3ObjectStore.client(URI.create("http://127.0.0.1:9"), "us-east-1", "k", "s");
        try {
            ObjectKey key = new ObjectKey(UUID.randomUUID(), "documents/x.pdf");
            StepVerifier.create(new S3ObjectStore(nowhere, BUCKET).get(key))
                    .expectError(ObjectStoreUnavailableException.class)
                    .verify();
        } finally {
            nowhere.close();
        }
    }
}
