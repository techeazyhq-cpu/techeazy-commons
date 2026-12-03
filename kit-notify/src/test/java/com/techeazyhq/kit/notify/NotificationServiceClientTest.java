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


package com.techeazyhq.kit.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

class NotificationServiceClientTest {

    private FakeNotificationService service;

    @BeforeEach
    void start() throws IOException {
        service = new FakeNotificationService();
    }

    @AfterEach
    void stop() {
        service.close();
    }

    private NotificationServiceClient client(String secret) {
        return new NotificationServiceClient(WebClient.builder(), new NotificationServiceClient.Settings(service.baseUrl(),
                FakeNotificationService.KEY, secret, Duration.ofMillis(500), 2, Duration.ofMillis(20), Duration.ofMillis(100)));
    }

    private static Notification email() {
        return Notification.template(Channel.EMAIL, "patient@example.test", "appointment-confirmed-email",
                Map.of("link", "https://app.example.test/a/1"), "appointment-1-confirmed");
    }

    @Nested
    class KeepsTheContract extends NotificationPortContract {
        @Override
        protected NotificationPort port() {
            return client(FakeNotificationService.SECRET);
        }
    }

    @Test
    void sendsTheKeyTheIdempotencyKeyAndAValidSignatureOverTheExactBody() {
        StepVerifier.create(client(FakeNotificationService.SECRET).send(email()))
                .assertNext(r -> assertFalse(r.idempotentReplay())).verifyComplete();
        FakeNotificationService.Received r = service.received().get(0);
        assertEquals(FakeNotificationService.KEY, r.headers().get("X-API-Key"));
        assertEquals("appointment-1-confirmed", r.headers().get("Idempotency-Key"));
        assertTrue(r.headers().get("Content-Type").startsWith("application/json"));
        assertEquals(Json.write(email().fields()), r.body());
        assertTrue(r.headers().containsKey("X-Signature"), "signed, and the fake accepted the signature");
    }

    @Test
    void aClientWithoutASecretSendsNoSignature() {
        client(null).send(email()).block();
        assertFalse(service.received().get(0).headers().containsKey("X-Signature"));
    }

    @Test
    void aWrongSecretIsRefusedNotRetried() {
        StepVerifier.create(client("nss_wrong").send(email()))
                .expectErrorSatisfies(e -> assertEquals("SIGNATURE_INVALID", ((NotificationRefusedException) e).code()))
                .verify();
        assertEquals(1, service.received().size());
    }

    @Test
    void a5xxIsRetriedWithTheSameIdempotencyKeyAndAFreshSignature() {
        service.then(503, "{\"code\":\"UNAVAILABLE\"}", null, 0);
        StepVerifier.create(client(FakeNotificationService.SECRET).send(email())).expectNextCount(1).verifyComplete();
        assertEquals(2, service.received().size());
        Map<String, String> first = service.received().get(0).headers();
        Map<String, String> second = service.received().get(1).headers();
        assertEquals(first.get("Idempotency-Key"), second.get("Idempotency-Key"));
        assertNotEquals(first.get("X-Signature-Nonce"), second.get("X-Signature-Nonce"));
    }

    @Test
    void a429IsRetriedAfterItsRetryAfter() {
        service.then(429, "{\"code\":\"RATE_LIMITED\"}", "0", 0);
        StepVerifier.create(client(null).send(email())).expectNextCount(1).verifyComplete();
        assertEquals(2, service.received().size());
    }

    @Test
    void aRetryAfterLongerThanTheLongestWaitFailsAtOnce() {
        service.then(429, "{\"code\":\"RATE_LIMITED\"}", "60", 0);
        StepVerifier.create(client(null).send(email()))
                .expectErrorSatisfies(e -> {
                    assertTrue(e instanceof NotificationUnavailableException, e.toString());
                    assertTrue(e.getMessage().contains("Retry-After 60s"));
                })
                .verify();
        assertEquals(1, service.received().size());
    }

    @Test
    void aSlowAnswerIsATimeoutAndIsRetried() {
        service.then(202, "{\"requestId\":\"late\"}", null, 1500);
        StepVerifier.create(client(null).send(email())).assertNext(r -> assertNotEquals("late", r.requestId())).verifyComplete();
        assertEquals(2, service.received().size());
    }

    @Test
    void aRefusalIsFinalAndNamesTheServicesCodeOnly() {
        service.then(400, "{\"code\":\"INVALID_REQUEST\",\"errorId\":\"NS-1001\",\"message\":\"recipient patient@example.test is bad\"}", null, 0);
        StepVerifier.create(client(null).send(email()))
                .expectErrorSatisfies(e -> {
                    NotificationRefusedException refused = (NotificationRefusedException) e;
                    assertEquals(400, refused.status());
                    assertEquals("INVALID_REQUEST", refused.code());
                    assertEquals("NS-1001", refused.errorId());
                    assertFalse(e.getMessage().contains("patient@example.test"), "the service's message is not repeated");
                })
                .verify();
        assertEquals(1, service.received().size());
    }

    @Test
    void afterTheRetriesItIsUnavailable() {
        for (int i = 0; i < 3; i++) {
            service.then(500, "{}", null, 0);
        }
        StepVerifier.create(client(null).send(email()))
                .expectErrorSatisfies(e -> assertTrue(e instanceof NotificationUnavailableException && e.getMessage().contains("500")))
                .verify();
        assertEquals(3, service.received().size(), "the first attempt and two retries");
    }

    @Test
    void anUnreachableServiceIsUnavailable() {
        String base = service.baseUrl();
        service.close();
        NotificationServiceClient client = new NotificationServiceClient(WebClient.builder(),
                new NotificationServiceClient.Settings(base, "k", null, Duration.ofMillis(300), 1, Duration.ofMillis(10), Duration.ofMillis(20)));
        StepVerifier.create(client.send(email()))
                .expectErrorSatisfies(e -> assertTrue(e instanceof NotificationUnavailableException, e.toString()))
                .verify(Duration.ofSeconds(10));
    }

    @Test
    void cleartextIsForTheLoopbackOnlyAndTheSettingsHideTheSecrets() {
        assertThrows(IllegalArgumentException.class, () -> NotificationServiceClient.Settings.of("http://notify.example.test", "k", null));
        NotificationServiceClient.Settings.of("https://notify.example.test", "k", null);
        String text = NotificationServiceClient.Settings.of("http://localhost:18080", "nsk_secret_key", "nss_secret").toString();
        assertFalse(text.contains("nsk_secret_key") || text.contains("nss_secret"));
        assertThrows(IllegalArgumentException.class, () -> NotificationServiceClient.Settings.of("http://localhost:1", " ", null));
    }
}
